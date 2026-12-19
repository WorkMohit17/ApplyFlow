import json
import logging
import threading
import time
from collections import deque
from collections.abc import Callable

from config.kafka_config import create_kafka_consumer, publish_to_dlt
from config.settings import Settings
from config.settings import settings as default_settings
from confluent_kafka import Consumer, KafkaException, Message
from pydantic import ValidationError
from schemas import (
    DomainEventEnvelope,
    JobComparisonRequestedEnvelope,
    JobExtractionRequestedEnvelope,
    ResumeExtractionRequestedEnvelope,
)

from .producer import AIEventProducer

logger = logging.getLogger(__name__)

ResumeHandler = Callable[[ResumeExtractionRequestedEnvelope], None]
JobExtractionHandler = Callable[[JobExtractionRequestedEnvelope], None]
JobComparisonHandler = Callable[[JobComparisonRequestedEnvelope], None]


class KafkaEventListener:
    def __init__(
        self,
        producer: AIEventProducer,
        on_resume_requested: ResumeHandler,
        on_job_extraction_requested: JobExtractionHandler,
        on_job_comparison_requested: JobComparisonHandler,
        consumer: Consumer | None = None,
        cfg: Settings = default_settings,
        dedup_window_size: int = 10_000,
    ) -> None:
        self._cfg = cfg
        self._producer = producer
        self._consumer = consumer or create_kafka_consumer(cfg)
        self._handlers = {
            cfg.KAFKA_TOPIC_RESUME_REQUESTED: (
                ResumeExtractionRequestedEnvelope,
                on_resume_requested,
            ),
            cfg.KAFKA_TOPIC_JOB_EXTRACTION_REQUESTED: (
                JobExtractionRequestedEnvelope,
                on_job_extraction_requested,
            ),
            cfg.KAFKA_TOPIC_JOB_COMPARISON_REQUESTED: (
                JobComparisonRequestedEnvelope,
                on_job_comparison_requested,
            ),
        }
        self._stop_event = threading.Event()
        self._dedup_window_size = dedup_window_size
        self._seen_event_ids: set[str] = set()
        self._seen_order: deque[str] = deque()

    def stop(self) -> None:
        self._stop_event.set()

    def start(self, poll_timeout: float = 1.0) -> None:
        topics = list(self._handlers.keys())
        self._consumer.subscribe(topics)
        logger.info(
            "KafkaEventListener subscribed to topics=%s group=%s",
            topics,
            self._cfg.KAFKA_CONSUMER_GROUP_ID,
        )

        try:
            while not self._stop_event.is_set():
                self._producer.raw_producer.poll(0)
                msg = self._consumer.poll(timeout=poll_timeout)
                if msg is None:
                    continue

                if msg.error():
                    raise KafkaException(msg.error())

                self._handle_message(msg)
        finally:
            logger.info("Shutting down KafkaEventListener...")
            self._producer.flush(timeout=10.0)
            self._consumer.close()

    def _handle_message(self, msg: Message) -> None:
        topic = msg.topic()
        route = self._handlers.get(topic)
        if route is None:
            logger.warning("Received message for unmapped topic=%s; committing", topic)
            self._commit_sync(msg)
            return

        envelope_cls, handler = route

        try:
            envelope = self._deserialize_envelope(msg, envelope_cls)
        except (UnicodeDecodeError, json.JSONDecodeError, ValidationError, ValueError) as exc:
            logger.error(
                "Non-retryable deserialization error topic=%s partition=%s offset=%s: %s",
                topic,
                msg.partition(),
                msg.offset(),
                exc,
            )
            publish_to_dlt(self._producer.raw_producer, msg, exc)
            self._producer.flush(timeout=5.0)
            self._commit_sync(msg)
            return

        if self._is_duplicate(envelope.eventId):
            logger.info(
                "Skipping duplicate eventId=%s topic=%s partition=%s offset=%s",
                envelope.eventId,
                topic,
                msg.partition(),
                msg.offset(),
            )
            self._commit_sync(msg)
            return

        max_attempts = 1 + max(0, self._cfg.KAFKA_MAX_RETRIES)
        for attempt in range(1, max_attempts + 1):
            try:
                logger.info(
                    "Processing event topic=%s eventId=%s correlationId=%s attempt=%d/%d",
                    topic,
                    envelope.eventId,
                    envelope.correlationId,
                    attempt,
                    max_attempts,
                )
                handler(envelope)
                self._mark_processed(envelope.eventId)
                self._commit_sync(msg)
                return
            except Exception as exc:
                logger.exception(
                    "Handler failed topic=%s eventId=%s attempt=%d/%d: %s",
                    topic,
                    envelope.eventId,
                    attempt,
                    max_attempts,
                    exc,  # noqa: TRY401
                )
                if attempt < max_attempts:
                    time.sleep(self._cfg.KAFKA_RETRY_BACKOFF_SECONDS)
                else:
                    publish_to_dlt(self._producer.raw_producer, msg, exc)
                    self._producer.flush(timeout=5.0)
                    self._commit_sync(msg)

    @staticmethod
    def _deserialize_envelope(
        msg: Message,
        envelope_cls: type[DomainEventEnvelope],
    ) -> DomainEventEnvelope:
        raw_bytes = msg.value()
        if raw_bytes is None:
            raise ValueError(f"Empty Kafka payload on topic={msg.topic()}")
        raw_dict = json.loads(raw_bytes.decode("utf-8"))
        return envelope_cls.model_validate(raw_dict)

    def _commit_sync(self, msg: Message) -> None:
        self._consumer.commit(message=msg, asynchronous=False)

    def _is_duplicate(self, event_id: str) -> bool:
        return bool(event_id) and event_id in self._seen_event_ids

    def _mark_processed(self, event_id: str) -> None:
        if not event_id or event_id in self._seen_event_ids:
            return
        if len(self._seen_order) >= self._dedup_window_size:
            evicted = self._seen_order.popleft()
            self._seen_event_ids.discard(evicted)
        self._seen_event_ids.add(event_id)
        self._seen_order.append(event_id)