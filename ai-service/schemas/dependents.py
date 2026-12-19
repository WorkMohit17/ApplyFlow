from datetime import UTC, date, datetime
from typing import Literal

from pydantic import BaseModel, ConfigDict, Field, field_serializer

ResumeFileType = Literal["PDF", "DOCX"]


# =============================================================================
# job-service dependents (com.applyflow.job_service.dtos.events.dependents)
# =============================================================================

class AiUsageDTO(BaseModel):
    model_config = ConfigDict(extra="ignore")

    promptTokens: int | None = None
    completionTokens: int | None = None
    totalTokens: int | None = None
    latencyMs: int | None = None


class ExtractedJobSkillDTO(BaseModel):
    model_config = ConfigDict(extra="ignore")

    name: str
    slug: str | None = None
    skillType: Literal["REQUIRED","PREFERRED","NICE_TO_HAVE"] = Field(description="how much skill is required, required, preferred or nice_to_have")
    skillImportance: Literal["HIGH","MEDIUM","LOW"] = Field(description="Importance of skill either high, medium or low")


class ExtractedJobPostingDTO(BaseModel):
    model_config = ConfigDict(extra="ignore")

    companyName: str | None = Field(description="exact company name from the description")
    companyDomain: str | None = Field(description="exact company domain from the description")
    title: str | None = Field(description="exact company job title from the description")
    location: str | None = Field(description="exact location name from the description")
    workMode: Literal["REMOTE","HYBRID","ONSITE","UNSPECIFIED"] = Field(description="work mode specified from job description")
    employmentType: Literal["FULL_TIME","PART_TIME","CONTACT","INTERNSHIP","FREELANCE"] = Field(description="employment type specified from job description")
    experienceMin: int | None = Field(description="minimum experiend required in month or year")
    experienceMax: int | None = Field(description="maximum experiend required in month or year")
    salaryMin: float | None = Field(description="max salary specified in job description")
    salaryMax: float | None = Field(description="min salary specified in job description")
    salaryCurrency: str | None = Field(description="salary currency specified in job description")
    description: str | None = Field(description="Exact job description extract from given content in better format")
    sourceDomain: str | None = None
    postedAt: datetime | None = Field(description="postedAt datetime if specified in job description")    # Java LocalDateTime (no trailing 'Z')
    skills: list[ExtractedJobSkillDTO] = Field(default_factory=list)

    @field_serializer("postedAt")
    def _serialize_posted_at(self, value: datetime | None) -> str | None:
        if value is None:
            return None
        if value.tzinfo is not None:
            value = value.astimezone(UTC).replace(tzinfo=None)
        return value.strftime("%Y-%m-%dT%H:%M:%S")


class ComparisonJobSnapshotDTO(BaseModel):
    model_config = ConfigDict(extra="ignore")

    title: str | None = None
    companyName: str | None = Field(description="exact company name from the description")
    workMode: Literal["REMOTE","HYBRID","ONSITE","UNSPECIFIED"] = Field(description="work mode specified from job description")
    employmentType: Literal["FULL_TIME","PART_TIME","CONTACT","INTERNSHIP","FREELANCE"] = Field(description="employment type specified from job description")
    experienceMin: int | None = Field(description="minimum experiend required in month or year")
    experienceMax: int | None = Field(description="maximum experiend required in month or year")
    description: str | None = Field(description="Exact job description extract from given content in better format")
    skills: list[ExtractedJobSkillDTO] = Field(default_factory=list)


# =============================================================================
# profile-service dependents (com.applyflow.profile_service.dtos.events.dependents)
# =============================================================================

class ExtractionUsageDTO(BaseModel):
    model_config = ConfigDict(extra="ignore")

    promptTokens: int | None = None
    completionTokens: int | None = None
    totalTokens: int | None = None
    latencyMs: int | None = None


class ExtractedSkillDTO(BaseModel):
    model_config = ConfigDict(extra="ignore")

    skillName: str
    normalizedSkill: str | None = None
    category: str | None = None
    proficiency: Literal["BEGINNER","INTERMEDIATE","ADVANCED"] = Field(description="set the profiency of skill based on usage of that skill in job experience or projects") 
    yearsOfExperience: int | None = None
    confidence: int | None = Field(lt=10,gt=0,description="confidence depends on how much you are condifident about this skill extracted between 0 to 10")


class ExtractedExperienceEntryDTO(BaseModel):
    model_config = ConfigDict(extra="ignore")

    companyName: str | None = None
    jobTitle: str | None = Field(description="exact job title from description")
    employmentType: Literal["FULL_TIME","PART_TIME","CONTACT","INTERNSHIP","FREELANCE"] = Field(description="employment type specified from job description")
    location: str | None = Field(description="exact location name from the description")
    startDate: date | None = Field(description="start date of experience in Java LocalDate ('YYYY-MM-DD')")
    endDate: date | None = Field(description="end date of experience in Java LocalDate ('YYYY-MM-DD')")
    isCurrent: bool | None = False
    description: str | None = Field(description="Exact description from the extrience, just like headline, not extracted bullet points")
    extractedBullets: list[str] = Field(default_factory=list, description="extract the bullet point from the experience")


class ExtractedEducationEntryDTO(BaseModel):
    model_config = ConfigDict(extra="ignore")

    degree: str | None = Field(description="exact degree name extracted from resume like b.com or b.tech in formatted way")
    field: str | None = Field(description="exact degree field extracted from resume like instrumentation & control engineering or arts or economics in formatted way")
    institution: str | None = Field(description="exact institute name from resume")
    cgpa: float | None = None
    percentage: float | None = None
    scale: float | None = None          
    startYear: int | None = None
    endYear: int | None = None


class ExtractedProjectDTO(BaseModel):
    model_config = ConfigDict(extra="ignore")

    name: str
    description: str | None = Field(description="complete headline of project not bullet points")
    techStack: list[str] = Field(default_factory=list, description="exact techStack used in the project")
    extractedBullets: list[str] = Field(default_factory=list, description="exact bullet point description from the project")
    projectUrl: str | None = None
    startDate: date | None = None       
    endDate: date | None = None         


class ExtractedCertificationDTO(BaseModel):
    model_config = ConfigDict(extra="ignore")

    name: str
    issuer: str | None = None
    issueDate: date | None = None       
    expiryDate: date | None = None    
    credentialUrl: str | None = None


class ExtractedProfileDTO(BaseModel):
    model_config = ConfigDict(extra="ignore")

    fullName: str | None = None
    email: str | None = None
    phoneNumber: str | None = None
    location: str | None = None
    headline: str | None = None
    summary: str | None = None
    totalExperienceMonths: int | None = 0
    skills: list[ExtractedSkillDTO] = Field(default_factory=list)
    experienceEntries: list[ExtractedExperienceEntryDTO] = Field(default_factory=list)
    educationEntries: list[ExtractedEducationEntryDTO] = Field(default_factory=list)
    projects: list[ExtractedProjectDTO] = Field(default_factory=list)
    certifications: list[ExtractedCertificationDTO] = Field(default_factory=list)