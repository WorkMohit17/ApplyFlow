import hashlib
import io
import logging
import re
import time
from functools import lru_cache
from typing import Any

import pymupdf
import pymupdf4llm
from docx import Document
from docx.table import Table
from docx.text.hyperlink import Hyperlink
from docx.text.paragraph import Paragraph
from langchain_core.messages import HumanMessage, SystemMessage
from langchain_openai import ChatOpenAI

from config import minio_storage, settings
from schemas import ExtractedProfileDTO

from .prompts import (
    CLASSIFIER_SYSTEM_PROMPT,
    CLASSIFIER_USER_PROMPT_TEMPLATE,
    PROMPT_VERSION,
    REPAIR_PROMPT_TEMPLATE,
    SYSTEM_PROMPT,
    USER_PROMPT_TEMPLATE,
)
from .state import ProfileExtractionState, ResumeRelevanceCheck

logger = logging.getLogger(__name__)

MIN_EXTRACTED_ALNUM_CHARS = 40
MIN_RESUME_WORDS = 15
_UNICODE_WORD_RE = re.compile(r"[^\W\d_]{2,}", re.UNICODE)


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
# Document Parsing Helpers (PDF via PyMuPDF4LLM, DOCX via python-docx)
# ---------------------------------------------------------------------------

def _parse_pdf_bytes(file_bytes: bytes) -> tuple[str, list[str]]:
    links: list[str] = []
    seen_urls: set[str] = set()

    with pymupdf.open(stream=file_bytes, filetype="pdf") as doc:
        if doc.needs_pass:
            raise ValueError("PDF is password-protected and cannot be parsed.")

        markdown_text = pymupdf4llm.to_markdown(doc) or ""

        for page in doc:
            for link in page.get_links():
                if link.get("kind") != pymupdf.LINK_URI:
                    continue
                uri = (link.get("uri") or "").strip()
                if not uri or uri in seen_urls:
                    continue
                seen_urls.add(uri)

                label = ""
                rect = link.get("from")
                if rect is not None:
                    try:
                        label = " ".join(page.get_textbox(rect).split())
                    except Exception:  # noqa: BLE001
                        label = ""

                entry = f"- [{label}]({uri})" if label and label != uri else f"- {uri}"
                links.append(entry)

    full_text = markdown_text.strip()
    missing_link_lines = [
        line for line in links
        if not any(url in full_text for url in re.findall(r"https?://\S+|mailto:\S+", line))
    ]
    if missing_link_lines:
        full_text = f"{full_text}\n\n## Embedded Hyperlinks\n" + "\n".join(missing_link_lines)

    return full_text.strip(), links


def _paragraph_to_markdown(paragraph: Paragraph) -> tuple[str, list[str]]:
    parts: list[str] = []
    found_links: list[str] = []

    for item in paragraph.iter_inner_content():
        if isinstance(item, Hyperlink):
            url = (item.url or item.address or "").strip()
            label = " ".join((item.text or "").split())
            if url:
                found_links.append(url)
                if label and label != url:
                    parts.append(f"[{label}]({url})")
                else:
                    parts.append(url)
            elif label:
                parts.append(label)
        else:
            text = getattr(item, "text", "")
            if text:
                parts.append(text)

    combined = re.sub(r"[ \t]+", " ", "".join(parts)).strip()
    if not combined:
        return "", found_links

    style_name = (paragraph.style.name or "").lower() if paragraph.style else ""
    if style_name.startswith("heading"):
        return f"## {combined}", found_links
    if "list" in style_name:
        return f"- {combined}", found_links
    return combined, found_links


def _table_to_markdown(table: Table) -> tuple[str, list[str]]:
    rows_md: list[str] = []
    table_links: list[str] = []

    for row in table.rows:
        seen_tcs = set()
        cells_text: list[str] = []
        for cell in row.cells:
            if cell._tc in seen_tcs:
                continue
            seen_tcs.add(cell._tc)

            cell_parts: list[str] = []
            for p in cell.paragraphs:
                line, p_links = _paragraph_to_markdown(p)
                table_links.extend(p_links)
                if line:
                    cell_parts.append(line)

            cell_value = " | ".join(cell_parts).replace("\n", " ").strip()
            cells_text.append(cell_value)

        if any(cells_text):
            rows_md.append("| " + " | ".join(cells_text) + " |")

    if not rows_md:
        return "", table_links

    if len(rows_md) >= 2:
        col_count = max(1, rows_md[0].count("|") - 1)
        separator = "| " + " | ".join(["---"] * col_count) + " |"
        rows_md.insert(1, separator)

    return "\n".join(rows_md), table_links


def _extract_docx_container_lines(container: Any) -> tuple[list[str], list[str]]:
    lines: list[str] = []
    links: list[str] = []

    for block in container.iter_inner_content():
        if isinstance(block, Paragraph):
            line, p_links = _paragraph_to_markdown(block)
            links.extend(p_links)
            if line:
                lines.append(line)
        elif isinstance(block, Table):
            md_table, t_links = _table_to_markdown(block)
            links.extend(t_links)
            if md_table:
                lines.append(md_table)

    return lines, links


def _parse_docx_bytes(file_bytes: bytes) -> tuple[str, list[str]]:
    doc = Document(io.BytesIO(file_bytes))
    sections_out: list[str] = []
    all_links: list[str] = []

    # Headers & footers often store name, phone, email, and social URLs
    header_lines: list[str] = []
    footer_lines: list[str] = []
    for section in doc.sections:
        if not section.header.is_linked_to_previous:
            h_lines, h_links = _extract_docx_container_lines(section.header)
            header_lines.extend(h_lines)
            all_links.extend(h_links)
        if not section.footer.is_linked_to_previous:
            f_lines, f_links = _extract_docx_container_lines(section.footer)
            footer_lines.extend(f_lines)
            all_links.extend(f_links)

    if header_lines:
        sections_out.append("## Document Header\n" + "\n".join(header_lines))

    body_lines, body_links = _extract_docx_container_lines(doc)
    all_links.extend(body_links)
    if body_lines:
        sections_out.append("\n\n".join(body_lines))

    if footer_lines:
        sections_out.append("## Document Footer\n" + "\n".join(footer_lines))

    dedup_links = list(dict.fromkeys(all_links))
    return "\n\n".join(sections_out).strip(), dedup_links


# ---------------------------------------------------------------------------
# Normalization & Confidence Helpers
# ---------------------------------------------------------------------------

def _to_skill_slug(raw_name: str) -> str:
    value = raw_name.strip().lower()
    value = value.replace("c++", "c-plus-plus").replace("c#", "c-sharp").replace(".net", "dotnet")
    value = re.sub(r"[^a-z0-9]+", "-", value)
    return value.strip("-")


def _sanitize_profile(profile: ExtractedProfileDTO) -> ExtractedProfileDTO:
    dedup_skills: dict[str, Any] = {}
    for skill in profile.skills:
        name = (skill.skillName or "").strip()
        if not name:
            continue
        slug = _to_skill_slug(skill.normalizedSkill or name)
        confidence = skill.confidence
        if confidence is not None:
            confidence = max(0, min(100, int(confidence)))

        cleaned_skill = skill.model_copy(
            update={
                "skillName": name,
                "normalizedSkill": slug,
                "confidence": confidence,
            }
        )
        existing = dedup_skills.get(slug)
        if existing is None or (cleaned_skill.confidence or 0) > (existing.confidence or 0):
            dedup_skills[slug] = cleaned_skill

    cleaned_experiences = []
    for exp in profile.experienceEntries:
        bullets = [b.strip() for b in exp.extractedBullets if b and b.strip()]
        cleaned_experiences.append(exp.model_copy(update={"extractedBullets": bullets}))

    cleaned_projects = []
    for proj in profile.projects:
        bullets = [b.strip() for b in proj.extractedBullets if b and b.strip()]
        tech_stack = [t.strip() for t in proj.techStack if t and t.strip()]
        cleaned_projects.append(
            proj.model_copy(update={"extractedBullets": bullets, "techStack": tech_stack})
        )

    total_months = profile.totalExperienceMonths if profile.totalExperienceMonths is not None else 0
    total_months = max(0, total_months)

    return profile.model_copy(
        update={
            "totalExperienceMonths": total_months,
            "skills": list(dedup_skills.values()),
            "experienceEntries": cleaned_experiences,
            "projects": cleaned_projects,
        }
    )


def _compute_confidence_score(profile: ExtractedProfileDTO, source_text: str) -> float:
    score = 0.0
    if profile.fullName:
        score += 0.15
    if profile.email:
        score += 0.15 if profile.email.lower() in source_text.lower() else 0.08
    if profile.phoneNumber:
        score += 0.10
    if profile.location:
        score += 0.05
    if profile.headline or profile.summary:
        score += 0.10
    if profile.skills:
        score += 0.15
    if profile.experienceEntries:
        score += 0.15
    if profile.educationEntries:
        score += 0.10
    if profile.projects or profile.certifications:
        score += 0.05
    return round(min(1.0, score), 4)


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

def download_resume_node(state: ProfileExtractionState) -> dict[str, Any]:
    storage_key = state["storage_key"]
    try:
        file_bytes = minio_storage.download_object(storage_key)
        if not file_bytes:
            return {
                "error_code": "EMPTY_DOCUMENT",
                "error_message": f"Downloaded empty resume file from MinIO key={storage_key}",
                "retryable": False,
            }
        logger.info(
            "Downloaded resumeId=%s fileType=%s (%d bytes) from key=%s",
            state.get("resume_id"),
            state.get("file_type"),
            len(file_bytes),
            storage_key,
        )
        return {"file_bytes": file_bytes}
    except Exception as exc:
        logger.exception("MinIO download failed for resumeId=%s key=%s", state.get("resume_id"), storage_key)
        return {
            "error_code": "MINIO_DOWNLOAD_ERROR",
            "error_message": f"Failed to download resume from storage: {exc}",
            "retryable": False,
        }


def parse_document_node(state: ProfileExtractionState) -> dict[str, Any]:
    file_bytes = state["file_bytes"]
    file_type = (state.get("file_type") or "").upper()

    try:
        if file_type == "PDF":
            extracted_text, extracted_links = _parse_pdf_bytes(file_bytes)
        elif file_type == "DOCX":
            extracted_text, extracted_links = _parse_docx_bytes(file_bytes)
        else:
            return {
                "error_code": "UNSUPPORTED_FILE_TYPE",
                "error_message": f"Unsupported resume file type: {file_type}",
                "retryable": False,
            }
    except ValueError as exc:
        return {
            "error_code": "UNREADABLE_DOCUMENT",
            "error_message": str(exc),
            "retryable": False,
        }
    except Exception as exc:
        logger.exception("Document parsing failed for resumeId=%s fileType=%s", state.get("resume_id"), file_type)
        return {
            "error_code": "DOCUMENT_PARSE_ERROR",
            "error_message": f"Failed to parse {file_type} resume: {exc}",
            "retryable": False,
        }

    alnum_count = sum(1 for ch in extracted_text if ch.isalnum())
    if alnum_count < MIN_EXTRACTED_ALNUM_CHARS:
        return {
            "error_code": "UNREADABLE_DOCUMENT",
            "error_message": (
                f"{file_type} contains insufficient selectable text "
                f"({alnum_count} alphanumeric chars; possibly scanned image-only file)."
            ),
            "retryable": False,
        }

    heuristic_reason = _heuristic_non_resume_reason(extracted_text)
    if heuristic_reason:
        logger.info("Heuristic rejected resumeId=%s: %s", state.get("resume_id"), heuristic_reason)
        return {
            "is_valid_resume": False,
            "error_code": "NOT_A_RESUME",
            "error_message": f"Uploaded document does not appear to be a resume: {heuristic_reason}",
            "retryable": False,
        }

    normalized_for_hash = re.sub(r"\s+", " ", extracted_text).strip().lower()
    content_hash = hashlib.sha256(normalized_for_hash.encode("utf-8")).hexdigest()

    logger.info(
        "Parsed resumeId=%s fileType=%s chars=%d links=%d",
        state.get("resume_id"),
        file_type,
        len(extracted_text),
        len(extracted_links),
    )
    return {
        "extracted_text": extracted_text,
        "extracted_links": extracted_links,
        "content_hash": content_hash,
    }


def extract_profile_node(state: ProfileExtractionState) -> dict[str, Any]:
    attempt = state.get("llm_attempts", 0) + 1
    validation_error = state.get("validation_error")

    if validation_error:
        human_content = REPAIR_PROMPT_TEMPLATE.format(
            validation_error=validation_error,
            resume_text=state["extracted_text"],
        )
    else:
        human_content = USER_PROMPT_TEMPLATE.format(
            resume_text=state["extracted_text"],
        )

    messages = [
        SystemMessage(content=SYSTEM_PROMPT),
        HumanMessage(content=human_content),
    ]

    try:
        llm = get_llm()
        structured_llm = llm.with_structured_output(
            ExtractedProfileDTO,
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
            "OpenAI extraction call failed resumeId=%s attempt=%d",
            state.get("resume_id"),
            attempt,
        )
        return {
            "llm_attempts": attempt,
            "raw_extracted_profile": None,
            "validation_error": f"LLM invocation failed: {exc}",
        }

    raw_msg = result.get("raw")
    parsed_profile = result.get("parsed")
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

    if parsing_error is not None or parsed_profile is None:
        updates["raw_extracted_profile"] = None
        updates["validation_error"] = str(parsing_error or "Model returned empty structured output.")
    else:
        updates["raw_extracted_profile"] = parsed_profile
        updates["validation_error"] = None

    logger.info(
        "LLM extraction attempt=%d resumeId=%s model=%s tokens=%d latencyMs=%d parsingError=%s",
        attempt,
        state.get("resume_id"),
        settings.OPENAI_MODEL,
        tot_tok,
        elapsed_ms,
        bool(updates.get("validation_error")),
    )
    return updates


def validate_and_score_node(state: ProfileExtractionState) -> dict[str, Any]:
    if state.get("error_code"):
        return {}

    validation_error = state.get("validation_error")
    raw_profile = state.get("raw_extracted_profile")
    attempts = state.get("llm_attempts", 0)
    max_attempts = state.get("max_llm_attempts", 1 + settings.PROFILE_EXTRACTION_MAX_LLM_RETRIES)

    if validation_error or raw_profile is None:
        error_msg = validation_error or "Extracted profile is empty."
        if attempts >= max_attempts:
            return {
                "error_code": "EXTRACTION_FAILED",
                "error_message": f"Profile extraction failed after {attempts} attempts: {error_msg}",
                "retryable": False,
            }
        return {"validation_error": error_msg}

    sanitized = _sanitize_profile(raw_profile)
    has_meaningful_data = any(
        [
            sanitized.fullName,
            sanitized.email,
            sanitized.skills,
            sanitized.experienceEntries,
            sanitized.educationEntries,
            sanitized.projects,
            sanitized.certifications,
        ]
    )

    if not has_meaningful_data:
        msg = "Model returned no recognizable candidate identity, skills, experience, education, or projects."
        if attempts >= max_attempts:
            return {
                "error_code": "EMPTY_EXTRACTION_RESULT",
                "error_message": msg,
                "retryable": False,
            }
        return {"validation_error": msg, "raw_extracted_profile": None}

    confidence_score = _compute_confidence_score(sanitized, state.get("extracted_text", ""))
    total_latency_ms = max(
        state.get("latency_ms", 0),
        int((time.perf_counter() - state.get("started_monotonic", time.perf_counter())) * 1000),
    )

    logger.info(
        "Validated resumeId=%s skills=%d exp=%d edu=%d projects=%d confidence=%.4f",
        state.get("resume_id"),
        len(sanitized.skills),
        len(sanitized.experienceEntries),
        len(sanitized.educationEntries),
        len(sanitized.projects),
        confidence_score,
    )
    return {
        "extracted_profile": sanitized,
        "confidence_score": confidence_score,
        "validation_error": None,
        "latency_ms": total_latency_ms,
    }

def _heuristic_non_resume_reason(extracted_text: str) -> str | None:
    words = _UNICODE_WORD_RE.findall(extracted_text)
    if len(words) < MIN_RESUME_WORDS:
        return f"Only {len(words)} readable words found; too sparse to be a resume."

    non_ws_count = sum(1 for ch in extracted_text if not ch.isspace())
    alpha_count = sum(1 for ch in extracted_text if ch.isalpha())
    if non_ws_count > 0 and (alpha_count / non_ws_count) < 0.35:
        return "Document text is mostly symbols or numbers rather than a readable resume."

    unique_ratio = len({w.lower() for w in words}) / len(words)
    if unique_ratio < 0.25:
        return "Document text appears repetitive or spam-like rather than a resume."

    return None


def classify_resume_node(state: ProfileExtractionState) -> dict[str, Any]:
    if not settings.RESUME_CLASSIFICATION_ENABLED:
        return {"is_valid_resume": True}

    snippet = state["extracted_text"][: max(500, settings.RESUME_CLASSIFICATION_MAX_CHARS)]
    messages = [
        SystemMessage(content=CLASSIFIER_SYSTEM_PROMPT),
        HumanMessage(
            content=CLASSIFIER_USER_PROMPT_TEMPLATE.format(
                file_type=(state.get("file_type") or "UNKNOWN").upper(),
                snippet=snippet,
            )
        ),
    ]

    try:
        llm = get_llm()
        classifier_llm = llm.with_structured_output(
            ResumeRelevanceCheck,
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
        logger.warning(
            "Resume relevance classifier failed for resumeId=%s; proceeding to extraction: %s",
            state.get("resume_id"),
            exc,
        )
        return {"is_valid_resume": True}

    raw_msg = result.get("raw")
    check: ResumeRelevanceCheck | None = result.get("parsed")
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
            "Resume relevance classifier returned unparseable output for resumeId=%s; proceeding: %s",
            state.get("resume_id"),
            parsing_error,
        )
        return {**telemetry, "is_valid_resume": True}

    logger.info(
        "Classified resumeId=%s is_resume=%s type=%s confidence=%.2f tokens=%d latencyMs=%d",
        state.get("resume_id"),
        check.is_resume,
        check.document_type,
        check.confidence,
        tot_tok,
        elapsed_ms,
    )

    if not check.is_resume and check.confidence >= settings.RESUME_CLASSIFICATION_MIN_CONFIDENCE:
        return {
            **telemetry,
            "is_valid_resume": False,
            "classification_confidence": check.confidence,
            "detected_document_type": check.document_type,
            "classification_reason": check.reason,
            "error_code": "NOT_A_RESUME",
            "error_message": (
                f"Uploaded document does not appear to be a resume "
                f"(detected: {check.document_type}, confidence: {check.confidence:.2f}). "
                f"{check.reason}"
            ),
            "retryable": False,
        }

    return {
        **telemetry,
        "is_valid_resume": True,
        "classification_confidence": check.confidence,
        "detected_document_type": check.document_type,
        "classification_reason": check.reason,
    }