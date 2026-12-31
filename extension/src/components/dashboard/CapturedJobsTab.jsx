import { useCallback, useEffect, useRef, useState } from "react";
import { API_ENDPOINTS, apiFetch } from "../../config/api.js";
import { sanitizeUserError } from "../../utils/errorMessages.js";

const CAPTURED_JOBS_KEY = "applyflow_captured_jobs";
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

function readCapturedListFromStorage(userId) {
  if (typeof chrome !== "undefined" && chrome.storage?.local) {
    return new Promise((resolve) => {
      chrome.storage.local.get([CAPTURED_JOBS_KEY], (res) => {
        const raw = Array.isArray(res?.[CAPTURED_JOBS_KEY])
          ? res[CAPTURED_JOBS_KEY]
          : [];
        resolve(
          raw.filter(
            (item) =>
              (!userId || String(item.userId) === String(userId)) &&
              !item.savedJobId &&
              item.extractionStatus !== "FAILED" &&
              item.extractionStatus !== "WAITING_FOR_CREDITS"
          )
        );
      });
    });
  }
  return Promise.resolve([]);
}

function writeCapturedListToStorage(updater) {
  if (typeof chrome === "undefined" || !chrome.storage?.local) return;
  chrome.storage.local.get([CAPTURED_JOBS_KEY], (res) => {
    const raw = Array.isArray(res?.[CAPTURED_JOBS_KEY])
      ? res[CAPTURED_JOBS_KEY]
      : [];
    const next = updater(raw);
    chrome.storage.local.set({ [CAPTURED_JOBS_KEY]: next });
  });
}

export default function CapturedJobsTab({
  userId,
  onViewDetails,
  onOpenSavedJobs,
}) {
  const [captures, setCaptures] = useState([]);
  const [captureBanner, setCaptureBanner] = useState(null);
  const [savingCaptureId, setSavingCaptureId] = useState(null);
  const [savedNotice, setSavedNotice] = useState("");
  const [saveError, setSaveError] = useState("");
  const enrichedIdsRef = useRef(new Set());

  const loadCaptures = useCallback(async () => {
    if (!userId) return;
    const list = await readCapturedListFromStorage(userId);
    setCaptures(list);
  }, [userId]);

  useEffect(() => {
    loadCaptures();
  }, [loadCaptures]);

  useEffect(() => {
    if (typeof chrome === "undefined" || !chrome.storage?.local) return undefined;

    chrome.storage.local.get([CAPTURE_STATUS_KEY], (res) => {
      const next = res?.[CAPTURE_STATUS_KEY];
      if (
        next &&
        (next.outOfCredits ||
          next.extractionStatus === "WAITING_FOR_CREDITS" ||
          next.extractionStatus === "FAILED")
      ) {
        setCaptureBanner(next);
      }
    });

    const handleStorageChange = (changes, area) => {
      if (area !== "local") return;
      if (changes[CAPTURED_JOBS_KEY]) {
        loadCaptures();
      }
      if (changes[CAPTURE_STATUS_KEY]) {
        const next = changes[CAPTURE_STATUS_KEY].newValue;
        if (
          next &&
          (next.outOfCredits ||
            next.extractionStatus === "WAITING_FOR_CREDITS" ||
            next.extractionStatus === "FAILED")
        ) {
          setCaptureBanner(next);
        } else {
          setCaptureBanner(null);
        }
      }
    };

    chrome.storage.onChanged.addListener(handleStorageChange);
    return () => chrome.storage.onChanged.removeListener(handleStorageChange);
  }, [loadCaptures]);

  // Poll any processing captured jobs
  const processingCaptures = captures.filter(
    (c) =>
      c.captureId &&
      (c.extractionStatus === "RECEIVED" ||
        c.extractionStatus === "PENDING" ||
        c.extractionStatus === "PROCESSING")
  );

  useEffect(() => {
    if (processingCaptures.length === 0) return undefined;

    const timer = window.setInterval(async () => {
      await Promise.all(
        processingCaptures.map(async (item) => {
          try {
            const res = await apiFetch(
              API_ENDPOINTS.CAPTURES.STATUS(item.captureId),
              { method: "GET" }
            );
            const body = await res.json().catch(() => null);
            if (!res.ok || !body?.data) return;

            const status = body.data.extractionStatus || item.extractionStatus;
            const jobPostingId =
              body.data.jobPostingId ?? item.jobPostingId ?? null;

            writeCapturedListToStorage((raw) => {
              if (status === "FAILED" || status === "WAITING_FOR_CREDITS") {
                return raw.filter(
                  (r) => String(r.captureId) !== String(item.captureId)
                );
              }
              return raw.map((r) =>
                String(r.captureId) === String(item.captureId)
                  ? {
                      ...r,
                      extractionStatus: status,
                      jobPostingId,
                      updatedAt: body.data.updatedAt || new Date().toISOString(),
                    }
                  : r
              );
            });
          } catch {
            // Keep existing status on transient error.
          }
        })
      );
    }, 3000);

    return () => window.clearInterval(timer);
  }, [processingCaptures]);

  // Enrich completed captured jobs with extracted title/company/salary metadata
  useEffect(() => {
    if (!userId) return;
    captures.forEach((item) => {
      if (
        item.extractionStatus !== "COMPLETED" ||
        !item.jobPostingId ||
        item.jobTitle ||
        enrichedIdsRef.current.has(item.captureId)
      ) {
        return;
      }
      enrichedIdsRef.current.add(item.captureId);
      apiFetch(API_ENDPOINTS.JOBS.DETAIL(item.jobPostingId, userId), {
        method: "GET",
      })
        .then(async (res) => {
          const body = await res.json().catch(() => null);
          if (!res.ok || !body?.data) return;
          const job = body.data;
          writeCapturedListToStorage((raw) =>
            raw.map((r) =>
              String(r.captureId) === String(item.captureId)
                ? {
                    ...r,
                    jobTitle: job.title || r.pageTitle,
                    companyName: job.company?.name || "",
                    location: job.location || "",
                    workMode: job.workMode || "",
                    employmentType: job.employmentType || "",
                    salaryMin: job.salaryMin ?? null,
                    salaryMax: job.salaryMax ?? null,
                    salaryCurrency: job.salaryCurrency || "",
                    canonicalUrl: job.canonicalUrl || r.pageUrl || "",
                  }
                : r
            )
          );
        })
        .catch(() => {
          enrichedIdsRef.current.delete(item.captureId);
        });
    });
  }, [captures, userId]);

  const dismissBanner = () => {
    setCaptureBanner(null);
    if (typeof chrome !== "undefined" && chrome.storage?.local) {
      chrome.storage.local.remove([CAPTURE_STATUS_KEY]);
    }
  };

  const handleQuickSave = async (item) => {
    if (!item?.jobPostingId || !userId || savingCaptureId) return;
    setSaveError("");
    setSavedNotice("");
    setSavingCaptureId(item.captureId);
    try {
      const response = await apiFetch(API_ENDPOINTS.JOBS.SAVE(userId), {
        method: "POST",
        body: JSON.stringify({
          jobPostingId: item.jobPostingId,
          captureId: item.captureId,
        }),
      });
      const body = await response.json().catch(() => null);
      if (!response.ok || !body?.data) {
        setSaveError(
          sanitizeUserError(
            body?.error?.message,
            "Unable to save job right now.",
            "job"
          )
        );
        return;
      }

      writeCapturedListToStorage((raw) =>
        raw.filter((r) => String(r.captureId) !== String(item.captureId))
      );
      setCaptures((prev) =>
        prev.filter((r) => String(r.captureId) !== String(item.captureId))
      );
      setSavedNotice(
        `Saved "${item.jobTitle || item.pageTitle || "Job"}" to Saved Jobs.`
      );
      if (typeof window !== "undefined") {
        window.dispatchEvent(new CustomEvent("applyflow:analytics-updated"));
      }
    } catch {
      setSaveError("Unable to connect right now. Please try again.");
    } finally {
      setSavingCaptureId(null);
    }
  };

  return (
    <div className="saved-jobs-panel">
      <div className="settings-head">
        <div>
          <h2 className="dash-page-title">Captured</h2>
          <p className="dash-page-sub">
            Jobs you right-click &amp; capture appear here. Save the ones you want to track.
          </p>
        </div>
      </div>

      {savedNotice && (
        <div className="capture-banner capture-banner--success" role="status">
          <div className="capture-banner-text">
            <strong>Saved to Saved Jobs</strong>
            <span>{savedNotice}</span>
          </div>
          {onOpenSavedJobs && (
            <button
              type="button"
              className="btn-mini-view-status"
              onClick={onOpenSavedJobs}
            >
              Open Saved Jobs
            </button>
          )}
          <button
            type="button"
            className="capture-banner-close"
            onClick={() => setSavedNotice("")}
            aria-label="Dismiss saved notice"
          >
            ×
          </button>
        </div>
      )}

      {saveError && (
        <div className="api-error-box" role="alert">
          <p className="api-error-item">{saveError}</p>
        </div>
      )}

      {captureBanner &&
        (captureBanner.outOfCredits ||
          captureBanner.extractionStatus === "WAITING_FOR_CREDITS" ||
          captureBanner.extractionStatus === "FAILED") && (
          <div
            className={`capture-banner ${
              captureBanner.outOfCredits ||
              captureBanner.extractionStatus === "WAITING_FOR_CREDITS"
                ? "capture-banner--warning"
                : "capture-banner--error"
            }`}
            role="status"
          >
            <div className="capture-banner-text">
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
                      "Unable to capture this job. Please try again.",
                      "job"
                    )
                  : "Unable to capture this job. Please try again."}
              </span>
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
        )}

      {captures.length === 0 ? (
        <div className="dash-empty">
          <p className="dash-empty-title">No Captured Jobs</p>
          <p className="dash-empty-sub">
            Right-click any job listing on the web and choose Save to ApplyJobs.
          </p>
        </div>
      ) : (
        <div className="jobs-list">
          {captures.map((item) => {
            const salary = formatSalary(
              item.salaryMin,
              item.salaryMax,
              item.salaryCurrency
            );
            const workMode = formatEnum(item.workMode);
            const empType = formatEnum(item.employmentType);
            const isProcessing =
              item.extractionStatus === "PROCESSING" ||
              item.extractionStatus === "PENDING" ||
              item.extractionStatus === "RECEIVED";
            const isReady =
              item.extractionStatus === "COMPLETED" &&
              Boolean(item.jobPostingId);
            const isSavingThis = savingCaptureId === item.captureId;

            return (
              <article key={item.captureId} className="job-card">
                <div className="job-card-main">
                  <div className="job-card-top">
                    <h3 className="job-card-title">
                      {item.jobTitle || item.pageTitle || "Captured Job"}
                    </h3>
                    {isReady && (
                      <span className="job-pill job-pill--saved">Ready</span>
                    )}
                  </div>

                  <p className="job-card-company">
                    {item.companyName || "Extracting company details..."}
                    {item.location ? ` • ${item.location}` : ""}
                  </p>

                  <div className="job-card-meta">
                    {workMode && <span className="job-meta-tag">{workMode}</span>}
                    {empType && <span className="job-meta-tag">{empType}</span>}
                    {salary && <span className="job-meta-tag">{salary}</span>}
                    {isProcessing && (
                      <div
                        className="af-color-strip-loader af-color-strip-loader--card"
                        aria-label="Processing job"
                      />
                    )}
                  </div>
                </div>

                <div className="job-card-actions">
                  <button
                    type="button"
                    className="btn-save-card"
                    disabled={!isReady || Boolean(savingCaptureId)}
                    title={
                      !isReady
                        ? "Available once job processing completes"
                        : "Save to Saved Jobs"
                    }
                    onClick={() => handleQuickSave(item)}
                  >
                    {isSavingThis ? "Saving..." : "Save"}
                  </button>
                  <button
                    type="button"
                    className="btn-view-details"
                    disabled={!isReady || isSavingThis}
                    title={
                      !isReady
                        ? "Available once job processing completes"
                        : "View job details"
                    }
                    onClick={() => onViewDetails(item)}
                  >
                    Details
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
