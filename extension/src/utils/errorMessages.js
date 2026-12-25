const INTERNAL_DETAIL_PATTERN =
  /(\[[A-Z0-9_]{3,}\]|profile-service|job-service|billing-service|ai-service|auth-service|analytics-service|capture-service|api-gateway|microservice|kafka|redis|postgres|hibernate|jpa\b|jdbc\b|feign|eureka|localhost:8080|127\.0\.0\.1|confidence\s*:|detected\s*:|exception|stack\s*trace|nullpointer|connection\s*refused|\bsql\b)/i;

/**
 * Convert raw backend/network errors into concise, non-technical user-facing copy.
 * Never exposes internal error codes, stack details, or backend service names.
 * @param {unknown} rawMessage
 * @param {string} [fallback]
 * @param {"general" | "job" | "resume" | "comparison" | "billing"} [context]
 * @returns {string}
 */
export function sanitizeUserError(
  rawMessage,
  fallback = "Something went wrong. Please try again.",
  context = "general"
) {
  const raw = String(rawMessage || "").trim();
  if (!raw) return fallback;

  if (
    /not_a_job_posting|not appear to be a job posting|not a job description/i.test(
      raw
    )
  ) {
    return "Not a Job Description";
  }

  if (
    /not_a_resume|not appear to be a resume|not a resume/i.test(raw)
  ) {
    return "Not a resume";
  }

  if (/insufficient credits|waiting_for_credits/i.test(raw)) {
    return "Out of credits";
  }

  if (INTERNAL_DETAIL_PATTERN.test(raw)) {
    if (context === "job") return "Not a Job Description";
    if (context === "resume") return "Not a resume";
    return fallback;
  }

  return raw;
}
