import { useCallback, useEffect, useRef, useState } from "react";
import { API_ENDPOINTS, apiFetch } from "../../config/api.js";
import { sanitizeUserError } from "../../utils/errorMessages.js";

const CAPTURE_STATUS_KEY = "applyflow_capture_status";

function formatSalary(min, max, currency) {
  if (!min && !max) return "";
  const fmt = (val) =>
    Number(val).toLocaleString("en-US", { maximumFractionDigits: 0 });
  const curr = currency ? ` ${currency}` : "";
  if (min && max) return `${fmt(min)} – ${fmt(max)}${curr}`;
  if (min) return `From ${fmt(min)}${curr}`;
  return `Up to ${fmt(max)}${curr}`;
}

function formatEnum(value) {
  if (!value || value === "UNSPECIFIED") return "";
  return value
    .replace(/_/g, " ")
    .toLowerCase()
    .replace(/\b\w/g, (c) => c.toUpperCase());
}

export default function SavedJobsTab({ userId, onViewDetails }) {
  const [jobs, setJobs] = useState([]);
  const [statusFilter, setStatusFilter] = useState("");
  const [workModeFilter, setWorkModeFilter] = useState("");
  const [sortDir, setSortDir] = useState("desc");
  const [isLoading, setIsLoading] = useState(false);
  const [errorMsg, setErrorMsg] = useState("");
  const [captureBanner, setCaptureBanner] = useState(null);
  const autoDeletingIdsRef = useRef(new Set());

  const autoDeleteFailedJobs = useCallback(
    (failedJobs) => {
      if (!userId || !Array.isArray(failedJobs) || failedJobs.length === 0) {
        return;
      }
      failedJobs.forEach((job) => {
        if (!job?.id || autoDeletingIdsRef.current.has(job.id)) return;
        autoDeletingIdsRef.current.add(job.id);
        apiFetch(API_ENDPOINTS.JOBS.DELETE_SAVED(job.id, userId), {
          method: "DELETE",
        }).catch(() => {
          autoDeletingIdsRef.current.delete(job.id);
        });
      });
    },
    [userId]
  );

  const loadSavedJobs = useCallback(async () => {
    if (!userId) return;
    setIsLoading(true);
    setErrorMsg("");

    try {
      const endpoint = API_ENDPOINTS.JOBS.SAVED({
        userId,
        status: statusFilter,
        workMode: workModeFilter,
        page: 0,
        size: 20,
        sortBy: "createdAt",
        sortDir,
      });

      const response = await apiFetch(endpoint, { method: "GET" });
      const body = await response.json().catch(() => null);
      if (!response.ok) {
        setErrorMsg(
          sanitizeUserError(
            body?.error?.message,
            "Unable to load saved jobs."
          )
        );
        return;
      }

      const pageData = body?.data;
      const content = Array.isArray(pageData?.content) ? pageData.content : [];
      const failedJobs = content.filter(
        (job) => job.extractionStatus === "FAILED"
      );
      if (failedJobs.length > 0) {
        autoDeleteFailedJobs(failedJobs);
      }
      setJobs(
        content.filter(
          (job) =>
            job.extractionStatus !== "WAITING_FOR_CREDITS" &&
            job.extractionStatus !== "FAILED"
        )
      );
    } catch {
      setErrorMsg("Unable to connect right now. Please try again.");
    } finally {
      setIsLoading(false);
    }
  }, [userId, statusFilter, workModeFilter, sortDir, autoDeleteFailedJobs]);

  useEffect(() => {
    loadSavedJobs();
  }, [loadSavedJobs]);

  const hasProcessingJobs = jobs.some(
    (job) =>
      job.extractionStatus === "PROCESSING" ||
      job.extractionStatus === "PENDING" ||
      job.extractionStatus === "RECEIVED"
  );

  useEffect(() => {
    if (!hasProcessingJobs) return undefined;
    const timer = window.setInterval(() => {
      loadSavedJobs();
    }, 3000);
    return () => window.clearInterval(timer);
  }, [hasProcessingJobs, loadSavedJobs]);

  useEffect(() => {
    if (typeof chrome === "undefined" || !chrome.storage?.local) return undefined;

    chrome.storage.local.get([CAPTURE_STATUS_KEY], (res) => {
      if (res?.[CAPTURE_STATUS_KEY]) {
        setCaptureBanner(res[CAPTURE_STATUS_KEY]);
      }
    });

    const handleStorageChange = (changes, area) => {
      if (area !== "local" || !changes[CAPTURE_STATUS_KEY]) return;
      const next = changes[CAPTURE_STATUS_KEY].newValue;
      setCaptureBanner(next || null);
      if (
        next?.extractionStatus === "COMPLETED" ||
        next?.extractionStatus === "FAILED"
      ) {
        loadSavedJobs();
      }
    };

    chrome.storage.onChanged.addListener(handleStorageChange);
    return () => chrome.storage.onChanged.removeListener(handleStorageChange);
  }, [loadSavedJobs]);

  const dismissBanner = () => {
    setCaptureBanner(null);
    if (typeof chrome !== "undefined" && chrome.storage?.local) {
      chrome.storage.local.remove([CAPTURE_STATUS_KEY]);
    }
  };

  return (
    <div className="saved-jobs-panel">
      <div className="settings-head">
        <div>
          <h2 className="dash-page-title">Saved Jobs</h2>
        </div>
      </div>

      {captureBanner && (() => {
        const isBannerProcessing =
          !captureBanner.outOfCredits &&
          (captureBanner.extractionStatus === "RECEIVED" ||
            captureBanner.extractionStatus === "PENDING" ||
            captureBanner.extractionStatus === "PROCESSING");

        return (
          <div
            className={`capture-banner ${
              captureBanner.outOfCredits ||
              captureBanner.extractionStatus === "WAITING_FOR_CREDITS"
                ? "capture-banner--warning"
                : captureBanner.extractionStatus === "FAILED"
                ? "capture-banner--error"
                : captureBanner.extractionStatus === "COMPLETED"
                ? "capture-banner--success"
                : "capture-banner--info"
            }`}
            role="status"
          >
            <div className="capture-banner-text capture-banner-text--full">
              {isBannerProcessing ? (
                <div className="processing-strip-wrap">
                  <div className="processing-strip-label">
                    {captureBanner.pageTitle
                      ? `Saving "${captureBanner.pageTitle}"...`
                      : "Saving job..."}
                  </div>
                  <div
                    className="af-color-strip-loader"
                    aria-label="Processing job"
                  />
                </div>
              ) : (
                <>
                  <strong>
                    {captureBanner.outOfCredits ||
                    captureBanner.extractionStatus === "WAITING_FOR_CREDITS"
                      ? "Out of Credits"
                      : captureBanner.extractionStatus}
                  </strong>
                  <span>
                    {captureBanner.message
                      ? sanitizeUserError(
                          captureBanner.message,
                          "Unable to save this job. Please try again.",
                          "job"
                        )
                      : captureBanner.pageTitle
                      ? `Saving "${captureBanner.pageTitle}"`
                      : "Processing job capture..."}
                  </span>
                </>
              )}
            </div>
            <button
              type="button"
              className="capture-banner-close"
              onClick={dismissBanner}
              aria-label="Dismiss status notice"
            >
              ×
            </button>
          </div>
        );
      })()}

      <div className="jobs-filter-bar">
        <select
          className="filter-select"
          aria-label="Filter by status"
          value={statusFilter}
          onChange={(e) => setStatusFilter(e.target.value)}
        >
          <option value="">All Statuses</option>
          <option value="SAVED">Saved</option>
          <option value="APPLIED">Applied</option>
        </select>

        <select
          className="filter-select"
          aria-label="Filter by work mode"
          value={workModeFilter}
          onChange={(e) => setWorkModeFilter(e.target.value)}
        >
          <option value="">All Work Modes</option>
          <option value="REMOTE">Remote</option>
          <option value="HYBRID">Hybrid</option>
          <option value="ONSITE">Onsite</option>
          <option value="UNSPECIFIED">Unspecified</option>
        </select>

        <select
          className="filter-select"
          aria-label="Sort order"
          value={sortDir}
          onChange={(e) => setSortDir(e.target.value)}
        >
          <option value="desc">Newest First</option>
          <option value="asc">Oldest First</option>
        </select>
      </div>

      {errorMsg && (
        <div className="api-error-box" role="alert">
          <p className="api-error-item">{errorMsg}</p>
        </div>
      )}

      {isLoading && jobs.length === 0 ? (
        <div className="dash-empty">
          <div className="status-spinner status-spinner--sm" aria-hidden="true" />
          <p className="dash-empty-sub">Loading saved jobs...</p>
        </div>
      ) : jobs.length === 0 ? (
        <div className="dash-empty">
          <p className="dash-empty-title">No Saved Jobs</p>
          <p className="dash-empty-sub">
            Browse any job portal, right-click, and select Save to ApplyFlow.
          </p>
        </div>
      ) : (
        <div className="jobs-list">
          {jobs.map((job) => {
            const salary = formatSalary(
              job.salaryMin,
              job.salaryMax,
              job.salaryCurrency
            );
            const workMode = formatEnum(job.workMode);
            const empType = formatEnum(job.employmentType);
            const isOutOfCredits =
              job.extractionStatus === "WAITING_FOR_CREDITS";
            const isJobProcessing =
              job.extractionStatus === "PROCESSING" ||
              job.extractionStatus === "PENDING" ||
              job.extractionStatus === "RECEIVED";

            return (
              <article key={job.id} className="job-card">
                <div className="job-card-main">
                  <div className="job-card-top">
                    <h3 className="job-card-title">
                      {job.jobTitle || "Untitled Job"}
                    </h3>
                    <div className="job-card-badges">
                      {job.savedJobStatus && (
                        <span
                          className={`job-pill job-pill--${job.savedJobStatus.toLowerCase()}`}
                        >
                          {job.savedJobStatus}
                        </span>
                      )}
                      {isOutOfCredits && (
                        <span className="job-pill job-pill--credits">
                          Out of credits
                        </span>
                      )}
                    </div>
                  </div>

                  <p className="job-card-company">
                    {job.company?.name || "Unknown Company"}
                    {job.location ? ` • ${job.location}` : ""}
                  </p>

                  <div className="job-card-meta">
                    {workMode && <span className="job-meta-tag">{workMode}</span>}
                    {empType && <span className="job-meta-tag">{empType}</span>}
                    {salary && <span className="job-meta-tag">{salary}</span>}
                    {!isOutOfCredits && isJobProcessing && (
                      <div
                        className="af-color-strip-loader af-color-strip-loader--card"
                        aria-label="Processing job"
                      />
                    )}
                    {!isOutOfCredits &&
                      !isJobProcessing &&
                      job.extractionStatus && (
                        <span className="job-meta-status">
                          {job.extractionStatus}
                        </span>
                      )}
                  </div>
                </div>

                <div className="job-card-actions">
                  <button
                    type="button"
                    className="btn-view-details"
                    disabled={job.extractionStatus !== "COMPLETED"}
                    title={
                      job.extractionStatus !== "COMPLETED"
                        ? "Available once job processing completes"
                        : "View job details"
                    }
                    onClick={() => onViewDetails(job)}
                  >
                    View Details
                  </button>
                </div>
              </article>
            );
          })}
        </div>
      )}
    </div>
  );
}
