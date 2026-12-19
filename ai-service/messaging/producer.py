import json
import logging

from config.kafka_config import create_kafka_producer
from config.settings import Settings
from config.settings import settings as default_settings
from confluent_kafka import Producer
from pydantic import BaseModel
from schemas import (
    DomainEventEnvelope,
    JobComparisonCompletedEnvelope,
    JobComparisonCompletedEventDTO,
    JobComparisonFailedEnvelope,
    JobComparisonFailedEventDTO,
    JobExtractionCompletedEnvelope,
    JobExtractionCompletedEventDTO,
    JobExtractionFailedEnvelope,
    JobExtractionFailedEventDTO,
    JobExtractionStartedEnvelope,
    JobExtractionStartedEventDTO,
    ResumeExtractionCompletedEnvelope,
    ResumeExtractionCompletedEventDTO,
    ResumeExtractionFailedEnvelope,
    ResumeExtractionFailedEventDTO,
    ResumeExtractionStartedEnvelope,
    ResumeExtractionStartedEventDTO,
)

logger = logging.getLogger(__name__)


class AIEventProducer:
    def __init__(
        self,
        producer: Producer | None = None,
        cfg: Settings = default_settings,
    ) -> None:
        self._producer = producer or create_kafka_producer(cfg)
        self._cfg = cfg

    @property
    def raw_producer(self) -> Producer:
        return self._producer

    # --- Resume Processing (keyed by userId, matching profile-service) ---

    def publish_resume_started(
        self,
        payload: ResumeExtractionStartedEventDTO,
        correlation_id: str | None = None,
    ) -> str:
        return self._send(
            topic=self._cfg.KAFKA_TOPIC_RESUME_PROCESSING_STARTED,
            key=str(payload.userId),
            envelope_cls=ResumeExtractionStartedEnvelope,
            payload=payload,
            correlation_id=correlation_id,
        )

    def publish_resume_completed(
        self,
        payload: ResumeExtractionCompletedEventDTO,
        correlation_id: str | None = None,
    ) -> str:
        return self._send(
            topic=self._cfg.KAFKA_TOPIC_RESUME_PROCESSING_COMPLETED,
            key=str(payload.userId),
            envelope_cls=ResumeExtractionCompletedEnvelope,
            payload=payload,
            correlation_id=correlation_id,
        )

    def publish_resume_failed(
        self,
        payload: ResumeExtractionFailedEventDTO,
        correlation_id: str | None = None,
    ) -> str:
        return self._send(
            topic=self._cfg.KAFKA_TOPIC_RESUME_PROCESSING_FAILED,
            key=str(payload.userId),
            envelope_cls=ResumeExtractionFailedEnvelope,
            payload=payload,
            correlation_id=correlation_id,
        )

    # --- Job Extraction (keyed by jobPostingId, matching job-service) ---

    def publish_job_extraction_started(
        self,
        payload: JobExtractionStartedEventDTO,
        correlation_id: str | None = None,
    ) -> str:
        return self._send(
            topic=self._cfg.KAFKA_TOPIC_JOB_EXTRACTION_STARTED,
            key=str(payload.jobPostingId),
            envelope_cls=JobExtractionStartedEnvelope,
            payload=payload,
            correlation_id=correlation_id,
        )

    def publish_job_extraction_completed(
        self,
        payload: JobExtractionCompletedEventDTO,
        correlation_id: str | None = None,
    ) -> str:
        return self._send(
            topic=self._cfg.KAFKA_TOPIC_JOB_EXTRACTION_COMPLETED,
            key=str(payload.jobPostingId),
            envelope_cls=JobExtractionCompletedEnvelope,
            payload=payload,
            correlation_id=correlation_id,
        )

    def publish_job_extraction_failed(
        self,
        payload: JobExtractionFailedEventDTO,
        correlation_id: str | None = None,
    ) -> str:
        return self._send(
            topic=self._cfg.KAFKA_TOPIC_JOB_EXTRACTION_FAILED,
            key=str(payload.jobPostingId),
            envelope_cls=JobExtractionFailedEnvelope,
            payload=payload,
            correlation_id=correlation_id,
        )

    # --- Job Comparison (keyed by comparisonId, fallback userId) ---

    def publish_job_comparison_completed(
        self,
        payload: JobComparisonCompletedEventDTO,
        correlation_id: str | None = None,
    ) -> str:
        key = str(payload.comparisonId) if payload.comparisonId is not None else str(payload.userId)
        return self._send(
            topic=self._cfg.KAFKA_TOPIC_JOB_COMPARISON_COMPLETED,
            key=key,
            envelope_cls=JobComparisonCompletedEnvelope,
            payload=payload,
            correlation_id=correlation_id,
        )

    def publish_job_comparison_failed(
        self,
        payload: JobComparisonFailedEventDTO,
        correlation_id: str | None = None,
    ) -> str:
        key = str(payload.comparisonId) if payload.comparisonId is not None else str(payload.userId)
        return self._send(
            topic=self._cfg.KAFKA_TOPIC_JOB_COMPARISON_FAILED,
            key=key,
            envelope_cls=JobComparisonFailedEnvelope,
            payload=payload,
            correlation_id=correlation_id,
        )

    def flush(self, timeout: float = 10.0) -> int:
        return self._producer.flush(timeout)

    def _send(
        self,
        topic: str,
        key: str,
        envelope_cls: type[DomainEventEnvelope],
        payload: BaseModel,
        correlation_id: str | None = None,
    ) -> str:
        envelope = envelope_cls.wrap(
            event_type=topic,
            data=payload,
            correlation_id=correlation_id,
        )
        encoded_value = json.dumps(
            envelope.model_dump(mode="json", exclude_none=True)
        ).encode("utf-8")
        encoded_key = key.encode("utf-8")

        def _on_delivery(err, msg) -> None:
            if err is not None:
                logger.error(
                    "Kafka delivery failed topic=%s eventId=%s key=%s err=%s",
                    topic,
                    envelope.eventId,
                    key,
                    err,
                )
            else:
                logger.info(
                    "Published Kafka event topic=%s eventId=%s key=%s partition=%s offset=%s",
                    msg.topic(),
                    envelope.eventId,
                    key,
                    msg.partition(),
                    msg.offset(),
                )

        try:
            self._producer.produce(
                topic=topic,
                key=encoded_key,
                value=encoded_value,
                on_delivery=_on_delivery,
            )
        except BufferError:
            self._producer.poll(1.0)
            self._producer.produce(
                topic=topic,
                key=encoded_key,
                value=encoded_value,
                on_delivery=_on_delivery,
            )

        self._producer.poll(0)
        return envelope.eventId