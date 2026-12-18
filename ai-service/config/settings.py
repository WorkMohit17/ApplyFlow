from functools import lru_cache
from pathlib import Path

from pydantic_settings import BaseSettings, SettingsConfigDict

ENV_FILE = Path(__file__).resolve().parent.parent / ".env"


class Settings(BaseSettings):
    model_config = SettingsConfigDict(
        env_file=ENV_FILE,
        env_file_encoding="utf-8",
        case_sensitive=True,
        extra="ignore",
    )

    # Kafka connection
    KAFKA_BOOTSTRAP_SERVERS: str = "localhost:9092"
    KAFKA_CONSUMER_GROUP_ID: str = "ai-service-group"
    KAFKA_AUTO_OFFSET_RESET: str = "earliest"
    KAFKA_CLIENT_ID: str = "ai-service"
    KAFKA_MAX_RETRIES: int = 2
    KAFKA_RETRY_BACKOFF_SECONDS: float = 2.0

    # Inbound topics
    KAFKA_TOPIC_RESUME_REQUESTED: str = "resume.processing.requested"
    KAFKA_TOPIC_JOB_EXTRACTION_REQUESTED: str = "job.extraction.requested"
    KAFKA_TOPIC_JOB_COMPARISON_REQUESTED: str = "job.comparison.requested"

    # Outbound topics
    KAFKA_TOPIC_RESUME_PROCESSING_STARTED: str = "resume.processing.started"
    KAFKA_TOPIC_RESUME_PROCESSING_COMPLETED: str = "resume.processing.completed"
    KAFKA_TOPIC_RESUME_PROCESSING_FAILED: str = "resume.processing.failed"
    KAFKA_TOPIC_JOB_EXTRACTION_STARTED: str = "job.extraction.started"
    KAFKA_TOPIC_JOB_EXTRACTION_COMPLETED: str = "job.extraction.completed"
    KAFKA_TOPIC_JOB_EXTRACTION_FAILED: str = "job.extraction.failed"
    KAFKA_TOPIC_JOB_COMPARISON_COMPLETED: str = "job.comparison.completed"
    KAFKA_TOPIC_JOB_COMPARISON_FAILED: str = "job.comparison.failed"

    # MinIO
    MINIO_HOST_ADDRESS: str = "localhost"
    MINIO_HOST_PORT: int = 9000
    MINIO_ACCESS_KEY: str = "minioadmin"
    MINIO_SECRET_KEY: str = "minioadmin"
    MINIO_BUCKET_NAME: str = "resume-bucket"
    MINIO_SECURE: bool = False

    @property
    def minio_endpoint(self) -> str:
        return f"{self.MINIO_HOST_ADDRESS}:{self.MINIO_HOST_PORT}"

    @property
    def subscribed_topics(self) -> list[str]:
        return [
            self.KAFKA_TOPIC_RESUME_REQUESTED,
            self.KAFKA_TOPIC_JOB_EXTRACTION_REQUESTED,
            self.KAFKA_TOPIC_JOB_COMPARISON_REQUESTED,
        ]


@lru_cache(maxsize=1)
def get_settings() -> Settings:
    return Settings()


settings = get_settings()