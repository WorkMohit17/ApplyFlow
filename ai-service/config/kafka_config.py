import logging
from collections.abc import Callable
from typing import Any

from confluent_kafka import Consumer, Message, Producer

from .settings import Settings
from .settings import settings as default_settings

logger = logging.getLogger(__name__)


def build_producer_config(cfg: Settings = default_settings) -> dict[str, Any]:
    return {
        "bootstrap.servers": cfg.KAFKA_BOOTSTRAP_SERVERS,
        "client.id": f"{cfg.KAFKA_CLIENT_ID}-producer",
        "acks": "all",
        "enable.idempotence": True,
        "retries": 3,
        "max.in.flight.requests.per.connection": 5,
    }


def build_consumer_config(
    cfg: Settings = default_settings,
    group_id: str | None = None,
) -> dict[str, Any]:
    return {
        "bootstrap.servers": cfg.KAFKA_BOOTSTRAP_SERVERS,
        "client.id": f"{cfg.KAFKA_CLIENT_ID}-consumer",
        "group.id": group_id or cfg.KAFKA_CONSUMER_GROUP_ID,
        "auto.offset.reset": cfg.KAFKA_AUTO_OFFSET_RESET,
        "enable.auto.commit": False,
        "enable.partition.eof": False,
    }


def create_kafka_producer(cfg: Settings = default_settings) -> Producer:
    return Producer(build_producer_config(cfg))


def create_kafka_consumer(
    cfg: Settings = default_settings,
    group_id: str | None = None,
) -> Consumer:
    return Consumer(build_consumer_config(cfg, group_id=group_id))


def _default_dlt_callback(err, msg) -> None:
    if err is not None:
        logger.error("Failed to publish record to DLT topic=%s: %s", msg.topic(), err)
    else:
        logger.warning(
            "Routed poison/failed record to DLT topic=%s partition=%s offset=%s",
            msg.topic(),
            msg.partition(),
            msg.offset(),
        )


def publish_to_dlt(
    producer: Producer,
    failed_message: Message,
    error: Exception,
    on_delivery: Callable = _default_dlt_callback,
) -> None:
    dlt_topic = f"{failed_message.topic()}.DLT"
    headers = [
        ("original-topic", failed_message.topic().encode("utf-8")),
        ("original-partition", str(failed_message.partition()).encode("utf-8")),
        ("original-offset", str(failed_message.offset()).encode("utf-8")),
        ("error-type", type(error).__name__.encode("utf-8")),
        ("error-message", str(error).encode("utf-8")[:1000]),
    ]
    producer.produce(
        topic=dlt_topic,
        key=failed_message.key(),
        value=failed_message.value(),
        headers=headers,
        on_delivery=on_delivery,
    )
    producer.poll(0)