import { useEffect, useState } from "react";
import { emitWalletUpdated } from "../../api/billing.js";
import {
  API_ENDPOINTS,
  API_HOST,
  apiFetch,
  isInputValidationError,
} from "../../config/api.js";
import { sanitizeUserError } from "../../utils/errorMessages.js";

const POLL_INTERVAL_MS = 2000;
const COMPARISON_STORAGE_KEY = "applyflow_job_comparisons";

function getComparisonKey(userId, savedJobId, jobPostingId, resumeId) {
  return `${API_HOST}:${userId}:${savedJobId || "none"}:${jobPostingId}:${
    resumeId || "none"
  }`;
}

async function loadStoredComparisonMeta(
  userId,
  savedJobId,
  jobPostingId,
  resumeId
) {
  if (!userId || !jobPostingId || !resumeId) return null;
  const key = getComparisonKey(userId, savedJobId, jobPostingId, resumeId);

  if (typeof chrome !== "undefined" && chrome.storage?.local) {
    return new Promise((resolve) => {
      chrome.storage.local.get([COMPARISON_STORAGE_KEY], (res) => {
        const map = res?.[COMPARISON_STORAGE_KEY] || {};
        const entry = map[key];
        resolve(
          entry?.id && entry?.apiHost === API_HOST ? entry : null
        );
      });
    });
  }

  try {
    const raw = window.localStorage.getItem(COMPARISON_STORAGE_KEY);
    const map = raw ? JSON.parse(raw) : {};
    const entry = map[key];
    return entry?.id && entry?.apiHost === API_HOST ? entry : null;
  } catch {
    return null;
  }
}

function saveStoredComparisonMeta(
  userId,
  savedJobId,
  jobPostingId,
  resumeId,
  comparisonData
) {
  if (!userId || !jobPostingId || !resumeId) return;
  const key = getComparisonKey(userId, savedJobId, jobPostingId, resumeId);
  const meta = comparisonData?.id
    ? {
        id: comparisonData.id,
        status: comparisonData.status,
        apiHost: API_HOST,
        jobPostingId,
        resumeId,
        savedJobId: savedJobId || null,
      }
    : null;

  if (typeof chrome !== "undefined" && chrome.storage?.local) {
    chrome.storage.local.get([COMPARISON_STORAGE_KEY], (res) => {
      const map = { ...(res?.[COMPARISON_STORAGE_KEY] || {}) };
      if (meta) {
        map[key] = meta;
      } else {
        delete map[key];
      }
      chrome.storage.local.set({ [COMPARISON_STORAGE_KEY]: map });
    });
    return;
  }

  try {
    const raw = window.localStorage.getItem(COMPARISON_STORAGE_KEY);
    const map = raw ? JSON.parse(raw) : {};
    if (meta) {
      map[key] = meta;
    } else {
      delete map[key];
    }
    window.localStorage.setItem(COMPARISON_STORAGE_KEY, JSON.stringify(map));
  } catch {
    // Ignore storage quota errors.
  }
}

export default function ComparisonSection({
  jobPostingId,
  savedJobId,
  userId,
  activeResume,
}) {
  const [comparison, setComparison] = useState(null);
  const [isStarting, setIsStarting] = useState(false);
  const [errorMsg, setErrorMsg] = useState("");
  const [skillFilter, setSkillFilter] = useState("ALL");
  const [isShaking, setIsShaking] = useState(false);
  const [creditToast, setCreditToast] = useState(false);

  const resumeId = activeResume?.id || null;
  const comparisonId = comparison?.id;
  const status = comparison?.status;
  const isPolling = status === "PENDING" || status === "PROCESSING";
  const isCompleted = status === "COMPLETED";
  const isFailed = status === "FAILED";

  useEffect(() => {
    let active = true;
    setErrorMsg("");
    setComparison(null);

    if (!userId || !jobPostingId || !resumeId) {
      return undefined;
    }

    loadStoredComparisonMeta(userId, savedJobId, jobPostingId, resumeId).then(
      async (savedMeta) => {
        if (!active || !savedMeta?.id) return;
        try {
          const res = await apiFetch(
            API_ENDPOINTS.COMPARISONS.GET(savedMeta.id, userId),
            { method: "GET" }
          );
          const body = await res.json().catch(() => null);
          if (!active) return;

          const liveData = body?.data;
          const matchesJob =
            !liveData?.jobPostingId ||
            Number(liveData.jobPostingId) === Number(jobPostingId);
          const matchesResume =
            !liveData?.resumeId ||
            Number(liveData.resumeId) === Number(resumeId);

          if (!res.ok || !liveData || !matchesJob || !matchesResume) {
            saveStoredComparisonMeta(
              userId,
              savedJobId,
              jobPostingId,
              resumeId,
              null
            );
            return;
          }

          if (liveData.status === "WAITING_FOR_CREDITS") {
            saveStoredComparisonMeta(
              userId,
              savedJobId,
              jobPostingId,
              resumeId,
              null
            );
            return;
          }

          setComparison(liveData);
          saveStoredComparisonMeta(
            userId,
            savedJobId,
            jobPostingId,
            resumeId,
            liveData
          );
        } catch {
          // Leave clean Compare with Resume state if verification fails.
        }
      }
    );

    return () => {
      active = false;
    };
  }, [userId, savedJobId, jobPostingId, resumeId]);

  const triggerOutOfCreditsFeedback = () => {
    setIsShaking(true);
    setCreditToast(true);
    window.setTimeout(() => setIsShaking(false), 500);
    window.setTimeout(() => setCreditToast(false), 2800);
  };

  useEffect(() => {
    if (!comparisonId || !userId || !isPolling) {
      return undefined;
    }

    let cancelled = false;
    let timeoutId = null;

    const pollOnce = async () => {
      try {
        const res = await apiFetch(
          API_ENDPOINTS.COMPARISONS.GET(comparisonId, userId),
          { method: "GET" }
        );
        const body = await res.json().catch(() => null);
        if (cancelled) return;

        if (!res.ok || !body?.data) {
          const message = body?.error?.message || "";
          if (
            res.status === 402 ||
            message.toLowerCase().includes("insufficient credits")
          ) {
            setComparison(null);
            saveStoredComparisonMeta(
              userId,
              savedJobId,
              jobPostingId,
              resumeId,
              null
            );
            triggerOutOfCreditsFeedback();
            return;
          }
          setErrorMsg(
            sanitizeUserError(
              message,
              "Unable to check comparison status.",
              "comparison"
            )
          );
          return;
        }

        const nextData = body.data;
        if (nextData.status === "WAITING_FOR_CREDITS") {
          setComparison(null);
          saveStoredComparisonMeta(
            userId,
            savedJobId,
            jobPostingId,
            resumeId,
            null
          );
          triggerOutOfCreditsFeedback();
          return;
        }

        setComparison(nextData);
        saveStoredComparisonMeta(
          userId,
          savedJobId,
          jobPostingId,
          resumeId,
          nextData
        );

        if (
          nextData.status === "PENDING" ||
          nextData.status === "PROCESSING"
        ) {
          timeoutId = window.setTimeout(pollOnce, POLL_INTERVAL_MS);
          return;
        }

        if (nextData.status === "COMPLETED" || nextData.status === "FAILED") {
          emitWalletUpdated();
          if (typeof window !== "undefined") {
            window.dispatchEvent(new CustomEvent("applyflow:analytics-updated"));
          }
        }
      } catch {
        if (!cancelled) {
          timeoutId = window.setTimeout(pollOnce, POLL_INTERVAL_MS);
        }
      }
    };

    timeoutId = window.setTimeout(pollOnce, POLL_INTERVAL_MS);

    return () => {
      cancelled = true;
      if (timeoutId !== null) {
        window.clearTimeout(timeoutId);
      }
    };
  }, [comparisonId, isPolling, userId, savedJobId, jobPostingId, resumeId]);

  const handleCompare = async () => {
    if (!userId || !jobPostingId) return;
    if (!activeResume?.id || !activeResume?.profileId) {
      setErrorMsg(
        "Please select an active resume profile in Settings before comparing."
      );
      return;
    }

    setErrorMsg("");
    setIsStarting(true);
    try {
      const res = await apiFetch(API_ENDPOINTS.COMPARISONS.CREATE(userId), {
        method: "POST",
        body: JSON.stringify({
          jobPostingId,
          profileId: activeResume.profileId,
          resumeId: activeResume.id,
        }),
      });
      const body = await res.json().catch(() => null);
      if (!res.ok || !body?.data) {
        if (isInputValidationError(body)) return;
        const message = body?.error?.message || "";
        if (
          res.status === 402 ||
          message.toLowerCase().includes("insufficient credits")
        ) {
          triggerOutOfCreditsFeedback();
          return;
        }
        setErrorMsg(
          sanitizeUserError(
            message,
            "Unable to start resume comparison.",
            "comparison"
          )
        );
        return;
      }
      setComparison(body.data);
      saveStoredComparisonMeta(
        userId,
        savedJobId,
        jobPostingId,
        resumeId,
        body.data
      );
      emitWalletUpdated();
    } catch {
      setErrorMsg("Unable to connect right now. Please try again.");
    } finally {
      setIsStarting(false);
    }
  };

  const report = comparison?.comparisonReport || {};
  const breakdown = Array.isArray(report.skillBreakdown)
    ? report.skillBreakdown
    : [];
  const filteredBreakdown =
    skillFilter === "ALL"
      ? breakdown
      : breakdown.filter((item) => item.status === skillFilter);

  return (
    <section className="comparison-card" aria-label="Resume Comparison">
      <div className="comparison-cta-bar">
        <div>
          <h3 className="comparison-heading">Resume Match Analysis</h3>
          <p className="comparison-sub">
            {activeResume?.fileName
              ? `Compare against ${activeResume.fileName}`
              : "Select an active resume in Settings to compare"}
          </p>
        </div>

        {!isCompleted && (
          <button
            type="button"
            className={`btn-signup-gradient btn-compare-inline ${
              isShaking ? "btn-shake" : ""
            }`}
            onClick={handleCompare}
            disabled={isStarting || isPolling}
          >
            {isStarting || isPolling
              ? "Comparing..."
              : "Compare with Resume"}
          </button>
        )}
      </div>

      {creditToast && (
        <div className="credits-toast" role="status">
          Out of credits
        </div>
      )}

      {errorMsg && (
        <div className="api-error-box" role="alert">
          <p className="api-error-item">{errorMsg}</p>
        </div>
      )}

      {(isStarting || isPolling) && (
        <div
          className="comparison-polling-box comparison-polling-box--strip"
          role="status"
        >
          <div
            className="af-color-strip-loader"
            aria-label="Processing comparison"
          />
          <p className="dash-empty-sub">
            Analyzing your resume against job requirements...
          </p>
        </div>
      )}

      {isFailed && (
        <div className="api-error-box" role="alert">
          <p className="api-error-item">
            {sanitizeUserError(
              comparison?.errorMessage,
              "Comparison failed. Please try again.",
              "comparison"
            )}
          </p>
        </div>
      )}

      {isCompleted && (
        <div className="comparison-report">
          <div className="comparison-metrics-grid">
            <div className="metric-tile metric-tile--primary">
              <span className="metric-value">
                {typeof comparison.matchPercentage === "number"
                  ? `${comparison.matchPercentage.toFixed(1)}%`
                  : "—"}
              </span>
              <span className="metric-label">Overall Match</span>
            </div>
            <div className="metric-tile metric-tile--matched">
              <span className="metric-value">
                {comparison.matchSkillCount ?? 0}
              </span>
              <span className="metric-label">Matched Skills</span>
            </div>
            <div className="metric-tile metric-tile--partial">
              <span className="metric-value">
                {report.partialSkills?.length ?? 0}
              </span>
              <span className="metric-label">Partial Skills</span>
            </div>
            <div className="metric-tile metric-tile--missing">
              <span className="metric-value">
                {comparison.missingSkillCount ?? 0}
              </span>
              <span className="metric-label">Missing Skills</span>
            </div>
          </div>

          {report.summary && (
            <div className="comparison-block">
              <h4 className="resume-section-title">Summary</h4>
              <p className="comparison-text">{report.summary}</p>
            </div>
          )}

          {report.experienceAlignment && (
            <div className="comparison-block">
              <h4 className="resume-section-title">
                Experience Alignment (Score: {report.experienceAlignment.score}
                /100)
              </h4>
              <p className="comparison-text">
                {report.experienceAlignment.assessment}
              </p>
            </div>
          )}

          <div className="comparison-two-col">
            {report.strengths?.length > 0 && (
              <div className="comparison-list-box comparison-list-box--good">
                <h4 className="comparison-list-title">Strengths</h4>
                <ul className="resume-bullets">
                  {report.strengths.map((item, idx) => (
                    <li key={idx}>{item}</li>
                  ))}
                </ul>
              </div>
            )}

            {report.gaps?.length > 0 && (
              <div className="comparison-list-box comparison-list-box--gap">
                <h4 className="comparison-list-title">Key Gaps</h4>
                <ul className="resume-bullets">
                  {report.gaps.map((item, idx) => (
                    <li key={idx}>{item}</li>
                  ))}
                </ul>
              </div>
            )}
          </div>

          {breakdown.length > 0 && (
            <div className="comparison-block">
              <div className="breakdown-head">
                <h4 className="resume-section-title">
                  Skill Breakdown ({breakdown.length})
                </h4>
                <div className="breakdown-filters">
                  {["ALL", "MATCHED", "PARTIAL", "MISSING"].map((tab) => (
                    <button
                      key={tab}
                      type="button"
                      className={`breakdown-tab ${
                        skillFilter === tab ? "breakdown-tab--active" : ""
                      }`}
                      onClick={() => setSkillFilter(tab)}
                    >
                      {tab}
                    </button>
                  ))}
                </div>
              </div>

              <div className="breakdown-list">
                {filteredBreakdown.map((item, idx) => (
                  <div key={item.normalizedSkill || idx} className="breakdown-row">
                    <div className="breakdown-row-top">
                      <span className="breakdown-skill">{item.skill}</span>
                      <span
                        className={`breakdown-status breakdown-status--${(
                          item.status || ""
                        ).toLowerCase()}`}
                      >
                        {item.status}
                      </span>
                    </div>
                    {item.evidence && (
                      <p className="breakdown-evidence">{item.evidence}</p>
                    )}
                    {item.suggestion && (
                      <p className="breakdown-suggestion">
                        Tip: {item.suggestion}
                      </p>
                    )}
                  </div>
                ))}
              </div>
            </div>
          )}

          {report.recommendations?.length > 0 && (
            <div className="comparison-block">
              <h4 className="resume-section-title">Recommendations</h4>
              <ul className="resume-bullets">
                {report.recommendations.map((rec, idx) => (
                  <li key={idx}>{rec}</li>
                ))}
              </ul>
            </div>
          )}
        </div>
      )}
    </section>
  );
}
