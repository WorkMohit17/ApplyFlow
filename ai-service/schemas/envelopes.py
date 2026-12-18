from .base import DomainEventEnvelope
from .events import (
    JobComparisonCompletedEventDTO,
    JobComparisonFailedEventDTO,
    JobComparisonRequestedEventDTO,
    JobExtractionCompletedEventDTO,
    JobExtractionFailedEventDTO,
    JobExtractionRequestedEventDTO,
    JobExtractionStartedEventDTO,
    ResumeExtractionCompletedEventDTO,
    ResumeExtractionFailedEventDTO,
    ResumeExtractionRequestedEventDTO,
    ResumeExtractionStartedEventDTO,
)

# --- Resume Processing Envelopes ---

class ResumeExtractionRequestedEnvelope(DomainEventEnvelope[ResumeExtractionRequestedEventDTO]):
    pass


class ResumeExtractionStartedEnvelope(DomainEventEnvelope[ResumeExtractionStartedEventDTO]):
    pass


class ResumeExtractionCompletedEnvelope(DomainEventEnvelope[ResumeExtractionCompletedEventDTO]):
    pass


class ResumeExtractionFailedEnvelope(DomainEventEnvelope[ResumeExtractionFailedEventDTO]):
    pass


# --- Job Extraction Envelopes ---

class JobExtractionRequestedEnvelope(DomainEventEnvelope[JobExtractionRequestedEventDTO]):
    pass


class JobExtractionStartedEnvelope(DomainEventEnvelope[JobExtractionStartedEventDTO]):
    pass


class JobExtractionCompletedEnvelope(DomainEventEnvelope[JobExtractionCompletedEventDTO]):
    pass


class JobExtractionFailedEnvelope(DomainEventEnvelope[JobExtractionFailedEventDTO]):
    pass


# --- Job Comparison Envelopes ---

class JobComparisonRequestedEnvelope(DomainEventEnvelope[JobComparisonRequestedEventDTO]):
    pass


class JobComparisonCompletedEnvelope(DomainEventEnvelope[JobComparisonCompletedEventDTO]):
    pass


class JobComparisonFailedEnvelope(DomainEventEnvelope[JobComparisonFailedEventDTO]):
    pass