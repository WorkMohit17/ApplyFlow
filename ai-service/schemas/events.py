from typing import Any

from pydantic import BaseModel, ConfigDict, Field

from .base import utc_now_iso
from .dependents import (
    AiUsageDTO,
    ComparisonJobSnapshotDTO,
    ExtractedJobPostingDTO,
    ExtractedProfileDTO,
    ExtractionUsageDTO,
    ResumeFileType,
)

# =============================================================================
# Resume Processing Events (profile-service <-> ai-service)
# =============================================================================

class ResumeExtractionRequestedEventDTO(BaseModel):
    """Inbound: resume.processing.requested"""
    model_config = ConfigDict(extra="ignore")

    userId: int
    resumeId: int
    storageKey: str
    fileType: ResumeFileType
    sha256: str | None = None
    quotaReservationKey: str | None = None
    attemptNumber: int | None = 1


class ResumeExtractionStartedEventDTO(BaseModel):
    """Outbound: resume.processing.started"""
    model_config = ConfigDict(extra="ignore")

    userId: int
    resumeId: int
    quotaReservationKey: str | None = None
    attemptNumber: int | None = 1
    provider: str | None = None
    modelName: str | None = None
    startedAt: str = Field(default_factory=utc_now_iso)


class ResumeExtractionCompletedEventDTO(BaseModel):
    """Outbound: resume.processing.completed"""
    model_config = ConfigDict(extra="ignore")

    userId: int
    resumeId: int
    quotaReservationKey: str | None = None
    provider: str | None = None
    modelName: str | None = None
    promptVersion: str | None = None
    confidenceScore: float | None = None
    contentHash: str | None = None
    extractedProfile: ExtractedProfileDTO
    usage: ExtractionUsageDTO | None = None


class ResumeExtractionFailedEventDTO(BaseModel):
    """Outbound: resume.processing.failed"""
    model_config = ConfigDict(extra="ignore")

    userId: int
    resumeId: int
    quotaReservationKey: str | None = None
    errorCode: str | None = None
    errorMessage: str | None = None
    retryable: bool = False
    attemptNumber: int | None = 1


# =============================================================================
# Job Extraction Events (job-service <-> ai-service)
# =============================================================================

class JobExtractionRequestedEventDTO(BaseModel):
    """Inbound: job.extraction.requested"""
    model_config = ConfigDict(extra="ignore")

    userId: int | None = None
    captureId: int | None = None
    jobPostingId: int
    pageUrl: str | None = None
    canonicalUrl: str | None = None
    urlHash: str | None = None
    rawText: str | None = None
    rawTextHash: str | None = None
    sourceDomain: str | None = None
    quotaReservationKey: str | None = None
    attemptNumber: int | None = 1


class JobExtractionStartedEventDTO(BaseModel):
    """Outbound: job.extraction.started"""
    model_config = ConfigDict(extra="ignore")

    userId: int | None = None
    captureId: int | None = None
    jobPostingId: int
    quotaReservationKey: str | None = None
    attemptNumber: int | None = 1
    provider: str | None = None
    modelName: str | None = None
    startedAt: str = Field(default_factory=utc_now_iso)


class JobExtractionCompletedEventDTO(BaseModel):
    """Outbound: job.extraction.completed"""
    model_config = ConfigDict(extra="ignore")

    userId: int | None = None
    captureId: int | None = None
    jobPostingId: int
    quotaReservationKey: str | None = None
    provider: str | None = None
    modelName: str | None = None
    promptVersion: str | None = None
    confidenceScore: float | None = None
    contentHash: str | None = None
    extractedJob: ExtractedJobPostingDTO
    rawExtractedJson: dict[str, Any] | None = None
    usage: AiUsageDTO | None = None


class JobExtractionFailedEventDTO(BaseModel):
    """Outbound: job.extraction.failed"""
    model_config = ConfigDict(extra="ignore")

    userId: int | None = None
    captureId: int | None = None
    jobPostingId: int
    quotaReservationKey: str | None = None
    errorCode: str | None = None
    errorMessage: str | None = None
    retryable: bool = False
    attemptNumber: int | None = 1


# =============================================================================
# Job Comparison Events (job-service <-> ai-service)
# =============================================================================

class JobComparisonRequestedEventDTO(BaseModel):
    """Inbound: job.comparison.requested"""
    model_config = ConfigDict(extra="ignore")

    userId: int
    comparisonId: int | None = None
    profileId: int
    resumeId: int
    jobPostingId: int
    quotaReservationKey: str | None = None
    attemptNumber: int | None = 1
    jobPosting: ComparisonJobSnapshotDTO | None = None


class JobComparisonCompletedEventDTO(BaseModel):
    """Outbound: job.comparison.completed"""
    model_config = ConfigDict(extra="ignore")

    userId: int
    comparisonId: int | None = None
    profileId: int
    resumeId: int
    jobPostingId: int
    quotaReservationKey: str | None = None
    provider: str | None = None
    modelName: str | None = None
    promptVersion: str | None = None
    matchPercentage: float | None = None
    matchSkillCount: int | None = None
    missingSkillCount: int | None = None
    comparisonReport: dict[str, Any] | None = None
    usage: AiUsageDTO | None = None


class JobComparisonFailedEventDTO(BaseModel):
    """Outbound: job.comparison.failed"""
    model_config = ConfigDict(extra="ignore")

    userId: int
    comparisonId: int | None = None
    profileId: int
    resumeId: int
    jobPostingId: int
    quotaReservationKey: str | None = None
    errorCode: str | None = None
    errorMessage: str | None = None
    retryable: bool = False
    attemptNumber: int | None = 1