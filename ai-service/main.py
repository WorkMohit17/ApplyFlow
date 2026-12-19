import logging
import signal

from config import minio_storage, settings
from job_comparison import PROMPT_VERSION as JOB_COMPARISON_PROMPT_VERSION
from job_comparison import run_job_comparison
from job_extraction import PROMPT_VERSION as JOB_EXTRACTION_PROMPT_VERSION
from job_extraction import run_job_extraction
from messaging.consumer import KafkaEventListener
from messaging.producer import AIEventProducer
from profile_extraction import PROMPT_VERSION as PROFILE_EXTRACTION_PROMPT_VERSION
from profile_extraction import run_profile_extraction
from schemas import (
    AiUsageDTO,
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
        attempt_number = data.attemptNumber or 1

        producer.publish_resume_started(
            ResumeExtractionStartedEventDTO(
                userId=data.userId,
                resumeId=data.resumeId,
                quotaReservationKey=data.quotaReservationKey,
                attemptNumber=attempt_number,
                provider="OPENAI",
                modelName=settings.OPENAI_MODEL,
            ),
            correlation_id=envelope.correlationId,
        )
        producer.flush(timeout=5.0)

        try:
            result = run_profile_extraction(
                request=data,
                correlation_id=envelope.correlationId,
            )

            extracted_profile = result.get("extracted_profile")
            error_code = result.get("error_code")

            if error_code or extracted_profile is None:
                producer.publish_resume_failed(
                    ResumeExtractionFailedEventDTO(
                        userId=data.userId,
                        resumeId=data.resumeId,
                        quotaReservationKey=data.quotaReservationKey,
                        errorCode=error_code or "RESUME_PROCESSING_ERROR",
                        errorMessage=result.get("error_message") or "Resume extraction failed.",
                        retryable=bool(result.get("retryable", False)),
                        attemptNumber=attempt_number,
                    ),
                    correlation_id=envelope.correlationId,
                )
                return

            usage = ExtractionUsageDTO(
                promptTokens=result.get("prompt_tokens", 0),
                completionTokens=result.get("completion_tokens", 0),
                totalTokens=result.get("total_tokens", 0),
                latencyMs=result.get("latency_ms", 0),
            )

            producer.publish_resume_completed(
                ResumeExtractionCompletedEventDTO(
                    userId=data.userId,
                    resumeId=data.resumeId,
                    quotaReservationKey=data.quotaReservationKey,
                    provider="OPENAI",
                    modelName=result.get("model_name", settings.OPENAI_MODEL),
                    promptVersion=result.get("prompt_version", PROFILE_EXTRACTION_PROMPT_VERSION),
                    confidenceScore=result.get("confidence_score", 0.0),
                    contentHash=result.get("content_hash"),
                    extractedProfile=extracted_profile,
                    usage=usage,
                ),
                correlation_id=envelope.correlationId,
            )
        except Exception as exc:
            logger.exception(
                "Unhandled exception during resume extraction resumeId=%s userId=%s",
                data.resumeId,
                data.userId,
            )
            producer.publish_resume_failed(
                ResumeExtractionFailedEventDTO(
                    userId=data.userId,
                    resumeId=data.resumeId,
                    quotaReservationKey=data.quotaReservationKey,
                    errorCode="RESUME_PROCESSING_ERROR",
                    errorMessage=str(exc),
                    retryable=False,
                    attemptNumber=attempt_number,
                ),
                correlation_id=envelope.correlationId,
            )

    def handle_job_extraction_requested(envelope: JobExtractionRequestedEnvelope) -> None:
        data = envelope.data
        attempt_number = data.attemptNumber or 1

        producer.publish_job_extraction_started(
            JobExtractionStartedEventDTO(
                userId=data.userId,
                captureId=data.captureId,
                jobPostingId=data.jobPostingId,
                quotaReservationKey=data.quotaReservationKey,
                attemptNumber=attempt_number,
                provider="OPENAI",
                modelName=settings.OPENAI_MODEL,
            ),
            correlation_id=envelope.correlationId,
        )
        producer.flush(timeout=5.0)

        try:
            result = run_job_extraction(
                request=data,
                correlation_id=envelope.correlationId,
            )

            extracted_job = result.get("extracted_job")
            error_code = result.get("error_code")

            if error_code or extracted_job is None:
                producer.publish_job_extraction_failed(
                    JobExtractionFailedEventDTO(
                        userId=data.userId,
                        captureId=data.captureId,
                        jobPostingId=data.jobPostingId,
                        quotaReservationKey=data.quotaReservationKey,
                        errorCode=error_code or "JOB_EXTRACTION_ERROR",
                        errorMessage=result.get("error_message") or "Job extraction failed.",
                        retryable=bool(result.get("retryable", False)),
                        attemptNumber=attempt_number,
                    ),
                    correlation_id=envelope.correlationId,
                )
                return

            usage = AiUsageDTO(
                promptTokens=result.get("prompt_tokens", 0),
                completionTokens=result.get("completion_tokens", 0),
                totalTokens=result.get("total_tokens", 0),
                latencyMs=result.get("latency_ms", 0),
            )

            producer.publish_job_extraction_completed(
                JobExtractionCompletedEventDTO(
                    userId=data.userId,
                    captureId=data.captureId,
                    jobPostingId=data.jobPostingId,
                    quotaReservationKey=data.quotaReservationKey,
                    provider="OPENAI",
                    modelName=result.get("model_name", settings.OPENAI_MODEL),
                    promptVersion=result.get("prompt_version", JOB_EXTRACTION_PROMPT_VERSION),
                    confidenceScore=result.get("confidence_score", 0.0),
                    contentHash=result.get("content_hash") or data.rawTextHash,
                    extractedJob=extracted_job,
                    rawExtractedJson=result.get("raw_extracted_json"),
                    usage=usage,
                ),
                correlation_id=envelope.correlationId,
            )
        except Exception as exc:
            logger.exception(
                "Unhandled exception during job extraction jobPostingId=%s captureId=%s",
                data.jobPostingId,
                data.captureId,
            )
            producer.publish_job_extraction_failed(
                JobExtractionFailedEventDTO(
                    userId=data.userId,
                    captureId=data.captureId,
                    jobPostingId=data.jobPostingId,
                    quotaReservationKey=data.quotaReservationKey,
                    errorCode="JOB_EXTRACTION_ERROR",
                    errorMessage=str(exc),
                    retryable=False,
                    attemptNumber=attempt_number,
                ),
                correlation_id=envelope.correlationId,
            )

    def handle_job_comparison_requested(envelope: JobComparisonRequestedEnvelope) -> None:
        data = envelope.data
        attempt_number = data.attemptNumber or 1

        # Note: job-service already flips ResumeJobComparisonEntity to PROCESSING when
        # it consumes `job.comparison.requested`; there is no `job.comparison.started` topic.
        try:
            result = run_job_comparison(
                request=data,
                correlation_id=envelope.correlationId,
            )

            comparison_report = result.get("comparison_report")
            error_code = result.get("error_code")

            if error_code or comparison_report is None:
                producer.publish_job_comparison_failed(
                    JobComparisonFailedEventDTO(
                        userId=data.userId,
                        comparisonId=data.comparisonId,
                        profileId=data.profileId,
                        resumeId=data.resumeId,
                        jobPostingId=data.jobPostingId,
                        quotaReservationKey=data.quotaReservationKey,
                        errorCode=error_code or "JOB_COMPARISON_ERROR",
                        errorMessage=result.get("error_message") or "Job comparison failed.",
                        retryable=bool(result.get("retryable", False)),
                        attemptNumber=attempt_number,
                    ),
                    correlation_id=envelope.correlationId,
                )
                return

            usage = AiUsageDTO(
                promptTokens=result.get("prompt_tokens", 0),
                completionTokens=result.get("completion_tokens", 0),
                totalTokens=result.get("total_tokens", 0),
                latencyMs=result.get("latency_ms", 0),
            )

            producer.publish_job_comparison_completed(
                JobComparisonCompletedEventDTO(
                    userId=data.userId,
                    comparisonId=data.comparisonId,
                    profileId=data.profileId,
                    resumeId=data.resumeId,
                    jobPostingId=data.jobPostingId,
                    quotaReservationKey=data.quotaReservationKey,
                    provider="OPENAI",
                    modelName=result.get("model_name", settings.OPENAI_MODEL),
                    promptVersion=result.get("prompt_version", JOB_COMPARISON_PROMPT_VERSION),
                    matchPercentage=result.get("match_percentage", 0.0),
                    matchSkillCount=result.get("match_skill_count", 0),
                    missingSkillCount=result.get("missing_skill_count", 0),
                    comparisonReport=comparison_report,
                    usage=usage,
                ),
                correlation_id=envelope.correlationId,
            )
        except Exception as exc:
            logger.exception(
                "Unhandled exception during job comparison comparisonId=%s jobPostingId=%s",
                data.comparisonId,
                data.jobPostingId,
            )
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
                    attemptNumber=attempt_number,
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