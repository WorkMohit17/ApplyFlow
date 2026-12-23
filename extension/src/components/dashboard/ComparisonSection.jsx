import { useEffect, useState } from "react";
import {
  API_ENDPOINTS,
  apiFetch,
  isInputValidationError,
} from "../../config/api.js";

const POLL_INTERVAL_MS = 2000;

export default function ComparisonSection({
  jobPostingId,
  userId,
  activeResume,
}) {
  const [comparison, setComparison] = useState(null);
  const [isStarting, setIsStarting] = useState(false);
  const [errorMsg, setErrorMsg] = useState("");
  const [skillFilter, setSkillFilter] = useState("ALL");
  const [isShaking, setIsShaking] = useState(false);
  const [creditToast, setCreditToast] = useState(false);

  const comparisonId = comparison?.id;
  const status = comparison?.status;

  useEffect(() => {
    if (
      !comparisonId ||
      !userId ||
      (status !== "PENDING" && status !== "PROCESSING")
    ) {
      return undefined;
    }

    let cancelled = false;
    const timeoutId = window.setTimeout(async () => {
      try {
        const res = await apiFetch(
          API_ENDPOINTS.COMPARISONS.GET(comparisonId, userId),
          { method: "GET" }
        );
        const body = await res.json().catch(() => null);
        if (cancelled) return;

        if (!res.ok || !body?.data) {
          const message =
            body?.error?.message || "Failed to fetch comparison status.";
          if (message.toLowerCase().includes("insufficient credits")) {
            setComparison(null);
            triggerOutOfCreditsFeedback();
            return;
          }
          setErrorMsg(message);
          return;
        }
        if (body.data.status === "WAITING_FOR_CREDITS") {
          setComparison(null);
          triggerOutOfCreditsFeedback();
          return;
        }
        setComparison(body.data);
      } catch {
        if (!cancelled) {
          setErrorMsg("Could not connect to server while polling comparison.");
        }
      }
    }, POLL_INTERVAL_MS);

    return () => {
      cancelled = true;
      window.clearTimeout(timeoutId);
    };
  }, [comparisonId, status, userId]);

  const triggerOutOfCreditsFeedback = () => {
    setIsShaking(true);
    setCreditToast(true);
    window.setTimeout(() => setIsShaking(false), 500);
    window.setTimeout(() => setCreditToast(false), 2800);
  };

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
        const message =
          body?.error?.message || "Unable to start resume comparison.";
        if (message.toLowerCase().includes("insufficient credits")) {
          triggerOutOfCreditsFeedback();
          return;
        }
        setErrorMsg(message);
        return;
      }
      setComparison(body.data);
    } catch {
      setErrorMsg("Could not connect to the server to compare resume.");
    } finally {
      setIsStarting(false);
    }
  };

  const isPolling = status === "PENDING" || status === "PROCESSING";
  const isCompleted = status === "COMPLETED";
  const isFailed = status === "FAILED";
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

        <button
          type="button"
          className={`btn-signup-gradient btn-compare-inline ${
            isShaking ? "btn-shake" : ""
          }`}
          onClick={handleCompare}
          disabled={isStarting || isPolling}
        >
          {isStarting
            ? "Starting..."
            : isPolling
            ? `${status}...`
            : isCompleted
            ? "Re-compare"
            : "Compare with Resume"}
        </button>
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

      {isPolling && (
        <div className="comparison-polling-box" role="status">
          <div
            className="status-spinner status-spinner--sm"
            aria-hidden="true"
          />
          <div>
            <strong>Status: {status}</strong>
            <p className="dash-empty-sub">
              Analyzing your resume against job requirements...
            </p>
          </div>
        </div>
      )}

      {isFailed && (
        <div className="api-error-box" role="alert">
          <p className="api-error-item">
            {comparison?.errorMessage ||
              "Comparison failed. Please try again."}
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
