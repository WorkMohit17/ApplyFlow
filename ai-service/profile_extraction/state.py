from typing import TypedDict

from pydantic import BaseModel, ConfigDict, Field

from schemas import ExtractedProfileDTO


class ResumeRelevanceCheck(BaseModel):
    model_config = ConfigDict(extra="ignore")

    is_resume: bool
    confidence: float = Field(ge=0.0, le=1.0)
    document_type: str = Field(
        description="Short label, e.g. resume, job_description, certificate, invoice, academic_paper, notes, contract, spam, other"
    )
    reason: str = Field(description="One concise sentence explaining the classification.")


class ProfileExtractionState(TypedDict, total=False):
    # Input metadata (from ResumeExtractionRequestedEventDTO)
    user_id: int
    resume_id: int
    storage_key: str
    file_type: str  # "PDF" | "DOCX"
    file_sha256: str | None
    quota_reservation_key: str | None
    attempt_number: int
    correlation_id: str | None

    # Document stage outputs
    file_bytes: bytes
    extracted_text: str
    extracted_links: list[str]
    content_hash: str | None

    # Relevance gate outputs
    is_valid_resume: bool | None
    classification_confidence: float
    detected_document_type: str | None
    classification_reason: str | None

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

    # Usage telemetry (accumulated across classifier + extraction calls)
    started_monotonic: float
    prompt_tokens: int
    completion_tokens: int
    total_tokens: int
    latency_ms: int

    # Terminal error info (if pipeline fails)
    error_code: str | None
    error_message: str | None
    retryable: bool