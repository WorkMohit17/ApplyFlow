import time
from functools import lru_cache
from typing import Literal

from config import settings
from langgraph.graph import END, START, StateGraph
from schemas import JobComparisonRequestedEventDTO

from .nodes import (
    compare_profile_and_job_node,
    fetch_profile_node,
    prepare_comparison_node,
    validate_and_score_node,
)
from .prompts import PROMPT_VERSION
from .state import JobComparisonState


def _route_after_fetch(state: JobComparisonState) -> Literal["prepare_comparison", "__end__"]:
    if state.get("error_code"):
        return END
    return "prepare_comparison"


def _route_after_prepare(state: JobComparisonState) -> Literal["compare_profile_and_job", "__end__"]:
    if state.get("error_code"):
        return END
    return "compare_profile_and_job"


def _route_after_validation(state: JobComparisonState) -> Literal["compare_profile_and_job", "__end__"]:
    if state.get("comparison_report") is not None:
        return END
    if state.get("error_code"):
        return END
    if state.get("llm_attempts", 0) < state.get("max_llm_attempts", 1):
        return "compare_profile_and_job"
    return END


def build_job_comparison_graph():
    builder = StateGraph(JobComparisonState)

    builder.add_node("fetch_profile", fetch_profile_node)
    builder.add_node("prepare_comparison", prepare_comparison_node)
    builder.add_node("compare_profile_and_job", compare_profile_and_job_node)
    builder.add_node("validate_and_score", validate_and_score_node)

    builder.add_edge(START, "fetch_profile")
    builder.add_conditional_edges(
        "fetch_profile",
        _route_after_fetch,
        {"prepare_comparison": "prepare_comparison", END: END},
    )
    builder.add_conditional_edges(
        "prepare_comparison",
        _route_after_prepare,
        {"compare_profile_and_job": "compare_profile_and_job", END: END},
    )
    builder.add_edge("compare_profile_and_job", "validate_and_score")
    builder.add_conditional_edges(
        "validate_and_score",
        _route_after_validation,
        {"compare_profile_and_job": "compare_profile_and_job", END: END},
    )

    return builder.compile()


@lru_cache(maxsize=1)
def get_job_comparison_graph():
    return build_job_comparison_graph()


def run_job_comparison(
    request: JobComparisonRequestedEventDTO,
    correlation_id: str | None = None,
) -> JobComparisonState:
    initial_state: JobComparisonState = {
        "user_id": request.userId,
        "comparison_id": request.comparisonId,
        "profile_id": request.profileId,
        "resume_id": request.resumeId,
        "job_posting_id": request.jobPostingId,
        "quota_reservation_key": request.quotaReservationKey,
        "attempt_number": request.attemptNumber or 1,
        "correlation_id": correlation_id,
        "job_posting": request.jobPosting,
        "model_name": settings.OPENAI_MODEL,
        "prompt_version": PROMPT_VERSION,
        "llm_attempts": 0,
        "max_llm_attempts": 1 + max(0, settings.JOB_COMPARISON_MAX_LLM_RETRIES),
        "started_monotonic": time.perf_counter(),
        "prompt_tokens": 0,
        "completion_tokens": 0,
        "total_tokens": 0,
        "latency_ms": 0,
        "retryable": False,
    }

    graph = get_job_comparison_graph()
    return graph.invoke(initial_state, {"recursion_limit": 20})