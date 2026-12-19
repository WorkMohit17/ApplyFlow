import logging
import re
import time
from functools import lru_cache
from typing import Any

import httpx
from config import settings
from langchain_core.messages import HumanMessage, SystemMessage
from langchain_openai import ChatOpenAI
from schemas import ComparisonJobSnapshotDTO

from .prompts import (
    PROMPT_VERSION,
    REPAIR_PROMPT_TEMPLATE,
    SYSTEM_PROMPT,
    USER_PROMPT_TEMPLATE,
)
from .state import (
    CandidateProfileSnapshot,
    JobComparisonLLMOutput,
    JobComparisonState,
    SkillMatchItemDTO,
)

logger = logging.getLogger(__name__)

# Deterministic scoring weights (overall score rounded to DECIMAL(5,2))
SKILL_COMPONENT_WEIGHT = 0.75
EXPERIENCE_COMPONENT_WEIGHT = 0.15
ROLE_CONTEXT_COMPONENT_WEIGHT = 0.10

_STATUS_RANK = {
    "MISSING": 1,
    "PARTIAL": 2,
    "MATCHED": 3,
}
_STATUS_CREDIT = {
    "MATCHED": 1.0,
    "PARTIAL": 0.5,
    "MISSING": 0.0,
}
_IMPORTANCE_WEIGHT = {
    "REQUIRED": 2.0,
    "PREFERRED": 1.0,
    "NICE_TO_HAVE": 1.0,
    "UNSPECIFIED": 1.5,
}


# ---------------------------------------------------------------------------
# OpenAI LLM Factory (cached per process)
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
# Formatting, Normalization & Deterministic Scoring Helpers
# ---------------------------------------------------------------------------

def _format_date_label(value: str | None) -> str:
    if not value or not str(value).strip():
        return "N/A"
    return str(value).strip().split("T", 1)[0]


def _format_year_label(value: str | int | None) -> str:
    if value is None:
        return "?"
    if isinstance(value, int):
        return str(value)
    raw = str(value).strip()
    if len(raw) >= 4 and raw[:4].isdigit():
        return raw[:4]
    return raw or "?"


def _to_skill_slug(raw_name: str) -> str:
    value = raw_name.strip().lower()
    value = (
        value.replace("c++", "c-plus-plus")
        .replace("c#", "c-sharp")
        .replace(".net", "dotnet")
    )
    value = re.sub(r"[^a-z0-9]+", "-", value)
    return value.strip("-")


def _normalize_importance(raw: str | None) -> str:
    if not raw:
        return "UNSPECIFIED"
    upper = raw.strip().upper()
    if upper in ("REQUIRED", "MUST_HAVE", "MANDATORY"):
        return "REQUIRED"
    if upper in ("PREFERRED", "GOOD_TO_HAVE"):
        return "PREFERRED"
    if upper in ("NICE_TO_HAVE", "OPTIONAL", "BONUS"):
        return "NICE_TO_HAVE"
    return "UNSPECIFIED"


def _render_profile_markdown(profile: CandidateProfileSnapshot, max_chars: int) -> str:
    lines: list[str] = []

    if profile.fullName:
        lines.append(f"Name: {profile.fullName}")
    if profile.headline:
        lines.append(f"Headline: {profile.headline}")
    if profile.location:
        lines.append(f"Location: {profile.location}")
    exp_months = profile.totalExperienceMonths if profile.totalExperienceMonths is not None else 0
    lines.append(f"Total Experience: {exp_months} months (~{exp_months / 12:.1f} years)")
    if profile.summary:
        lines.append(f"\n## Summary\n{profile.summary.strip()}")

    if profile.skills:
        lines.append("\n## Skills")
        for s in profile.skills:
            meta: list[str] = []
            if s.proficiencyLevel:
                meta.append(s.proficiencyLevel)
            if s.yearsOfExperience is not None and s.yearsOfExperience > 0:
                meta.append(f"{s.yearsOfExperience}y")
            suffix = f" ({', '.join(meta)})" if meta else ""
            lines.append(f"- {s.skillName}{suffix}")

    if profile.experiences:
        lines.append("\n## Experience")
        for exp in profile.experiences:
            title_parts = [p for p in (exp.jobTitle, f"at {exp.companyName}" if exp.companyName else None) if p]
            header = " ".join(title_parts) or "Role"
            end_label = "Present" if exp.isCurrent else _format_date_label(exp.endDate)
            period = f"{_format_date_label(exp.startDate)} to {end_label}"
            extras = [x for x in (exp.employmentType, exp.location) if x]
            extra_str = f" | {' | '.join(extras)}" if extras else ""
            lines.append(f"### {header} ({period}{extra_str})")
            if exp.description:
                lines.append(exp.description.strip())
            if exp.extractedSkills:
                cleaned_exp_skills = [sk.strip() for sk in exp.extractedSkills if sk and sk.strip()]
                if cleaned_exp_skills:
                    lines.append("Skills: " + ", ".join(cleaned_exp_skills))

    if profile.projects:
        lines.append("\n## Projects")
        for proj in profile.projects:
            lines.append(f"### {proj.name}")
            if proj.description and proj.description.strip() != proj.name.strip():
                lines.append(proj.description.strip())
            if proj.techStack:
                lines.append("Tech stack: " + ", ".join(t.strip() for t in proj.techStack if t and t.strip()))
            for bullet in proj.extractedBullets:
                if bullet and bullet.strip():
                    lines.append(f"- {bullet.strip()}")

    if profile.educations:
        lines.append("\n## Education")
        for edu in profile.educations:
            deg = " ".join(p for p in (edu.degree, f"in {edu.field}" if edu.field else None) if p) or "Degree"
            inst = f" — {edu.institution}" if edu.institution else ""
            years = f" ({_format_year_label(edu.startYear)}-{_format_year_label(edu.endYear)})"
            grades = ""
            if edu.cgpa is not None:
                scale_part = f"/{edu.scale:g}" if edu.scale is not None else ""
                grades = f" | CGPA: {edu.cgpa}{scale_part}"
            elif edu.percentage is not None:
                grades = f" | {edu.percentage}%"
            lines.append(f"- {deg}{inst}{years}{grades}")

    if profile.certifications:
        lines.append("\n## Certifications")
        for cert in profile.certifications:
            issuer = f" ({cert.issuer})" if cert.issuer else ""
            date_label = f" [{_format_date_label(cert.issueDate)}]" if cert.issueDate else ""
            lines.append(f"- {cert.name}{issuer}{date_label}")

    rendered = "\n".join(lines).strip()
    if len(rendered) > max_chars:
        rendered = rendered[:max_chars] + "\n...[profile truncated]"
    return rendered


def _render_job_markdown(
    job: ComparisonJobSnapshotDTO,
    max_jd_chars: int,
) -> tuple[str, dict[str, str]]:
    lines: list[str] = []
    skill_importance_map: dict[str, str] = {}

    if job.title:
        lines.append(f"Title: {job.title}")
    if job.companyName:
        lines.append(f"Company: {job.companyName}")
    if job.workMode:
        lines.append(f"Work Mode: {job.workMode}")
    if job.employmentType:
        lines.append(f"Employment Type: {job.employmentType}")
    if job.experienceMin is not None or job.experienceMax is not None:
        exp_min = job.experienceMin if job.experienceMin is not None else 0
        exp_max = f"{job.experienceMax} years" if job.experienceMax is not None else "+"
        sep = "-" if job.experienceMax is not None else ""
        lines.append(f"Experience Required: {exp_min}{sep}{exp_max}")

    if job.skills:
        lines.append("\n## Extracted Skills")
        for sk in job.skills:
            name = (sk.name or "").strip()
            if not name:
                continue
            slug = _to_skill_slug(sk.slug or name)
            importance = _normalize_importance(sk.skillImportance)
            if slug:
                skill_importance_map[slug] = importance
            skill_importance_map[_to_skill_slug(name)] = importance

            tags = [t for t in (sk.skillType, sk.skillImportance) if t]
            suffix = f" ({', '.join(tags)})" if tags else ""
            lines.append(f"- {name}{suffix}")

    if job.description:
        desc = job.description.strip()
        if len(desc) > max_jd_chars:
            desc = desc[:max_jd_chars] + "\n...[description truncated]"
        lines.append(f"\n## Description\n{desc}")

    return "\n".join(lines).strip(), skill_importance_map


def _clean_str_list(items: list[str]) -> list[str]:
    seen = set()
    cleaned: list[str] = []
    for item in items:
        text = (item or "").strip()
        if not text:
            continue
        key = text.lower()
        if key not in seen:
            seen.add(key)
            cleaned.append(text)
    return cleaned


def _deduplicate_and_align_skills(
    items: list[SkillMatchItemDTO],
    job_importance_map: dict[str, str],
) -> list[SkillMatchItemDTO]:
    dedup: dict[str, SkillMatchItemDTO] = {}

    for item in items:
        name = (item.skill or "").strip()
        if not name:
            continue
        slug = _to_skill_slug(item.normalizedSkill or name)
        if not slug:
            continue

        resolved_importance = job_importance_map.get(slug) or job_importance_map.get(_to_skill_slug(name))
        if not resolved_importance or resolved_importance == "UNSPECIFIED":
            resolved_importance = _normalize_importance(item.importance)

        normalized_item = item.model_copy(
            update={
                "skill": name,
                "normalizedSkill": slug,
                "importance": resolved_importance,
                "evidence": (item.evidence or "").strip() or None,
                "suggestion": (item.suggestion or "").strip() or None,
            }
        )

        existing = dedup.get(slug)
        if existing is None or _STATUS_RANK[normalized_item.status] > _STATUS_RANK[existing.status]:
            dedup[slug] = normalized_item

    return list(dedup.values())


def _compute_weighted_skill_score(skills: list[SkillMatchItemDTO]) -> float:
    total_weight = 0.0
    earned_weight = 0.0
    for sk in skills:
        w = _IMPORTANCE_WEIGHT.get(sk.importance, 1.5)
        total_weight += w
        earned_weight += w * _STATUS_CREDIT.get(sk.status, 0.0)
    if total_weight <= 0.0:
        return 0.0
    return (earned_weight / total_weight) * 100.0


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

def fetch_profile_node(state: JobComparisonState) -> dict[str, Any]:
    base_url = (settings.PROFILE_SERVICE_URL or "").strip().rstrip("/")
    if not base_url:
        return {
            "error_code": "PROFILE_SERVICE_CONFIG_ERROR",
            "error_message": "PROFILE_SERVICE_URL is not configured in .env.",
            "retryable": False,
        }

    profile_id = state["profile_id"]
    resume_id = state["resume_id"]
    user_id = state["user_id"]

    path = settings.PROFILE_SERVICE_PROFILE_PATH.format(
        profile_id=profile_id,
        resume_id=resume_id,
        user_id=user_id,
    )
    if not path.startswith("/"):
        path = f"/{path}"
    url = f"{base_url}{path}"

    headers = {
        "Accept": "application/json",
        "X-User-Id": str(user_id),
    }

    max_attempts = 1 + max(0, settings.PROFILE_SERVICE_MAX_RETRIES)
    last_error = ""

    for attempt in range(1, max_attempts + 1):
        try:
            with httpx.Client(timeout=settings.PROFILE_SERVICE_TIMEOUT_SECONDS) as client:
                response = client.get(url, headers=headers)

            if response.status_code == 404:
                return {
                    "error_code": "PROFILE_NOT_FOUND",
                    "error_message": f"Candidate profile not found at {url} for userId={user_id}.",
                    "retryable": False,
                }

            if 400 <= response.status_code < 500:
                return {
                    "error_code": "PROFILE_FETCH_ERROR",
                    "error_message": (
                        f"profile-service returned HTTP {response.status_code} for "
                        f"profileId={profile_id}: {response.text[:300]}"
                    ),
                    "retryable": False,
                }

            if response.status_code >= 500:
                last_error = f"HTTP {response.status_code}: {response.text[:300]}"
                if attempt < max_attempts:
                    time.sleep(float(attempt))
                    continue
                return {
                    "error_code": "PROFILE_SERVICE_UNAVAILABLE",
                    "error_message": f"profile-service failed after {max_attempts} attempts: {last_error}",
                    "retryable": False,
                }

            payload = response.json()
            # Unwrap GlobalResponseHandler's APIResponse envelope: { "data": {...}, "timeStamp": "..." }
            if isinstance(payload, dict) and "data" in payload:
                raw_profile = payload["data"]
                if not isinstance(raw_profile, dict):
                    return {
                        "error_code": "INVALID_PROFILE_PAYLOAD",
                        "error_message": (
                            f"Expected object inside response 'data' for profileId={profile_id}, "
                            f"got {type(raw_profile).__name__}."
                        ),
                        "retryable": False,
                    }
            else:
                raw_profile = payload

            profile = CandidateProfileSnapshot.model_validate(raw_profile)
            logger.info(
                "Fetched candidate profileId=%s userId=%s skills=%d exp=%d edu=%d projects=%d",
                profile_id,
                user_id,
                len(profile.skills),
                len(profile.experiences),
                len(profile.educations),
                len(profile.projects),
            )
            return {"candidate_profile": profile}

        except (httpx.TimeoutException, httpx.TransportError) as exc:
            last_error = str(exc)
            logger.warning(
                "Transient error fetching profileId=%s from %s (attempt %d/%d): %s",
                profile_id,
                url,
                attempt,
                max_attempts,
                last_error,
            )
            if attempt < max_attempts:
                time.sleep(float(attempt))
                continue
            return {
                "error_code": "PROFILE_SERVICE_UNAVAILABLE",
                "error_message": f"Failed to reach profile-service after {max_attempts} attempts: {last_error}",
                "retryable": False,
            }
        except Exception as exc:
            logger.exception("Failed to parse CandidateProfileResponse for profileId=%s", profile_id)
            return {
                "error_code": "INVALID_PROFILE_PAYLOAD",
                "error_message": f"Invalid CandidateProfileResponse payload from profile-service: {exc}",
                "retryable": False,
            }

    return {
        "error_code": "PROFILE_SERVICE_UNAVAILABLE",
        "error_message": last_error or "Failed to fetch candidate profile.",
        "retryable": False,
    }


def prepare_comparison_node(state: JobComparisonState) -> dict[str, Any]:
    job = state.get("job_posting")
    profile = state.get("candidate_profile")

    if job is None or not any([job.title, job.description, job.skills]):
        return {
            "error_code": "MISSING_JOB_SNAPSHOT",
            "error_message": (
                f"JobComparisonRequestedEventDTO for jobPostingId={state.get('job_posting_id')} "
                "is missing a usable jobPosting snapshot (title, description, or skills)."
            ),
            "retryable": False,
        }

    if profile is None or not any(
        [
            profile.skills,
            profile.experiences,
            profile.projects,
            profile.educations,
            profile.summary,
        ]
    ):
        return {
            "error_code": "EMPTY_CANDIDATE_PROFILE",
            "error_message": (
                f"Candidate profileId={state.get('profile_id')} has no skills, experience, "
                "projects, education, or summary to compare."
            ),
            "retryable": False,
        }

    profile_md = _render_profile_markdown(
        profile,
        max_chars=max(2_000, settings.JOB_COMPARISON_MAX_PROFILE_CHARS),
    )
    job_md, importance_map = _render_job_markdown(
        job,
        max_jd_chars=max(2_000, settings.JOB_COMPARISON_MAX_JD_CHARS),
    )

    logger.info(
        "Prepared comparisonId=%s profileChars=%d jobChars=%d explicitJobSkills=%d",
        state.get("comparison_id"),
        len(profile_md),
        len(job_md),
        len(job.skills or []),
    )
    return {
        "profile_markdown": profile_md,
        "job_markdown": job_md,
        "job_skill_importance_map": importance_map,
        "job_has_explicit_skills": bool(job.skills),
    }


def compare_profile_and_job_node(state: JobComparisonState) -> dict[str, Any]:
    attempt = state.get("llm_attempts", 0) + 1
    validation_error = state.get("validation_error")

    template_vars = {
        "profile_markdown": state["profile_markdown"],
        "job_markdown": state["job_markdown"],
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
            JobComparisonLLMOutput,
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
            "OpenAI job comparison failed comparisonId=%s attempt=%d",
            state.get("comparison_id"),
            attempt,
        )
        return {
            "llm_attempts": attempt,
            "raw_comparison": None,
            "validation_error": f"LLM invocation failed: {exc}",
        }

    raw_msg = result.get("raw")
    parsed_output = result.get("parsed")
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

    if parsing_error is not None or parsed_output is None:
        updates["raw_comparison"] = None
        updates["validation_error"] = str(parsing_error or "Model returned empty structured output.")
    else:
        updates["raw_comparison"] = parsed_output
        updates["validation_error"] = None

    logger.info(
        "LLM comparison attempt=%d comparisonId=%s model=%s tokens=%d latencyMs=%d parsingError=%s",
        attempt,
        state.get("comparison_id"),
        settings.OPENAI_MODEL,
        tot_tok,
        elapsed_ms,
        bool(updates.get("validation_error")),
    )
    return updates


def validate_and_score_node(state: JobComparisonState) -> dict[str, Any]:
    if state.get("error_code"):
        return {}

    validation_error = state.get("validation_error")
    raw_comparison = state.get("raw_comparison")
    attempts = state.get("llm_attempts", 0)
    max_attempts = state.get("max_llm_attempts", 1 + settings.JOB_COMPARISON_MAX_LLM_RETRIES)

    if validation_error or raw_comparison is None:
        error_msg = validation_error or "Comparison output is empty."
        if attempts >= max_attempts:
            return {
                "error_code": "COMPARISON_FAILED",
                "error_message": f"Job comparison failed after {attempts} attempts: {error_msg}",
                "retryable": False,
            }
        return {"validation_error": error_msg}

    summary = (raw_comparison.summary or "").strip()
    if not summary:
        msg = "Comparison summary is empty."
        if attempts >= max_attempts:
            return {"error_code": "EMPTY_COMPARISON_RESULT", "error_message": msg, "retryable": False}
        return {"validation_error": msg, "raw_comparison": None}

    aligned_skills = _deduplicate_and_align_skills(
        raw_comparison.skillMatches,
        state.get("job_skill_importance_map", {}),
    )
    if state.get("job_has_explicit_skills") and not aligned_skills:
        msg = "Job posting includes explicit skills, but skillMatches returned empty."
        if attempts >= max_attempts:
            return {"error_code": "INCOMPLETE_COMPARISON_RESULT", "error_message": msg, "retryable": False}
        return {"validation_error": msg, "raw_comparison": None}

    matched_skills = [sk.skill for sk in aligned_skills if sk.status == "MATCHED"]
    partial_skills = [sk.skill for sk in aligned_skills if sk.status == "PARTIAL"]
    missing_skills = [sk.skill for sk in aligned_skills if sk.status == "MISSING"]

    exp_score = max(0, min(100, int(raw_comparison.experienceScore)))
    role_score = max(0, min(100, int(raw_comparison.roleContextScore)))

    if aligned_skills:
        skill_score = _compute_weighted_skill_score(aligned_skills)
        final_percentage = (
            SKILL_COMPONENT_WEIGHT * skill_score
            + EXPERIENCE_COMPONENT_WEIGHT * exp_score
            + ROLE_CONTEXT_COMPONENT_WEIGHT * role_score
        )
    else:
        skill_score = 0.0
        final_percentage = (exp_score * 0.6) + (role_score * 0.4)

    match_percentage = round(max(0.0, min(100.0, final_percentage)), 2)
    match_skill_count = len(matched_skills)
    missing_skill_count = len(missing_skills)

    profile = state.get("candidate_profile")
    job = state.get("job_posting")

    comparison_report: dict[str, Any] = {
        "summary": summary,
        "matchedSkills": matched_skills,
        "partialSkills": partial_skills,
        "missingSkills": missing_skills,
        "strengths": _clean_str_list(raw_comparison.strengths),
        "gaps": _clean_str_list(raw_comparison.gaps),
        "recommendations": _clean_str_list(raw_comparison.recommendations),
        "skillScore": round(skill_score, 2),
        "roleContextScore": role_score,
        "experienceAlignment": {
            "candidateExperienceMonths": profile.totalExperienceMonths if profile else 0,
            "jobExperienceMin": job.experienceMin if job else None,
            "jobExperienceMax": job.experienceMax if job else None,
            "score": exp_score,
            "assessment": (raw_comparison.experienceAssessment or "").strip(),
        },
        "skillBreakdown": [sk.model_dump(mode="json", exclude_none=True) for sk in aligned_skills],
    }

    total_latency_ms = max(
        state.get("latency_ms", 0),
        int((time.perf_counter() - state.get("started_monotonic", time.perf_counter())) * 1000),
    )

    logger.info(
        "Validated comparisonId=%s match=%.2f%% matched=%d partial=%d missing=%d",
        state.get("comparison_id"),
        match_percentage,
        match_skill_count,
        len(partial_skills),
        missing_skill_count,
    )
    return {
        "match_percentage": match_percentage,
        "match_skill_count": match_skill_count,
        "missing_skill_count": missing_skill_count,
        "comparison_report": comparison_report,
        "validation_error": None,
        "latency_ms": total_latency_ms,
    }