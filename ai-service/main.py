import logging
import signal

from config import minio_storage
from messaging.consumer import KafkaEventListener
from messaging.producer import AIEventProducer
from schemas import (
    AiUsageDTO,
    ExtractedJobPostingDTO,
    ExtractedProfileDTO,
    ExtractionUsageDTO,
    JobComparisonCompletedEventDTO,
    JobComparisonFailedEventDTO,
    JobComparisonRequestedEnvelope,
    JobExtractionCompletedEventDTO,
    JobExtractionFailedEventDTO,
    JobExtractionRequestedEnvelope,
    JobExtractionStartedEventDTO,
    ResumeExtractionCompletedEventDTO,
    ResumeExtractionFailedEventDTO,
    ResumeExtractionRequestedEnvelope,
    ResumeExtractionStartedEventDTO,
)

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s %(levelname)s [%(name)s] %(message)s",
)
logger = logging.getLogger(__name__)


def build_listener() -> KafkaEventListener:
    producer = AIEventProducer()

    def handle_resume_requested(envelope: ResumeExtractionRequestedEnvelope) -> None:
        data = envelope.data
        producer.publish_resume_started(
            ResumeExtractionStartedEventDTO(
                userId=data.userId,
                resumeId=data.resumeId,
                quotaReservationKey=data.quotaReservationKey,
                attemptNumber=data.attemptNumber,
                provider="GEMINI",
                modelName="gemini-2.5-flash",
            ),
            correlation_id=envelope.correlationId,
        )
        try:
            file_bytes = minio_storage.download_object(data.storageKey)
            logger.info(
                "Downloaded resumeId=%s fileType=%s (%d bytes) key=%s",
                data.resumeId,
                data.fileType,
                len(file_bytes),
                data.storageKey,
            )

            # TODO: parse PDF/DOCX bytes into ExtractedProfileDTO + ExtractionUsageDTO
            extracted_profile = ExtractedProfileDTO()
            usage = ExtractionUsageDTO(
                promptTokens=0,
                completionTokens=0,
                totalTokens=0,
                latencyMs=0,
            )

            producer.publish_resume_completed(
                ResumeExtractionCompletedEventDTO(
                    userId=data.userId,
                    resumeId=data.resumeId,
                    quotaReservationKey=data.quotaReservationKey,
                    provider="GEMINI",
                    modelName="gemini-2.5-flash",
                    promptVersion="resume-extract-v2.0",
                    extractedProfile=extracted_profile,
                    usage=usage,
                ),
                correlation_id=envelope.correlationId,
            )
        except Exception as exc:  # noqa: BLE001
            producer.publish_resume_failed(
                ResumeExtractionFailedEventDTO(
                    userId=data.userId,
                    resumeId=data.resumeId,
                    quotaReservationKey=data.quotaReservationKey,
                    errorCode="RESUME_PROCESSING_ERROR",
                    errorMessage=str(exc),
                    retryable=False,
                    attemptNumber=data.attemptNumber,
                ),
                correlation_id=envelope.correlationId,
            )

    def handle_job_extraction_requested(envelope: JobExtractionRequestedEnvelope) -> None:
        data = envelope.data
        producer.publish_job_extraction_started(
            JobExtractionStartedEventDTO(
                userId=data.userId,
                captureId=data.captureId,
                jobPostingId=data.jobPostingId,
                quotaReservationKey=data.quotaReservationKey,
                attemptNumber=data.attemptNumber,
                provider="GEMINI",
                modelName="gemini-2.5-flash",
            ),
            correlation_id=envelope.correlationId,
        )
        try:
            # TODO: extract structured job posting from data.rawText / data.canonicalUrl / data.sourceDomain
            extracted_job = ExtractedJobPostingDTO(sourceDomain=data.sourceDomain)
            usage = AiUsageDTO(
                promptTokens=0,
                completionTokens=0,
                totalTokens=0,
                latencyMs=0,
            )

            producer.publish_job_extraction_completed(
                JobExtractionCompletedEventDTO(
                    userId=data.userId,
                    captureId=data.captureId,
                    jobPostingId=data.jobPostingId,
                    quotaReservationKey=data.quotaReservationKey,
                    provider="GEMINI",
                    modelName="gemini-2.5-flash",
                    promptVersion="job-extract-v1.0",
                    contentHash=data.rawTextHash,
                    extractedJob=extracted_job,
                    rawExtractedJson=extracted_job.model_dump(mode="json", exclude_none=True),
                    usage=usage,
                ),
                correlation_id=envelope.correlationId,
            )
        except Exception as exc:  # noqa: BLE001
            producer.publish_job_extraction_failed(
                JobExtractionFailedEventDTO(
                    userId=data.userId,
                    captureId=data.captureId,
                    jobPostingId=data.jobPostingId,
                    quotaReservationKey=data.quotaReservationKey,
                    errorCode="JOB_EXTRACTION_ERROR",
                    errorMessage=str(exc),
                    retryable=False,
                    attemptNumber=data.attemptNumber,
                ),
                correlation_id=envelope.correlationId,
            )

    def handle_job_comparison_requested(envelope: JobComparisonRequestedEnvelope) -> None:
        data = envelope.data
        try:
            job_snapshot = data.jobPosting
            logger.info(
                "Comparing resumeId=%s profileId=%s against jobPostingId=%s title=%s",
                data.resumeId,
                data.profileId,
                data.jobPostingId,
                job_snapshot.title if job_snapshot else None,
            )

            # TODO: load candidate profile for data.profileId/data.resumeId and compare against job_snapshot
            comparison_report = {}
            usage = AiUsageDTO(
                promptTokens=0,
                completionTokens=0,
                totalTokens=0,
                latencyMs=0,
            )

            producer.publish_job_comparison_completed(
                JobComparisonCompletedEventDTO(
                    userId=data.userId,
                    comparisonId=data.comparisonId,
                    profileId=data.profileId,
                    resumeId=data.resumeId,
                    jobPostingId=data.jobPostingId,
                    quotaReservationKey=data.quotaReservationKey,
                    provider="GEMINI",
                    modelName="gemini-2.5-flash",
                    promptVersion="ats-compare-v1.0",
                    matchPercentage=0.0,
                    matchSkillCount=0,
                    missingSkillCount=0,
                    comparisonReport=comparison_report,
                    usage=usage,
                ),
                correlation_id=envelope.correlationId,
            )
        except Exception as exc:  # noqa: BLE001
            producer.publish_job_comparison_failed(
                JobComparisonFailedEventDTO(
                    userId=data.userId,
                    comparisonId=data.comparisonId,
                    profileId=data.profileId,
                    resumeId=data.resumeId,
                    jobPostingId=data.jobPostingId,
                    quotaReservationKey=data.quotaReservationKey,
                    errorCode="JOB_COMPARISON_ERROR",
                    errorMessage=str(exc),
                    retryable=False,
                    attemptNumber=data.attemptNumber,
                ),
                correlation_id=envelope.correlationId,
            )

    return KafkaEventListener(
        producer=producer,
        on_resume_requested=handle_resume_requested,
        on_job_extraction_requested=handle_job_extraction_requested,
        on_job_comparison_requested=handle_job_comparison_requested,
    )


def main() -> None:
    minio_storage.ensure_bucket_exists()
    listener = build_listener()

    def _shutdown(signum, frame) -> None:
        logger.info("Received signal %s; stopping listener...", signum)
        listener.stop()

    signal.signal(signal.SIGINT, _shutdown)
    signal.signal(signal.SIGTERM, _shutdown)

    listener.start()


if __name__ == "__main__":
    main()