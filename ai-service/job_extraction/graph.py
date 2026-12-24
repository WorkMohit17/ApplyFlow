import time
from functools import lru_cache
from typing import Literal

from langgraph.graph import END, START, StateGraph

from config import settings
from schemas import JobExtractionRequestedEventDTO

from .nodes import (
    classify_job_node,
    extract_job_node,
    prepare_input_node,
    validate_and_score_node,
)
from .prompts import PROMPT_VERSION
from .state import JobExtractionState


def _route_after_prepare(state: JobExtractionState) -> Literal["classify_job", "__end__"]:
    if state.get("error_code"):
        return END
    return "classify_job"


def _route_after_classify(state: JobExtractionState) -> Literal["extract_job", "__end__"]:
    if state.get("error_code") or state.get("is_valid_job") is False:
        return END
    return "extract_job"


def _route_after_validation(state: JobExtractionState) -> Literal["extract_job", "__end__"]:
    if state.get("extracted_job") is not None:
        return END
    if state.get("error_code"):
        return END
    if state.get("llm_attempts", 0) < state.get("max_llm_attempts", 1):
        return "extract_job"
    return END


def build_job_extraction_graph():
    builder = StateGraph(JobExtractionState)

    builder.add_node("prepare_input", prepare_input_node)
    builder.add_node("classify_job", classify_job_node)
    builder.add_node("extract_job", extract_job_node)
    builder.add_node("validate_and_score", validate_and_score_node)

    builder.add_edge(START, "prepare_input")
    builder.add_conditional_edges(
        "prepare_input",
        _route_after_prepare,
        {"classify_job": "classify_job", END: END},
    )
    builder.add_conditional_edges(
        "classify_job",
        _route_after_classify,
        {"extract_job": "extract_job", END: END},
    )
    builder.add_edge("extract_job", "validate_and_score")
    builder.add_conditional_edges(
        "validate_and_score",
        _route_after_validation,
        {"extract_job": "extract_job", END: END},
    )

    return builder.compile()


@lru_cache(maxsize=1)
def get_job_extraction_graph():
    return build_job_extraction_graph()


def run_job_extraction(
    request: JobExtractionRequestedEventDTO,
    correlation_id: str | None = None,
) -> JobExtractionState:
    initial_state: JobExtractionState = {
        "user_id": request.userId,
        "capture_id": request.captureId,
        "job_posting_id": request.jobPostingId,
        "page_url": request.pageUrl,
        "canonical_url": request.canonicalUrl,
        "url_hash": request.urlHash,
        "raw_text": request.rawText,
        "raw_text_hash": request.rawTextHash,
        "source_domain": request.sourceDomain,
        "quota_reservation_key": request.quotaReservationKey,
        "attempt_number": request.attemptNumber or 1,
        "correlation_id": correlation_id,
        "is_valid_job": None,
        "model_name": settings.OPENAI_MODEL,
        "prompt_version": PROMPT_VERSION,
        "llm_attempts": 0,
        "max_llm_attempts": 1 + max(0, settings.JOB_EXTRACTION_MAX_LLM_RETRIES),
        "started_monotonic": time.perf_counter(),
        "prompt_tokens": 0,
        "completion_tokens": 0,
        "total_tokens": 0,
        "latency_ms": 0,
        "retryable": False,
    }

    graph = get_job_extraction_graph()
    return graph.invoke(initial_state, {"recursion_limit": 20})