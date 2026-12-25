import time
from functools import lru_cache
from typing import Literal

from langgraph.graph import END, START, StateGraph

from config import settings
from schemas import ResumeExtractionRequestedEventDTO

from .nodes import (
    classify_resume_node,
    download_resume_node,
    extract_profile_node,
    parse_document_node,
    validate_and_score_node,
)
from .prompts import PROMPT_VERSION
from .state import ProfileExtractionState


def _route_after_download(state: ProfileExtractionState) -> Literal["parse_document", "__end__"]:
    if state.get("error_code"):
        return END
    return "parse_document"


def _route_after_parse(state: ProfileExtractionState) -> Literal["classify_resume", "__end__"]:
    if state.get("error_code"):
        return END
    return "classify_resume"


def _route_after_classify(state: ProfileExtractionState) -> Literal["extract_profile", "__end__"]:
    if state.get("error_code") or state.get("is_valid_resume") is False:
        return END
    return "extract_profile"


def _route_after_validation(state: ProfileExtractionState) -> Literal["extract_profile", "__end__"]:
    if state.get("extracted_profile") is not None:
        return END
    if state.get("error_code"):
        return END
    if state.get("llm_attempts", 0) < state.get("max_llm_attempts", 1):
        return "extract_profile"
    return END


def build_profile_extraction_graph():
    builder = StateGraph(ProfileExtractionState)

    builder.add_node("download_resume", download_resume_node)
    builder.add_node("parse_document", parse_document_node)
    builder.add_node("classify_resume", classify_resume_node)
    builder.add_node("extract_profile", extract_profile_node)
    builder.add_node("validate_and_score", validate_and_score_node)

    builder.add_edge(START, "download_resume")
    builder.add_conditional_edges(
        "download_resume",
        _route_after_download,
        {"parse_document": "parse_document", END: END},
    )
    builder.add_conditional_edges(
        "parse_document",
        _route_after_parse,
        {"classify_resume": "classify_resume", END: END},
    )
    builder.add_conditional_edges(
        "classify_resume",
        _route_after_classify,
        {"extract_profile": "extract_profile", END: END},
    )
    builder.add_edge("extract_profile", "validate_and_score")
    builder.add_conditional_edges(
        "validate_and_score",
        _route_after_validation,
        {"extract_profile": "extract_profile", END: END},
    )

    return builder.compile()


@lru_cache(maxsize=1)
def get_profile_extraction_graph():
    return build_profile_extraction_graph()


def run_profile_extraction(
    request: ResumeExtractionRequestedEventDTO,
    correlation_id: str | None = None,
) -> ProfileExtractionState:
    initial_state: ProfileExtractionState = {
        "user_id": request.userId,
        "resume_id": request.resumeId,
        "storage_key": request.storageKey,
        "file_type": request.fileType,
        "file_sha256": request.sha256,
        "quota_reservation_key": request.quotaReservationKey,
        "attempt_number": request.attemptNumber or 1,
        "correlation_id": correlation_id,
        "is_valid_resume": None,
        "model_name": settings.OPENAI_MODEL,
        "prompt_version": PROMPT_VERSION,
        "llm_attempts": 0,
        "max_llm_attempts": 1 + max(0, settings.PROFILE_EXTRACTION_MAX_LLM_RETRIES),
        "started_monotonic": time.perf_counter(),
        "prompt_tokens": 0,
        "completion_tokens": 0,
        "total_tokens": 0,
        "latency_ms": 0,
        "retryable": False,
    }

    graph = get_profile_extraction_graph()
    return graph.invoke(initial_state, {"recursion_limit": 20})