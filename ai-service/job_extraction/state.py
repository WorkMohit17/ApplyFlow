from typing import Any, TypedDict

from pydantic import BaseModel, ConfigDict, Field

from schemas import ExtractedJobPostingDTO


class JobRelevanceCheck(BaseModel):
    model_config = ConfigDict(extra="ignore")

    is_job_posting: bool
    confidence: float = Field(ge=0.0, le=1.0)
    document_type: str = Field(
        description="Short label, e.g. job_posting, resume, career_index, article, invoice, login_page, error_page, spam, other"
    )
    reason: str = Field(description="One concise sentence explaining the classification.")


class JobExtractionState(TypedDict, total=False):
    # Input metadata (from JobExtractionRequestedEventDTO)
    user_id: int | None
    capture_id: int | None
    job_posting_id: int
    page_url: str | None
    canonical_url: str | None
    url_hash: str | None
    raw_text: str | None
    raw_text_hash: str | None
    source_domain: str | None
    quota_reservation_key: str | None
    attempt_number: int
    correlation_id: str | None

    # Preprocessed input stage
    cleaned_text: str
    resolved_source_domain: str | None
    input_truncated: bool

    # Relevance gate outputs
    is_valid_job: bool | None
    classification_confidence: float
    detected_document_type: str | None
    classification_reason: str | None

    # LLM extraction & retry tracking
    model_name: str
    prompt_version: str
    llm_attempts: int
    max_llm_attempts: int
    raw_extracted_job: ExtractedJobPostingDTO | None
    validation_error: str | None

    # Final validated output
    extracted_job: ExtractedJobPostingDTO | None
    raw_extracted_json: dict[str, Any]
    content_hash: str | None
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