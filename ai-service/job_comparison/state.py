from typing import Any, Literal, TypedDict

from pydantic import BaseModel, ConfigDict, Field
from schemas import ComparisonJobSnapshotDTO

SkillMatchStatus = Literal["MATCHED", "PARTIAL", "MISSING"]
JobSkillImportanceLabel = Literal["REQUIRED", "PREFERRED", "NICE_TO_HAVE", "UNSPECIFIED"]


# =============================================================================
# CandidateProfileResponse mirror (matches profile-service GET /profiles/{id})
# =============================================================================

class CandidateSkillSnapshot(BaseModel):
    model_config = ConfigDict(extra="ignore")

    id: int | None = None
    skillName: str
    proficiencyLevel: str | None = None
    yearsOfExperience: int | None = None


class CandidateEducationSnapshot(BaseModel):
    model_config = ConfigDict(extra="ignore")

    id: int | None = None
    degree: str | None = None
    field: str | None = None
    institution: str | None = None
    cgpa: float | None = None
    percentage: float | None = None
    scale: float | None = None
    startYear: str | int | None = None  # Java LocalDateTime (e.g. "2023-01-01T00:00:00")
    endYear: str | int | None = None


class CandidateExperienceSnapshot(BaseModel):
    model_config = ConfigDict(extra="ignore")

    id: int | None = None
    companyName: str | None = None
    jobTitle: str | None = None
    employmentType: str | None = None
    location: str | None = None
    startDate: str | None = None              # Java LocalDateTime
    endDate: str | None = None                # Java LocalDateTime
    isCurrent: bool | None = False
    description: str | None = None
    extractedSkills: list[str] = Field(default_factory=list)


class CandidateProjectSnapshot(BaseModel):
    model_config = ConfigDict(extra="ignore")

    id: int | None = None
    name: str
    description: str | None = None
    techStack: list[str] = Field(default_factory=list)
    extractedBullets: list[str] = Field(default_factory=list)
    projectUrl: str | None = None
    startDate: str | None = None
    endDate: str | None = None


class CandidateCertificationSnapshot(BaseModel):
    model_config = ConfigDict(extra="ignore")

    id: int | None = None
    name: str
    issuer: str | None = None
    credentialUrl: str | None = None
    issueDate: str | None = None
    expiryDate: str | None = None


class CandidateProfileSnapshot(BaseModel):
    model_config = ConfigDict(extra="ignore")

    id: int | None = None
    userId: int | None = None
    resumeId: int | None = None
    isActive: bool | None = None
    fullName: str | None = None
    email: str | None = None
    phoneNumber: str | None = None
    location: str | None = None
    headline: str | None = None
    summary: str | None = None
    totalExperienceMonths: int | None = 0
    completenessScore: int | None = None
    skills: list[CandidateSkillSnapshot] = Field(default_factory=list)
    experiences: list[CandidateExperienceSnapshot] = Field(default_factory=list)
    educations: list[CandidateEducationSnapshot] = Field(default_factory=list)
    projects: list[CandidateProjectSnapshot] = Field(default_factory=list)
    certifications: list[CandidateCertificationSnapshot] = Field(default_factory=list)
    createdAt: str | None = None
    updatedAt: str | None = None


# =============================================================================
# Structured LLM Output Schema
# =============================================================================

class SkillMatchItemDTO(BaseModel):
    model_config = ConfigDict(extra="ignore")

    skill: str
    normalizedSkill: str | None = None
    status: SkillMatchStatus
    importance: JobSkillImportanceLabel = "UNSPECIFIED"
    evidence: str | None = None
    suggestion: str | None = None


class JobComparisonLLMOutput(BaseModel):
    model_config = ConfigDict(extra="ignore")

    summary: str
    skillMatches: list[SkillMatchItemDTO] = Field(default_factory=list)
    experienceScore: int = Field(default=50, ge=0, le=100)
    experienceAssessment: str = ""
    roleContextScore: int = Field(default=50, ge=0, le=100)
    strengths: list[str] = Field(default_factory=list)
    gaps: list[str] = Field(default_factory=list)
    recommendations: list[str] = Field(default_factory=list)


# =============================================================================
# LangGraph State
# =============================================================================

class JobComparisonState(TypedDict, total=False):
    # Input metadata (from JobComparisonRequestedEventDTO)
    user_id: int
    comparison_id: int | None
    profile_id: int
    resume_id: int
    job_posting_id: int
    quota_reservation_key: str | None
    attempt_number: int
    correlation_id: str | None
    job_posting: ComparisonJobSnapshotDTO | None

    # Profile fetch & preprocessing outputs
    candidate_profile: CandidateProfileSnapshot | None
    profile_markdown: str
    job_markdown: str
    job_skill_importance_map: dict[str, str]
    job_has_explicit_skills: bool

    # LLM comparison & retry tracking
    model_name: str
    prompt_version: str
    llm_attempts: int
    max_llm_attempts: int
    raw_comparison: JobComparisonLLMOutput | None
    validation_error: str | None

    # Final validated output (aligned with JobComparisonCompletedEventDTO)
    match_percentage: float
    match_skill_count: int
    missing_skill_count: int
    comparison_report: dict[str, Any] | None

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