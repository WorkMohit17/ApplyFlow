import { useEffect, useState } from "react";
import { API_ENDPOINTS, apiFetch } from "../config/api.js";
import { sanitizeUserError } from "../utils/errorMessages.js";

const POLL_INTERVAL_MS = 2000;

const STATUS_LABELS = {
  PENDING: "Queued for AI extraction...",
  PROCESSING: "Scanning skills, experience & education...",
  COMPLETED: "Resume extraction complete!",
  FAILED: "Resume extraction failed.",
};

const STAGES = [
  { key: "PENDING", label: "Queued" },
  { key: "PROCESSING", label: "Extracting" },
  { key: "COMPLETED", label: "Ready" },
];

export default function ResumeStatusScreen({
  resumeMeta,
  onRetryUpload,
  onOpenDashboard,
  embedded = false,
  onCompleted,
}) {
  const resumeId = resumeMeta?.resumeId;
  const [statusData, setStatusData] = useState({
    parsingStatus: resumeMeta?.parsingStatus || "PENDING",
    errorMessage: null,
  });
  const [apiError, setApiError] = useState("");

  useEffect(() => {
    if (!resumeId) {
      setApiError("Missing resume ID. Please upload your resume again.");
      return undefined;
    }

    let isCancelled = false;
    let timeoutId = null;

    const pollStatus = async () => {
      try {
        const response = await apiFetch(API_ENDPOINTS.RESUMES.STATUS(resumeId), {
          method: "GET",
        });

        const body = await response.json().catch(() => null);
        if (isCancelled) return;

        if (!response.ok) {
          setApiError(
            sanitizeUserError(
              body?.error?.message,
              "Unable to fetch resume status.",
              "resume"
            )
          );
          return;
        }

        const data = body?.data;
        if (!data) {
          setApiError("Unable to check resume status right now.");
          return;
        }

        setStatusData(data);

        if (data.parsingStatus === "COMPLETED" && onCompleted) {
          onCompleted(data);
          return;
        }

        if (
          data.parsingStatus === "PENDING" ||
          data.parsingStatus === "PROCESSING"
        ) {
          timeoutId = window.setTimeout(pollStatus, POLL_INTERVAL_MS);
        }
      } catch {
        if (!isCancelled) {
          setApiError(
            "Unable to connect right now while checking resume status."
          );
        }
      }
    };

    pollStatus();

    return () => {
      isCancelled = true;
      if (timeoutId) window.clearTimeout(timeoutId);
    };
  }, [resumeId]);

  const parsingStatus = statusData?.parsingStatus || "PENDING";
  const isCompleted = parsingStatus === "COMPLETED";
  const isFailed = parsingStatus === "FAILED" || Boolean(apiError);
  const isPolling = !isCompleted && !isFailed;
  const activeStageIndex = isCompleted
    ? 2
    : parsingStatus === "PROCESSING"
    ? 1
    : 0;

  const Wrapper = embedded ? "div" : "main";
  const wrapperClass = embedded
    ? "embedded-panel embedded-panel--center"
    : "popup popup--verified";

  return (
    <Wrapper className={wrapperClass}>
      {isCompleted ? (
        <div className="verified-badge verified-badge--pop" aria-hidden="true">
          <svg viewBox="0 0 48 48" fill="none">
            <circle cx="24" cy="24" r="24" fill="#ECFDF5" />
            <path
              d="M15.5 24.5L21 30L33 18"
              stroke="#059669"
              strokeWidth="3.2"
              strokeLinecap="round"
              strokeLinejoin="round"
            />
          </svg>
        </div>
      ) : isFailed ? (
        <div className="verified-badge" aria-hidden="true">
          <svg viewBox="0 0 48 48" fill="none">
            <circle cx="24" cy="24" r="24" fill="#FEF2F2" />
            <path
              d="M18 18L30 30M30 18L18 30"
              stroke="#DC2626"
              strokeWidth="3.2"
              strokeLinecap="round"
            />
          </svg>
        </div>
      ) : (
        <div className="scanner-stage" aria-hidden="true">
          <div className="scanner-pulse-ring" />
          <div className="scanner-doc">
            <div className="scanner-doc-header">
              <span className="scanner-avatar" />
              <div className="scanner-header-lines">
                <span className="scanner-line scanner-line--title" />
                <span className="scanner-line scanner-line--sub" />
              </div>
            </div>
            <span className="scanner-line" />
            <span className="scanner-line scanner-line--short" />
            <div className="scanner-chips">
              <span className="scanner-chip" />
              <span className="scanner-chip" />
              <span className="scanner-chip" />
            </div>
            <div className="scanner-beam" />
          </div>
          <span className="scanner-sparkle scanner-sparkle--1" />
          <span className="scanner-sparkle scanner-sparkle--2" />
        </div>
      )}

      <h1 className="auth-title">
        {isCompleted
          ? "Resume Ready"
          : isFailed
          ? "Extraction Failed"
          : "Analyzing Your Resume"}
      </h1>

      <p className="auth-subtitle">
        {apiError ||
          (statusData?.errorMessage
            ? sanitizeUserError(
                statusData.errorMessage,
                "Could not process this resume. Please upload a valid resume.",
                "resume"
              )
            : null) ||
          STATUS_LABELS[parsingStatus] ||
          "Checking resume status..."}
      </p>

      {!isFailed && (
        <div className="stage-stepper" aria-label="Extraction progress">
          {STAGES.map((stage, idx) => {
            const done = idx < activeStageIndex || isCompleted;
            const current = idx === activeStageIndex && !isCompleted;
            return (
              <div
                key={stage.key}
                className={`stage-step ${done ? "stage-step--done" : ""} ${
                  current ? "stage-step--active" : ""
                }`}
              >
                <span className="stage-dot" />
                <span className="stage-label">{stage.label}</span>
              </div>
            );
          })}
        </div>
      )}

      {resumeMeta?.fileName && (
        <div className="status-pill-row">
          <span className="status-file-pill">{resumeMeta.fileName}</span>
          <span
            className={`status-state-pill status-state-pill--${parsingStatus.toLowerCase()}`}
          >
            {parsingStatus}
          </span>
        </div>
      )}

      {isPolling && (
        <p className="polling-note">
          Building your structured profile automatically...
        </p>
      )}

      {isCompleted && !embedded && (
        <button
          type="button"
          className="btn-signup-gradient"
          onClick={onOpenDashboard}
        >
          Open Dashboard
        </button>
      )}

      {isFailed && (
        <button
          type="button"
          className="btn-signup-gradient"
          onClick={onRetryUpload}
        >
          Upload Another Resume
        </button>
      )}
    </Wrapper>
  );
}
