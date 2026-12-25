from functools import lru_cache
from pathlib import Path

from dotenv import dotenv_values
from pydantic_settings import BaseSettings, SettingsConfigDict

ENV_FILE = Path(__file__).resolve().parent.parent / ".env"


def load_env_file(env_path: Path = ENV_FILE) -> dict[str, str]:
    if not env_path.exists():
        return {}
    raw_values = dotenv_values(env_path)
    return {key: value for key, value in raw_values.items() if value is not None}


ENV_VARS: dict[str, str] = load_env_file()


class Settings(BaseSettings):
    model_config = SettingsConfigDict(
        env_file=ENV_FILE,
        env_file_encoding="utf-8",
        case_sensitive=True,
        extra="ignore",
    )

    # OpenAI
    OPENAI_API_KEY: str = ENV_VARS.get("OPENAI_API_KEY", "")
    OPENAI_MODEL: str = ENV_VARS.get("OPENAI_MODEL", "gpt-6-luna")
    OPENAI_TEMPERATURE: float = float(ENV_VARS.get("OPENAI_TEMPERATURE", "0.0"))
    OPENAI_REASONING_EFFORT: str | None = ENV_VARS.get("OPENAI_REASONING_EFFORT", "none")
    OPENAI_TIMEOUT_SECONDS: float = float(ENV_VARS.get("OPENAI_TIMEOUT_SECONDS", "60.0"))
    OPENAI_MAX_RETRIES: int = int(ENV_VARS.get("OPENAI_MAX_RETRIES", "2"))

    # Profile Extraction
    PROFILE_EXTRACTION_MAX_LLM_RETRIES: int = int(
        ENV_VARS.get("PROFILE_EXTRACTION_MAX_LLM_RETRIES", "2")
    )

    # Job Extraction
    JOB_EXTRACTION_MAX_LLM_RETRIES: int = 2
    JOB_EXTRACTION_MAX_INPUT_CHARS: int = 40_000

    
    # Profile Extraction
    PROFILE_EXTRACTION_MAX_LLM_RETRIES: int = int(  # noqa: PIE794
        ENV_VARS.get("PROFILE_EXTRACTION_MAX_LLM_RETRIES", "2")
    )

    # profile-service client (for fetching CandidateProfileResponse during job comparison)
    PROFILE_SERVICE_URL: str = ENV_VARS.get(
        "PROFILE_SERVICE_URL", "http://localhost:8082"
    )
    PROFILE_SERVICE_PROFILE_PATH: str = ENV_VARS.get(
        "PROFILE_SERVICE_PROFILE_PATH", "/api/v1/profiles/{profile_id}"
    )
    PROFILE_SERVICE_TIMEOUT_SECONDS: float = float(
        ENV_VARS.get("PROFILE_SERVICE_TIMEOUT_SECONDS", "15.0")
    )
    PROFILE_SERVICE_MAX_RETRIES: int = int(
        ENV_VARS.get("PROFILE_SERVICE_MAX_RETRIES", "2")
    )

    # Job Comparison
    JOB_COMPARISON_MAX_LLM_RETRIES: int = int(
        ENV_VARS.get("JOB_COMPARISON_MAX_LLM_RETRIES", "2")
    )
    JOB_COMPARISON_MAX_JD_CHARS: int = int(
        ENV_VARS.get("JOB_COMPARISON_MAX_JD_CHARS", "20000")
    )
    JOB_COMPARISON_MAX_PROFILE_CHARS: int = int(
        ENV_VARS.get("JOB_COMPARISON_MAX_PROFILE_CHARS", "24000")
    )

    JOB_CLASSIFICATION_ENABLED: bool = True
    JOB_CLASSIFICATION_MAX_CHARS: int = 4_000
    JOB_CLASSIFICATION_MIN_CONFIDENCE: float = 0.6

    RESUME_CLASSIFICATION_ENABLED: bool = True
    RESUME_CLASSIFICATION_MAX_CHARS: int = 4_000
    RESUME_CLASSIFICATION_MIN_CONFIDENCE: float = 0.6


    # Kafka connection
    KAFKA_BOOTSTRAP_SERVERS: str = ENV_VARS.get(
        "KAFKA_BOOTSTRAP_SERVERS", "65.2.70.207:9092"
    )
    KAFKA_CONSUMER_GROUP_ID: str = ENV_VARS.get(
        "KAFKA_CONSUMER_GROUP_ID", "ai-service-group"
    )
    KAFKA_AUTO_OFFSET_RESET: str = ENV_VARS.get("KAFKA_AUTO_OFFSET_RESET", "earliest")
    KAFKA_CLIENT_ID: str = ENV_VARS.get("KAFKA_CLIENT_ID", "ai-service")
    KAFKA_MAX_RETRIES: int = int(ENV_VARS.get("KAFKA_MAX_RETRIES", "2"))
    KAFKA_RETRY_BACKOFF_SECONDS: float = float(
        ENV_VARS.get("KAFKA_RETRY_BACKOFF_SECONDS", "2.0")
    )

    # Inbound topics (Consumed)
    KAFKA_TOPIC_RESUME_REQUESTED: str = ENV_VARS.get(
        "KAFKA_TOPIC_RESUME_REQUESTED", "resume.processing.requested"
    )
    KAFKA_TOPIC_JOB_EXTRACTION_REQUESTED: str = ENV_VARS.get(
        "KAFKA_TOPIC_JOB_EXTRACTION_REQUESTED", "job.extraction.requested"
    )
    KAFKA_TOPIC_JOB_COMPARISON_REQUESTED: str = ENV_VARS.get(
        "KAFKA_TOPIC_JOB_COMPARISON_REQUESTED", "job.comparison.requested"
    )

    # Outbound topics (Produced)
    KAFKA_TOPIC_RESUME_PROCESSING_STARTED: str = ENV_VARS.get(
        "KAFKA_TOPIC_RESUME_PROCESSING_STARTED", "resume.processing.started"
    )
    KAFKA_TOPIC_RESUME_PROCESSING_COMPLETED: str = ENV_VARS.get(
        "KAFKA_TOPIC_RESUME_PROCESSING_COMPLETED", "resume.processing.completed"
    )
    KAFKA_TOPIC_RESUME_PROCESSING_FAILED: str = ENV_VARS.get(
        "KAFKA_TOPIC_RESUME_PROCESSING_FAILED", "resume.processing.failed"
    )
    KAFKA_TOPIC_JOB_EXTRACTION_STARTED: str = ENV_VARS.get(
        "KAFKA_TOPIC_JOB_EXTRACTION_STARTED", "job.extraction.started"
    )
    KAFKA_TOPIC_JOB_EXTRACTION_COMPLETED: str = ENV_VARS.get(
        "KAFKA_TOPIC_JOB_EXTRACTION_COMPLETED", "job.extraction.completed"
    )
    KAFKA_TOPIC_JOB_EXTRACTION_FAILED: str = ENV_VARS.get(
        "KAFKA_TOPIC_JOB_EXTRACTION_FAILED", "job.extraction.failed"
    )
    KAFKA_TOPIC_JOB_COMPARISON_COMPLETED: str = ENV_VARS.get(
        "KAFKA_TOPIC_JOB_COMPARISON_COMPLETED", "job.comparison.completed"
    )
    KAFKA_TOPIC_JOB_COMPARISON_FAILED: str = ENV_VARS.get(
        "KAFKA_TOPIC_JOB_COMPARISON_FAILED", "job.comparison.failed"
    )

    # MinIO / S3-compatible storage
    MINIO_HOST_ADDRESS: str = "s3.us-east-005.backblazeb2.com"
    MINIO_HOST_PORT: int = 443
    MINIO_ACCESS_KEY: str = ""
    MINIO_SECRET_KEY: str = ""
    MINIO_BUCKET_NAME: str = "resume-bucket"
    MINIO_SECURE: bool = True
    MINIO_REGION: str | None = "us-east-005"
    MINIO_AUTO_CREATE_BUCKET: bool = False

    @property
    def minio_endpoint(self) -> str:
        if (self.MINIO_SECURE and self.MINIO_HOST_PORT == 443) or (
            not self.MINIO_SECURE and self.MINIO_HOST_PORT == 80
        ):
            return self.MINIO_HOST_ADDRESS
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
