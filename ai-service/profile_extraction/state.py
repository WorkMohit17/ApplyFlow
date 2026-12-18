from typing import Literal, TypedDict

from pydantic import Field
from schemas import ExtractedProfileDTO


class ProfileExtractionState(TypedDict, total=False):
    # Input metadata (from ResumeExtractionRequestedEventDTO)
    user_id: int
    resume_id: int
    storage_key: str
    file_type: Literal["PDF", "DOCX"] = Field(description="file type either pdf or docx") # "PDF" | "DOCX"
    file_sha256: str | None
    quota_reservation_key: str | None
    attempt_number: int
    correlation_id: str | None

    # Document stage outputs
    file_bytes: bytes
    extracted_text: str
    extracted_links: list[str]
    content_hash: str | None

    # LLM extraction & retry tracking
    model_name: str
    prompt_version: str
    llm_attempts: int
    max_llm_attempts: int
    raw_extracted_profile: ExtractedProfileDTO | None
    validation_error: str | None

    # Final validated output
    extracted_profile: ExtractedProfileDTO | None
    confidence_score: float

    # Usage telemetry (accumulated across LLM retry attempts)
    started_monotonic: float
    prompt_tokens: int
    completion_tokens: int
    total_tokens: int
    latency_ms: int

    # Terminal error info (if pipeline fails)
    error_code: str | None
    error_message: str | None
    retryable: bool