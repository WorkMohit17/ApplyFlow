from datetime import UTC, datetime
from typing import Generic, TypeVar
from uuid import uuid4

from pydantic import BaseModel, ConfigDict, Field

T = TypeVar("T")

SCHEMA_VERSION = "1.0"


def utc_now_iso() -> str:
    """ISO-8601 UTC string truncated to seconds: yyyy-MM-dd'T'HH:mm:ss'Z'."""
    return datetime.now(UTC).strftime("%Y-%m-%dT%H:%M:%SZ")


def format_utc(dt: datetime | None) -> str:
    """Python equivalent of DomainEventEnvelopeDTO.formatUtc(LocalDateTime)."""
    effective = dt if dt is not None else datetime.now(UTC)
    if effective.tzinfo is None:
        effective = effective.astimezone()
    return effective.astimezone(UTC).strftime("%Y-%m-%dT%H:%M:%SZ")


class DomainEventEnvelope(BaseModel, Generic[T]):
    model_config = ConfigDict(extra="ignore")

    eventId: str = Field(default_factory=lambda: str(uuid4()))
    eventType: str
    timestamp: str = Field(default_factory=utc_now_iso)
    version: str = SCHEMA_VERSION
    correlationId: str = Field(default_factory=lambda: f"req-{uuid4().hex[:8]}")
    data: T

    @classmethod
    def wrap(
        cls,
        event_type: str,
        data: T,
        correlation_id: str | None = None,
    ) -> "DomainEventEnvelope[T]":
        resolved_corr = (
            correlation_id.strip()
            if correlation_id and correlation_id.strip()
            else f"req-{uuid4().hex[:8]}"
        )
        return cls(
            eventType=event_type,
            correlationId=resolved_corr,
            data=data,
        )