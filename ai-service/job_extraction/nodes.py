import hashlib
import html
import logging
import re
import time
from functools import lru_cache
from typing import Any
from urllib.parse import urlparse

from langchain_core.messages import HumanMessage, SystemMessage
from langchain_openai import ChatOpenAI

from config import settings
from schemas import ExtractedJobPostingDTO, ExtractedJobSkillDTO

from .prompts import (
    CLASSIFIER_SYSTEM_PROMPT,
    CLASSIFIER_USER_PROMPT_TEMPLATE,
    PROMPT_VERSION,
    REPAIR_PROMPT_TEMPLATE,
    SYSTEM_PROMPT,
    USER_PROMPT_TEMPLATE,
)
from .state import JobExtractionState, JobRelevanceCheck

logger = logging.getLogger(__name__)

# Aligned with JobExtractionServiceImpl column limits in job-service
MAX_COMPANY_NAME_LENGTH = 150
MAX_TITLE_LENGTH = 200
MAX_LOCATION_LENGTH = 150
MAX_CURRENCY_LENGTH = 10
MAX_SKILL_NAME_LENGTH = 100
MAX_SKILL_SLUG_LENGTH = 120

MIN_READABLE_ALNUM_CHARS = 30

_SCRIPT_STYLE_RE = re.compile(r"<(script|style)\b[^>]*>.*?</\1>", re.IGNORECASE | re.DOTALL)
_HTML_TAG_RE = re.compile(r"</?[a-zA-Z][^>]{0,120}>")
_ZERO_WIDTH_RE = re.compile(r"[\u200b\u200c\u200d\ufeff]")
_MULTI_SPACE_RE = re.compile(r"[ \t\r\f\v]+")
_MULTI_NEWLINE_RE = re.compile(r"\n{3,}")

MIN_JOB_WORDS = 8
_UNICODE_WORD_RE = re.compile(r"[^\W\d_]{2,}", re.UNICODE)


# ---------------------------------------------------------------------------
# OpenAI LLM Factory (cached per process; mirrors profile_extraction)
# ---------------------------------------------------------------------------

@lru_cache(maxsize=1)
def get_llm() -> ChatOpenAI:
    if not settings.OPENAI_API_KEY or not settings.OPENAI_API_KEY.strip():
        raise ValueError("OPENAI_API_KEY is not configured in .env")

    kwargs: dict[str, Any] = {
        "model": settings.OPENAI_MODEL,
        "api_key": settings.OPENAI_API_KEY,
        "temperature": settings.OPENAI_TEMPERATURE,
        "timeout": settings.OPENAI_TIMEOUT_SECONDS,
        "max_retries": settings.OPENAI_MAX_RETRIES,
    }
    if settings.OPENAI_REASONING_EFFORT:
        kwargs["reasoning_effort"] = settings.OPENAI_REASONING_EFFORT

    return ChatOpenAI(**kwargs)


# ---------------------------------------------------------------------------
# Cleaning, Normalization & Confidence Helpers
# ---------------------------------------------------------------------------

def _clean_raw_text(raw_text: str) -> str:
    text = html.unescape(raw_text)
    text = _ZERO_WIDTH_RE.sub("", text)
    text = _SCRIPT_STYLE_RE.sub(" ", text)
    text = _HTML_TAG_RE.sub(" ", text)
    lines = [_MULTI_SPACE_RE.sub(" ", line).strip() for line in text.splitlines()]
    cleaned = "\n".join(line for line in lines if line)
    return _MULTI_NEWLINE_RE.sub("\n\n", cleaned).strip()


def _normalize_domain(value: str | None) -> str | None:
    if not value or not value.strip():
        return None
    raw = value.strip().lower()
    if "://" not in raw:
        raw = f"https://{raw}"
    parsed = urlparse(raw)
    host = (parsed.hostname or "").strip().lower()
    host = host.removeprefix("www.")
    return host or None


def _to_skill_slug(raw_name: str) -> str:
    value = raw_name.strip().lower()
    value = (
        value.replace("c++", "c-plus-plus")
        .replace("c#", "c-sharp")
        .replace(".net", "dotnet")
    )
    value = re.sub(r"[^a-z0-9]+", "-", value)
    return value.strip("-")[:MAX_SKILL_SLUG_LENGTH]


def _truncate(value: str | None, max_length: int) -> str | None:
    if value is None:
        return None
    cleaned = value.strip()
    if not cleaned:
        return None
    return cleaned[:max_length]


def _sanitize_job_posting(
    job: ExtractedJobPostingDTO,
    fallback_source_domain: str | None,
    fallback_description: str,
) -> ExtractedJobPostingDTO:
    exp_min = job.experienceMin if job.experienceMin is None or job.experienceMin >= 0 else None
    exp_max = job.experienceMax if job.experienceMax is None or job.experienceMax >= 0 else None
    if exp_min is not None and exp_max is not None and exp_min > exp_max:
        exp_min, exp_max = exp_max, exp_min

    sal_min = job.salaryMin if job.salaryMin is None or job.salaryMin >= 0 else None
    sal_max = job.salaryMax if job.salaryMax is None or job.salaryMax >= 0 else None
    if sal_min is not None and sal_max is not None and sal_min > sal_max:
        sal_min, sal_max = sal_max, sal_min

    currency = _truncate(job.salaryCurrency.upper(), MAX_CURRENCY_LENGTH) if job.salaryCurrency else None
    company_domain = _normalize_domain(job.companyDomain)
    source_domain = _normalize_domain(job.sourceDomain) or fallback_source_domain

    # Deduplicate skills by normalized slug (matching JobExtractionServiceImpl)
    dedup_skills: dict[str, ExtractedJobSkillDTO] = {}
    for skill in job.skills:
        skill_name = _truncate(skill.name, MAX_SKILL_NAME_LENGTH)
        if not skill_name:
            continue
        slug = _to_skill_slug(skill.slug or skill_name)
        if not slug:
            continue
        if slug not in dedup_skills:
            dedup_skills[slug] = skill.model_copy(
                update={
                    "name": skill_name,
                    "slug": slug,
                }
            )

    description = (job.description or "").strip() or fallback_description[:8000].strip() or None

    return job.model_copy(
        update={
            "companyName": _truncate(job.companyName, MAX_COMPANY_NAME_LENGTH),
            "companyDomain": company_domain,
            "title": _truncate(job.title, MAX_TITLE_LENGTH),
            "location": _truncate(job.location, MAX_LOCATION_LENGTH),
            "experienceMin": exp_min,
            "experienceMax": exp_max,
            "salaryMin": sal_min,
            "salaryMax": sal_max,
            "salaryCurrency": currency,
            "description": description,
            "sourceDomain": source_domain,
            "skills": list(dedup_skills.values()),
        }
    )


def _compute_confidence_score(job: ExtractedJobPostingDTO) -> float:
    score = 0.0
    if job.title:
        score += 0.25
    if job.companyName:
        score += 0.20
    if job.description and len(job.description) >= 80:
        score += 0.20
    if job.skills:
        score += 0.15
    if job.location or job.workMode:
        score += 0.08
    if job.employmentType:
        score += 0.05
    if job.experienceMin is not None or job.experienceMax is not None:
        score += 0.04
    if job.salaryMin is not None or job.salaryMax is not None:
        score += 0.03
    return round(min(1.0, score), 4)


def _compute_content_hash(job: ExtractedJobPostingDTO, state: JobExtractionState) -> str | None:
    basis = job.description or state.get("cleaned_text") or ""
    normalized = re.sub(r"\s+", " ", basis).strip().lower()
    if normalized:
        return hashlib.sha256(normalized.encode("utf-8")).hexdigest()
    return state.get("raw_text_hash")


def _extract_token_usage(raw_message: Any) -> tuple[int, int, int]:
    if raw_message is None:
        return 0, 0, 0

    usage_meta = getattr(raw_message, "usage_metadata", None) or {}
    if usage_meta:
        prompt_tokens = int(usage_meta.get("input_tokens") or 0)
        completion_tokens = int(usage_meta.get("output_tokens") or 0)
        total_tokens = int(usage_meta.get("total_tokens") or (prompt_tokens + completion_tokens))
        return prompt_tokens, completion_tokens, total_tokens

    resp_meta = getattr(raw_message, "response_metadata", None) or {}
    token_usage = resp_meta.get("token_usage") or {}
    prompt_tokens = int(token_usage.get("prompt_tokens") or 0)
    completion_tokens = int(token_usage.get("completion_tokens") or 0)
    total_tokens = int(token_usage.get("total_tokens") or (prompt_tokens + completion_tokens))
    return prompt_tokens, completion_tokens, total_tokens


# ---------------------------------------------------------------------------
# LangGraph Nodes
# ---------------------------------------------------------------------------

def prepare_input_node(state: JobExtractionState) -> dict[str, Any]:
    raw_text = state.get("raw_text") or ""
    cleaned = _clean_raw_text(raw_text)

    alnum_count = sum(1 for ch in cleaned if ch.isalnum())
    if alnum_count < MIN_READABLE_ALNUM_CHARS:
        return {
            "error_code": "UNREADABLE_JOB_TEXT",
            "error_message": (
                f"Job posting rawText contains insufficient readable text "
                f"({alnum_count} alphanumeric chars)."
            ),
            "retryable": False,
        }

    heuristic_reason = _heuristic_non_job_reason(cleaned)
    if heuristic_reason:
        logger.info("Heuristic rejected jobPostingId=%s: %s", state.get("job_posting_id"), heuristic_reason)
        return {
            "is_valid_job": False,
            "error_code": "NOT_A_JOB_POSTING",
            "error_message": f"Input text does not appear to be a job posting: {heuristic_reason}",
            "retryable": False,
        }

    max_chars = max(2000, settings.JOB_EXTRACTION_MAX_INPUT_CHARS)
    truncated = len(cleaned) > max_chars
    if truncated:
        cleaned = cleaned[:max_chars]

    resolved_domain = (
        _normalize_domain(state.get("source_domain"))
        or _normalize_domain(state.get("canonical_url"))
        or _normalize_domain(state.get("page_url"))
    )

    logger.info(
        "Prepared jobPostingId=%s chars=%d truncated=%s sourceDomain=%s",
        state.get("job_posting_id"),
        len(cleaned),
        truncated,
        resolved_domain,
    )
    return {
        "cleaned_text": cleaned,
        "resolved_source_domain": resolved_domain,
        "input_truncated": truncated,
    }


def extract_job_node(state: JobExtractionState) -> dict[str, Any]:
    attempt = state.get("llm_attempts", 0) + 1
    validation_error = state.get("validation_error")

    template_vars = {
        "canonical_url": state.get("canonical_url") or "N/A",
        "page_url": state.get("page_url") or "N/A",
        "source_domain": state.get("resolved_source_domain") or "N/A",
        "raw_text": state["cleaned_text"],
    }
    human_content = (
        REPAIR_PROMPT_TEMPLATE.format(validation_error=validation_error, **template_vars)
        if validation_error
        else USER_PROMPT_TEMPLATE.format(**template_vars)
    )

    messages = [
        SystemMessage(content=SYSTEM_PROMPT),
        HumanMessage(content=human_content),
    ]

    try:
        llm = get_llm()
        structured_llm = llm.with_structured_output(
            ExtractedJobPostingDTO,
            method="json_schema",
            strict=False,
            include_raw=True,
        )
        call_start = time.perf_counter()
        result = structured_llm.invoke(messages)
        elapsed_ms = int((time.perf_counter() - call_start) * 1000)
    except ValueError as cfg_exc:
        return {
            "llm_attempts": attempt,
            "error_code": "LLM_CONFIG_ERROR",
            "error_message": str(cfg_exc),
            "retryable": False,
        }
    except Exception as exc:
        logger.exception(
            "OpenAI job extraction failed jobPostingId=%s attempt=%d",
            state.get("job_posting_id"),
            attempt,
        )
        return {
            "llm_attempts": attempt,
            "raw_extracted_job": None,
            "validation_error": f"LLM invocation failed: {exc}",
        }

    raw_msg = result.get("raw")
    parsed_job = result.get("parsed")
    parsing_error = result.get("parsing_error")

    in_tok, out_tok, tot_tok = _extract_token_usage(raw_msg)

    updates: dict[str, Any] = {
        "llm_attempts": attempt,
        "model_name": settings.OPENAI_MODEL,
        "prompt_version": PROMPT_VERSION,
        "prompt_tokens": state.get("prompt_tokens", 0) + in_tok,
        "completion_tokens": state.get("completion_tokens", 0) + out_tok,
        "total_tokens": state.get("total_tokens", 0) + tot_tok,
        "latency_ms": state.get("latency_ms", 0) + elapsed_ms,
    }

    if parsing_error is not None or parsed_job is None:
        updates["raw_extracted_job"] = None
        updates["validation_error"] = str(parsing_error or "Model returned empty structured output.")
    else:
        updates["raw_extracted_job"] = parsed_job
        updates["validation_error"] = None

    logger.info(
        "LLM job extraction attempt=%d jobPostingId=%s model=%s tokens=%d latencyMs=%d parsingError=%s",
        attempt,
        state.get("job_posting_id"),
        settings.OPENAI_MODEL,
        tot_tok,
        elapsed_ms,
        bool(updates.get("validation_error")),
    )
    return updates


def validate_and_score_node(state: JobExtractionState) -> dict[str, Any]:
    if state.get("error_code"):
        return {}

    validation_error = state.get("validation_error")
    raw_job = state.get("raw_extracted_job")
    attempts = state.get("llm_attempts", 0)
    max_attempts = state.get("max_llm_attempts", 1 + settings.JOB_EXTRACTION_MAX_LLM_RETRIES)

    if validation_error or raw_job is None:
        error_msg = validation_error or "Extracted job posting is empty."
        if attempts >= max_attempts:
            return {
                "error_code": "EXTRACTION_FAILED",
                "error_message": f"Job extraction failed after {attempts} attempts: {error_msg}",
                "retryable": False,
            }
        return {"validation_error": error_msg}

    sanitized = _sanitize_job_posting(
        job=raw_job,
        fallback_source_domain=state.get("resolved_source_domain"),
        fallback_description=state.get("cleaned_text", ""),
    )

    has_meaningful_data = any(
        [
            sanitized.title,
            sanitized.companyName,
            sanitized.skills,
        ]
    )
    if not has_meaningful_data:
        msg = "Model returned no recognizable job title, company name, or skills."
        if attempts >= max_attempts:
            return {
                "error_code": "EMPTY_EXTRACTION_RESULT",
                "error_message": msg,
                "retryable": False,
            }
        return {"validation_error": msg, "raw_extracted_job": None}

    confidence_score = _compute_confidence_score(sanitized)
    content_hash = _compute_content_hash(sanitized, state)
    raw_extracted_json = sanitized.model_dump(mode="json", exclude_none=True)
    total_latency_ms = max(
        state.get("latency_ms", 0),
        int((time.perf_counter() - state.get("started_monotonic", time.perf_counter())) * 1000),
    )

    logger.info(
        "Validated jobPostingId=%s company=%s title=%s skills=%d confidence=%.4f",
        state.get("job_posting_id"),
        sanitized.companyName,
        sanitized.title,
        len(sanitized.skills),
        confidence_score,
    )
    return {
        "extracted_job": sanitized,
        "raw_extracted_json": raw_extracted_json,
        "content_hash": content_hash,
        "confidence_score": confidence_score,
        "validation_error": None,
        "latency_ms": total_latency_ms,
    }

def _heuristic_non_job_reason(cleaned_text: str) -> str | None:
    words = _UNICODE_WORD_RE.findall(cleaned_text)
    if len(words) < MIN_JOB_WORDS:
        return f"Only {len(words)} readable words found; too sparse to be a job posting."

    non_ws_count = sum(1 for ch in cleaned_text if not ch.isspace())
    alpha_count = sum(1 for ch in cleaned_text if ch.isalpha())
    if non_ws_count > 0 and (alpha_count / non_ws_count) < 0.35:
        return "Text is mostly symbols or numbers rather than a readable job description."

    if len(words) >= 12:
        unique_ratio = len({w.lower() for w in words}) / len(words)
        if unique_ratio < 0.25:
            return "Text appears repetitive or spam-like rather than a job posting."

    return None


def classify_job_node(state: JobExtractionState) -> dict[str, Any]:
    if not settings.JOB_CLASSIFICATION_ENABLED:
        return {"is_valid_job": True}

    snippet = state["cleaned_text"][: max(500, settings.JOB_CLASSIFICATION_MAX_CHARS)]
    messages = [
        SystemMessage(content=CLASSIFIER_SYSTEM_PROMPT),
        HumanMessage(
            content=CLASSIFIER_USER_PROMPT_TEMPLATE.format(
                page_url=state.get("canonical_url") or state.get("page_url") or "N/A",
                source_domain=state.get("resolved_source_domain") or "N/A",
                snippet=snippet,
            )
        ),
    ]

    try:
        llm = get_llm()
        classifier_llm = llm.with_structured_output(
            JobRelevanceCheck,
            method="json_schema",
            strict=False,
            include_raw=True,
        )
        call_start = time.perf_counter()
        result = classifier_llm.invoke(messages)
        elapsed_ms = int((time.perf_counter() - call_start) * 1000)
    except ValueError as cfg_exc:
        return {
            "error_code": "LLM_CONFIG_ERROR",
            "error_message": str(cfg_exc),
            "retryable": False,
        }
    except Exception as exc:  # noqa: BLE001
        # Fail open on transient classifier errors so real postings are not wrongly rejected
        logger.warning(
            "Job relevance classifier failed for jobPostingId=%s; proceeding to extraction: %s",
            state.get("job_posting_id"),
            exc,
        )
        return {"is_valid_job": True}

    raw_msg = result.get("raw")
    check: JobRelevanceCheck | None = result.get("parsed")
    parsing_error = result.get("parsing_error")
    in_tok, out_tok, tot_tok = _extract_token_usage(raw_msg)

    telemetry = {
        "prompt_tokens": state.get("prompt_tokens", 0) + in_tok,
        "completion_tokens": state.get("completion_tokens", 0) + out_tok,
        "total_tokens": state.get("total_tokens", 0) + tot_tok,
        "latency_ms": state.get("latency_ms", 0) + elapsed_ms,
    }

    if parsing_error is not None or check is None:
        logger.warning(
            "Job relevance classifier returned unparseable output for jobPostingId=%s; proceeding: %s",
            state.get("job_posting_id"),
            parsing_error,
        )
        return {**telemetry, "is_valid_job": True}

    logger.info(
        "Classified jobPostingId=%s is_job=%s type=%s confidence=%.2f tokens=%d latencyMs=%d",
        state.get("job_posting_id"),
        check.is_job_posting,
        check.document_type,
        check.confidence,
        tot_tok,
        elapsed_ms,
    )

    if not check.is_job_posting and check.confidence >= settings.JOB_CLASSIFICATION_MIN_CONFIDENCE:
        return {
            **telemetry,
            "is_valid_job": False,
            "classification_confidence": check.confidence,
            "detected_document_type": check.document_type,
            "classification_reason": check.reason,
            "error_code": "NOT_A_JOB_POSTING",
            "error_message": (
                f"Input text does not appear to be a job posting "
                f"(detected: {check.document_type}, confidence: {check.confidence:.2f}). "
                f"{check.reason}"
            ),
            "retryable": False,
        }

    return {
        **telemetry,
        "is_valid_job": True,
        "classification_confidence": check.confidence,
        "detected_document_type": check.document_type,
        "classification_reason": check.reason,
    }