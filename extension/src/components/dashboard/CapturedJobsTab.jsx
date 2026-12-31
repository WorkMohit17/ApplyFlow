import { useCallback, useEffect, useRef, useState } from "react";
import { API_ENDPOINTS, apiFetch } from "../../config/api.js";
import { sanitizeUserError } from "../../utils/errorMessages.js";

const CAPTURED_JOBS_KEY = "applyflow_captured_jobs";
const CAPTURE_STATUS_KEY = "applyflow_capture_status";
const MANUAL_DRAFT_KEY = "applyflow_manual_capture_draft";

function readManualDraft() {
  if (typeof chrome !== "undefined" && chrome.storage?.local) {
    return new Promise((resolve) => {
      chrome.storage.local.get([MANUAL_DRAFT_KEY], (res) => {
        resolve(res?.[MANUAL_DRAFT_KEY] || null);
      });
    });
  }
  try {
    const raw = window.localStorage.getItem(MANUAL_DRAFT_KEY);
    return Promise.resolve(raw ? JSON.parse(raw) : null);
  } catch {
    return Promise.resolve(null);
  }
}

function writeManualDraft(draft) {
  if (typeof chrome !== "undefined" && chrome.storage?.local) {
    if (draft?.isOpen) {
      chrome.storage.local.set({ [MANUAL_DRAFT_KEY]: draft });
    } else {
      chrome.storage.local.remove([MANUAL_DRAFT_KEY]);
    }
    return;
  }
  try {
    if (draft?.isOpen) {
      window.localStorage.setItem(MANUAL_DRAFT_KEY, JSON.stringify(draft));
    } else {
      window.localStorage.removeItem(MANUAL_DRAFT_KEY);
    }
  } catch {
    // Ignore storage errors.
  }
}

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
  manualTrigger = null,
}) {
  const [captures, setCaptures] = useState([]);
  const [captureBanner, setCaptureBanner] = useState(null);
  const [savingCaptureId, setSavingCaptureId] = useState(null);
  const [savedNotice, setSavedNotice] = useState("");
  const [saveError, setSaveError] = useState("");
  const [showManualForm, setShowManualForm] = useState(false);
  const [manualUrl, setManualUrl] = useState("");
  const [manualTitle, setManualTitle] = useState("");
  const [manualRawText, setManualRawText] = useState("");
  const [manualError, setManualError] = useState("");
  const [isSubmittingManual, setIsSubmittingManual] = useState(false);
  const [isDraftHydrated, setIsDraftHydrated] = useState(false);
  const enrichedIdsRef = useRef(new Set());
  const handledTriggerTokenRef = useRef(null);

  useEffect(() => {
    let active = true;
    readManualDraft().then((draft) => {
      if (!active) return;
      if (draft?.isOpen && !handledTriggerTokenRef.current) {
        setManualUrl(draft.pageUrl || "");
        setManualTitle(draft.pageTitle || "");
        setManualRawText(draft.rawText || "");
        setManualError("");
        setShowManualForm(true);
      }
      setIsDraftHydrated(true);
    });
    return () => {
      active = false;
    };
  }, []);

  useEffect(() => {
    if (!manualTrigger?.token) return;
    if (handledTriggerTokenRef.current === manualTrigger.token) return;
    handledTriggerTokenRef.current = manualTrigger.token;
    const nextUrl = manualTrigger.pageUrl || "";
    const nextTitle = manualTrigger.pageTitle || "";
    setManualUrl(nextUrl);
    setManualTitle(nextTitle);
    setManualRawText("");
    setManualError("");
    setShowManualForm(true);
    writeManualDraft({
      isOpen: true,
      pageUrl: nextUrl,
      pageTitle: nextTitle,
      rawText: "",
    });
  }, [manualTrigger]);

  useEffect(() => {
    if (!isDraftHydrated) return;
    if (showManualForm) {
      writeManualDraft({
        isOpen: true,
        pageUrl: manualUrl,
        pageTitle: manualTitle,
        rawText: manualRawText,
      });
    } else {
      writeManualDraft(null);
    }
  }, [isDraftHydrated, showManualForm, manualUrl, manualTitle, manualRawText]);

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

            if (status === "FAILED" || status === "WAITING_FOR_CREDITS") {
              const nextBanner = {
                captureId: item.captureId,
                pageTitle: item.pageTitle,
                pageUrl: item.pageUrl,
                extractionStatus: status,
                outOfCredits: status === "WAITING_FOR_CREDITS",
                message:
                  status === "WAITING_FOR_CREDITS"
                    ? "You are out of credits to capture this job."
                    : sanitizeUserError(
                        body.data.extractionErrorMessage,
                        "Not a Job Description",
                        "job"
                      ),
                updatedAt: body.data.updatedAt || new Date().toISOString(),
              };
              if (typeof chrome !== "undefined" && chrome.storage?.local) {
                chrome.storage.local.set({ [CAPTURE_STATUS_KEY]: nextBanner });
              }
            }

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

  const openManualForm = (prefill = null) => {
    setManualUrl(prefill?.pageUrl || "");
    setManualTitle(prefill?.pageTitle || "");
    setManualRawText("");
    setManualError("");
    setShowManualForm(true);
  };

  const handleSubmitManualCapture = async (event) => {
    event.preventDefault();
    if (!userId || isSubmittingManual) return;

    const trimmedUrl = manualUrl.trim();
    const trimmedTitle = manualTitle.trim();
    const trimmedText = manualRawText.trim();

    if (!/^https?:\/\/\S+/i.test(trimmedUrl)) {
      setManualError("Please enter a valid job posting URL (starting with http:// or https://).");
      return;
    }
    if (!trimmedTitle) {
      setManualError("Please enter the job title.");
      return;
    }
    if (trimmedText.length < 20) {
      setManualError("Please paste the job description text from the webpage.");
      return;
    }

    setManualError("");
    setIsSubmittingManual(true);
    try {
      const idempotencyKey = crypto.randomUUID();
      const response = await apiFetch(API_ENDPOINTS.CAPTURES.CREATE(userId), {
        method: "POST",
        body: JSON.stringify({
          pageUrl: trimmedUrl,
          pageTitle: trimmedTitle,
          rawText: trimmedText,
          idempotencyKey,
          saveJob: false,
        }),
      });
      const body = await response.json().catch(() => null);
      if (!response.ok || !body?.data) {
        setManualError(
          sanitizeUserError(
            body?.error?.message,
            "Unable to capture this job. Please try again.",
            "job"
          )
        );
        return;
      }

      const captureId =
        body.data.id ?? body.data.captureId ?? body.data.jobPostingId;
      const extractionStatus = body.data.extractionStatus || "RECEIVED";
      const entry = {
        captureId: captureId || idempotencyKey,
        userId,
        jobPostingId: body.data.jobPostingId ?? null,
        pageTitle: trimmedTitle,
        pageUrl: trimmedUrl,
        extractionStatus,
        createdAt: new Date().toISOString(),
        updatedAt: new Date().toISOString(),
      };

      writeCapturedListToStorage((raw) => {
        const filtered = raw.filter(
          (r) => String(r.captureId) !== String(entry.captureId)
        );
        return [entry, ...filtered].slice(0, 50);
      });
      setCaptures((prev) => {
        const filtered = prev.filter(
          (r) => String(r.captureId) !== String(entry.captureId)
        );
        return [entry, ...filtered];
      });
      dismissBanner();
      setSaveError("");
      setSavedNotice("");
      setManualUrl("");
      setManualTitle("");
      setManualRawText("");
      writeManualDraft(null);
      setShowManualForm(false);
    } catch {
      setManualError("Unable to connect right now. Please try again.");
    } finally {
      setIsSubmittingManual(false);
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

  const closeManualForm = () => {
    if (isSubmittingManual) return;
    setManualError("");
    writeManualDraft(null);
    setShowManualForm(false);
  };

  if (showManualForm) {
    return (
      <div className="saved-jobs-panel">
        <div className="job-details-topbar">
          <button
            type="button"
            className="back-btn"
            onClick={closeManualForm}
          >
            <svg viewBox="0 0 16 16" fill="none" aria-hidden="true">
              <path
                d="M10 3.5L5.5 8L10 12.5"
                stroke="currentColor"
                strokeWidth="1.7"
                strokeLinecap="round"
                strokeLinejoin="round"
              />
            </svg>
            <span>Captured</span>
          </button>
        </div>

        <section className="manual-capture-card">
          <div className="manual-capture-head">
            <h2 className="dash-page-title">Add Job</h2>
            <p className="dash-page-sub">
              Paste the job posting link, title, and job description text from the webpage. Your draft stays saved if you close the extension to copy more details.
            </p>
          </div>

          {manualError && (
            <div className="api-error-box" role="alert">
              <p className="api-error-item">{manualError}</p>
            </div>
          )}

          <form
            className="manual-capture-form"
            onSubmit={handleSubmitManualCapture}
            noValidate
          >
            <div className="manual-field-group">
              <label className="manual-field-label" htmlFor="manual-job-url">
                Job Posting URL
              </label>
              <input
                id="manual-job-url"
                type="url"
                className="manual-input"
                placeholder="https://example.com/jobs/software-engineer"
                value={manualUrl}
                onChange={(e) => setManualUrl(e.target.value)}
                disabled={isSubmittingManual}
                required
              />
            </div>

            <div className="manual-field-group">
              <label className="manual-field-label" htmlFor="manual-job-title">
                Job Title
              </label>
              <input
                id="manual-job-title"
                type="text"
                className="manual-input"
                placeholder="e.g. Senior Backend Engineer"
                value={manualTitle}
                onChange={(e) => setManualTitle(e.target.value)}
                disabled={isSubmittingManual}
                required
              />
            </div>

            <div className="manual-field-group">
              <label className="manual-field-label" htmlFor="manual-job-raw">
                Job Description / Raw Text
              </label>
              <textarea
                id="manual-job-raw"
                className="manual-input manual-textarea"
                rows={7}
                placeholder="Copy and paste the full job description from the webpage..."
                value={manualRawText}
                onChange={(e) => setManualRawText(e.target.value)}
                disabled={isSubmittingManual}
                required
              />
            </div>

            <div className="manual-capture-actions">
              <button
                type="button"
                className="btn-mini-dismiss"
                onClick={closeManualForm}
                disabled={isSubmittingManual}
              >
                Cancel
              </button>
              <button
                type="submit"
                className="btn-mini-view-status"
                disabled={isSubmittingManual}
              >
                {isSubmittingManual ? "Saving..." : "Save Job"}
              </button>
            </div>
          </form>
        </section>
      </div>
    );
  }

  return (
    <div className="saved-jobs-panel">
      <div className="settings-head">
        <div className="settings-head-copy">
          <h2 className="dash-page-title">Captured</h2>
          <p className="dash-page-sub">
            Jobs you right-click &amp; capture appear here. Save the ones you want to track.
          </p>
        </div>

        <button
          type="button"
          className="btn-add-job-plain"
          onClick={() => openManualForm(null)}
        >
          Add Job
        </button>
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
                  : "Capture Notice"}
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
            {!(
              captureBanner.outOfCredits ||
              captureBanner.extractionStatus === "WAITING_FOR_CREDITS"
            ) && (
              <button
                type="button"
                className="btn-manual-add"
                onClick={() =>
                  openManualForm({
                    pageUrl: captureBanner.pageUrl || "",
                    pageTitle: captureBanner.pageTitle || "",
                  })
                }
              >
                Add Job
              </button>
            )}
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
