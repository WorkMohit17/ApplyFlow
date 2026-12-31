import { useEffect, useState } from "react";
import { API_ENDPOINTS, apiFetch } from "../../config/api.js";
import { sanitizeUserError } from "../../utils/errorMessages.js";
import ComparisonSection from "./ComparisonSection.jsx";
import ConfirmDeleteModal from "./ConfirmDeleteModal.jsx";
import { ResumePickerModal } from "./SelectionModals.jsx";

const CAPTURED_JOBS_KEY = "applyflow_captured_jobs";

function formatEnum(value) {
  if (!value || value === "UNSPECIFIED") return "";
  return value
    .replace(/_/g, " ")
    .toLowerCase()
    .replace(/\b\w/g, (c) => c.toUpperCase());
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

export default function JobDetailsTab({
  savedJob = null,
  capturedJob = null,
  userId,
  resumes = [],
  activeResume,
  onBack,
  onDeleted,
  onApplied,
  onSaved,
}) {
  const isCapturedView = Boolean(capturedJob && !savedJob);
  const jobPostingId = savedJob?.jobPostingId ?? capturedJob?.jobPostingId;
  const [savedJobRecord, setSavedJobRecord] = useState(savedJob);
  const currentSavedJobId =
    savedJobRecord?.id ?? capturedJob?.savedJobId ?? null;
  const isSaved = Boolean(currentSavedJobId);

  const [job, setJob] = useState(null);
  const [isLoading, setIsLoading] = useState(true);
  const [errorMsg, setErrorMsg] = useState("");
  const [showDeleteConfirm, setShowDeleteConfirm] = useState(false);
  const [isDeleting, setIsDeleting] = useState(false);
  const [isSavingJob, setIsSavingJob] = useState(false);
  const [isCloudBursting, setIsCloudBursting] = useState(false);
  const [showResumePicker, setShowResumePicker] = useState(false);
  const [selectedResumeId, setSelectedResumeId] = useState(
    activeResume?.id || resumes[0]?.id || null
  );
  const [isApplying, setIsApplying] = useState(false);
  const [applyError, setApplyError] = useState("");
  const [hasApplied, setHasApplied] = useState(
    Boolean(savedJob?.applicationId || savedJob?.savedJobStatus === "APPLIED")
  );

  useEffect(() => {
    setSavedJobRecord(savedJob);
  }, [savedJob]);

  useEffect(() => {
    if (!selectedResumeId && (activeResume?.id || resumes[0]?.id)) {
      setSelectedResumeId(activeResume?.id || resumes[0]?.id);
    }
  }, [activeResume?.id, resumes, selectedResumeId]);

  useEffect(() => {
    if (!jobPostingId || !userId) return undefined;

    let cancelled = false;
    setIsLoading(true);
    setErrorMsg("");

    apiFetch(API_ENDPOINTS.JOBS.DETAIL(jobPostingId, userId), { method: "GET" })
      .then(async (res) => {
        const body = await res.json().catch(() => null);
        if (cancelled) return;
        if (!res.ok) {
          setErrorMsg(
            sanitizeUserError(
              body?.error?.message,
              "Unable to load job details.",
              "job"
            )
          );
          return;
        }
        setJob(body?.data || null);
      })
      .catch(() => {
        if (!cancelled) {
          setErrorMsg("Unable to connect right now. Please try again.");
        }
      })
      .finally(() => {
        if (!cancelled) setIsLoading(false);
      });

    return () => {
      cancelled = true;
    };
  }, [jobPostingId, userId]);

  const handleSaveCapturedJob = async () => {
    if (!job?.id || !userId || isSavingJob || isSaved) return;
    setApplyError("");
    setIsSavingJob(true);
    try {
      const response = await apiFetch(API_ENDPOINTS.JOBS.SAVE(userId), {
        method: "POST",
        body: JSON.stringify({
          jobPostingId: job.id,
          captureId: capturedJob?.captureId ?? null,
        }),
      });
      const body = await response.json().catch(() => null);
      if (!response.ok || !body?.data) {
        setApplyError(
          sanitizeUserError(
            body?.error?.message,
            "Unable to save job right now.",
            "job"
          )
        );
        return;
      }

      const savedSummary = body.data;
      setSavedJobRecord(savedSummary);

      if (
        capturedJob?.captureId &&
        typeof chrome !== "undefined" &&
        chrome.storage?.local
      ) {
        await new Promise((resolve) => {
          chrome.storage.local.get([CAPTURED_JOBS_KEY], (res) => {
            const raw = Array.isArray(res?.[CAPTURED_JOBS_KEY])
              ? res[CAPTURED_JOBS_KEY]
              : [];
            const next = raw.filter(
              (item) => String(item.captureId) !== String(capturedJob.captureId)
            );
            chrome.storage.local.set({ [CAPTURED_JOBS_KEY]: next }, resolve);
          });
        });
      }

      if (typeof window !== "undefined") {
        window.dispatchEvent(new CustomEvent("applyflow:analytics-updated"));
      }
      onSaved?.(savedSummary);
    } catch {
      setApplyError("Unable to connect right now. Please try again.");
    } finally {
      setIsSavingJob(false);
    }
  };

  const handleConfirmDelete = async () => {
    if (!currentSavedJobId || !userId || isDeleting) return;
    setApplyError("");
    setIsDeleting(true);

    try {
      const response = await apiFetch(
        API_ENDPOINTS.JOBS.DELETE_SAVED(currentSavedJobId, userId),
        { method: "DELETE" }
      );
      if (response.status === 204 || response.ok) {
        setShowDeleteConfirm(false);
        setIsCloudBursting(true);
        if (
          capturedJob?.captureId &&
          typeof chrome !== "undefined" &&
          chrome.storage?.local
        ) {
          chrome.storage.local.get([CAPTURED_JOBS_KEY], (res) => {
            const raw = Array.isArray(res?.[CAPTURED_JOBS_KEY])
              ? res[CAPTURED_JOBS_KEY]
              : [];
            const next = raw.map((item) =>
              String(item.captureId) === String(capturedJob.captureId)
                ? { ...item, savedJobId: null, savedJobStatus: null }
                : item
            );
            chrome.storage.local.set({ [CAPTURED_JOBS_KEY]: next });
          });
        }
        if (typeof window !== "undefined") {
          window.dispatchEvent(new CustomEvent("applyflow:analytics-updated"));
        }
        window.setTimeout(() => {
          setSavedJobRecord(null);
          if (onDeleted) onDeleted(currentSavedJobId);
        }, 460);
        return;
      }
      const body = await response.json().catch(() => null);
      setApplyError(
        sanitizeUserError(
          body?.error?.message,
          "Unable to delete saved job.",
          "job"
        )
      );
      setShowDeleteConfirm(false);
    } catch {
      setApplyError("Unable to connect right now. Please try again.");
      setShowDeleteConfirm(false);
    } finally {
      setIsDeleting(false);
    }
  };

  const handleConfirmApply = async () => {
    if (!job || !userId || isApplying || hasApplied) return;
    const chosenResume =
      resumes.find((r) => r.id === selectedResumeId) || activeResume;

    if (!chosenResume?.id || !chosenResume?.profileId) {
      setApplyError(
        "Please select or upload a resume in Settings before applying."
      );
      return;
    }

    setApplyError("");
    setIsApplying(true);
    try {
      const response = await apiFetch(API_ENDPOINTS.APPLICATIONS.CREATE(userId), {
        method: "POST",
        body: JSON.stringify({
          jobPostingId: job.id,
          savedJobId: currentSavedJobId ?? null,
          profileId: chosenResume.profileId,
          resumeId: chosenResume.id,
          selectedResumeName: chosenResume.fileName || "",
          jobTitle: job.title || savedJobRecord?.jobTitle || capturedJob?.jobTitle || "",
          jobUrl: job.canonicalUrl || savedJobRecord?.canonicalUrl || capturedJob?.canonicalUrl || "",
          companyName: job.company?.name || savedJobRecord?.company?.name || capturedJob?.companyName || "",
          status: "READY_TO_APPLY",
        }),
      });

      const body = await response.json().catch(() => null);
      if (!response.ok) {
        setApplyError(
          sanitizeUserError(
            body?.error?.message,
            "Unable to submit application."
          )
        );
        return;
      }

      setHasApplied(true);
      setShowResumePicker(false);
      if (typeof window !== "undefined") {
        window.dispatchEvent(new CustomEvent("applyflow:analytics-updated"));
      }
      if (onApplied) onApplied(body?.data);
    } catch {
      setApplyError("Unable to connect right now. Please try again.");
    } finally {
      setIsApplying(false);
    }
  };

  if (isLoading) {
    return (
      <div className="dash-empty">
        <div className="status-spinner status-spinner--sm" aria-hidden="true" />
        <p className="dash-empty-sub">Loading job details...</p>
      </div>
    );
  }

  if (errorMsg) {
    return (
      <div className="job-details-panel">
        <button type="button" className="back-btn" onClick={onBack}>
          ← {isCapturedView ? "Captured" : "Saved Jobs"}
        </button>
        <div className="api-error-box" role="alert">
          <p className="api-error-item">{errorMsg}</p>
        </div>
      </div>
    );
  }

  if (!job) return null;

  const skills = Array.isArray(job.skills)
    ? job.skills
    : job.extractedJson?.skills || [];
  const highPrioritySkills = skills.filter(
    (s) => s.skillType === "REQUIRED" && s.skillImportance === "HIGH"
  );
  const coreRequiredSkills = skills.filter(
    (s) => s.skillType === "REQUIRED" && s.skillImportance !== "HIGH"
  );
  const preferredSkills = skills.filter((s) => s.skillType !== "REQUIRED");
  const salary = formatSalary(job.salaryMin, job.salaryMax, job.salaryCurrency);
  const workMode = formatEnum(job.workMode);
  const empType = formatEnum(job.employmentType);
  const expText =
    job.experienceMin !== null || job.experienceMax !== null
      ? `${job.experienceMin ?? 0}–${job.experienceMax ?? "+"} yrs`
      : "";
  const paragraphs = (job.description || "")
    .split(/\n{2,}/)
    .map((p) => p.trim())
    .filter(Boolean);

  return (
    <div
      className={`job-details-panel ${
        isCloudBursting ? "cloud-burst-exit" : ""
      }`}
    >
      {isCloudBursting && (
        <div className="cloud-burst-puffs" aria-hidden="true">
          <span className="cloud-puff cloud-puff--1" />
          <span className="cloud-puff cloud-puff--2" />
          <span className="cloud-puff cloud-puff--3" />
          <span className="cloud-puff cloud-puff--4" />
        </div>
      )}

      <div className="job-details-topbar">
        <button type="button" className="back-btn" onClick={onBack}>
          <svg viewBox="0 0 16 16" fill="none" aria-hidden="true">
            <path
              d="M10 3.5L5.5 8L10 12.5"
              stroke="currentColor"
              strokeWidth="1.7"
              strokeLinecap="round"
              strokeLinejoin="round"
            />
          </svg>
          <span>{isCapturedView ? "Captured" : "Saved Jobs"}</span>
        </button>

        <div className="job-details-top-actions">
          {job.canonicalUrl && (
            <a
              href={job.canonicalUrl}
              target="_blank"
              rel="noopener noreferrer"
              className="job-external-link"
            >
              Original Posting ↗
            </a>
          )}
          {isCapturedView ? (
            <button
              type="button"
              className={`btn-save-top ${
                isSaved ? "btn-save-top--saved" : ""
              }`}
              onClick={handleSaveCapturedJob}
              disabled={isSavingJob || isSaved}
            >
              {isSavingJob ? "Saving..." : isSaved ? "Saved ✓" : "Save Job"}
            </button>
          ) : (
            <>
              {currentSavedJobId && (
                <button
                  type="button"
                  className="btn-delete-sm"
                  onClick={() => setShowDeleteConfirm(true)}
                  disabled={isDeleting}
                >
                  Delete
                </button>
              )}
              <button
                type="button"
                className={`btn-apply-top ${
                  hasApplied ? "btn-apply-top--applied" : ""
                }`}
                onClick={() => {
                  if (!hasApplied) {
                    setApplyError("");
                    setShowResumePicker(true);
                  }
                }}
                disabled={isApplying || hasApplied}
              >
                {hasApplied ? "Ready to Apply ✓" : "Ready to Apply"}
              </button>
            </>
          )}
        </div>
      </div>

      <ResumePickerModal
        isOpen={!isCapturedView && showResumePicker && !hasApplied}
        title="Choose Resume"
        subtitle={
          `${job.title || ""}${
            job.company?.name ? ` • ${job.company.name}` : ""
          }`
        }
        resumes={resumes}
        selectedResumeId={selectedResumeId}
        isSaving={isApplying}
        scrollToTopOnOpen={true}
        confirmLabel="Confirm Ready to Apply"
        savingLabel="Saving..."
        errorMsg={applyError}
        onSelectResume={setSelectedResumeId}
        onConfirm={handleConfirmApply}
        onClose={() => setShowResumePicker(false)}
      />

      {applyError && (
        <div className="api-error-box" role="alert">
          <p className="api-error-item">{applyError}</p>
        </div>
      )}

      <article className="job-brief-card">
        <div className="job-brief-accent" />
        <div className="job-brief-body">
          <div className="job-brief-head">
            <div>
              <span className="job-brief-eyebrow">
                {job.company?.name || "Unknown Company"}
                {job.sourceDomain ? ` • ${job.sourceDomain}` : ""}
              </span>
              <h2 className="job-brief-title">{job.title}</h2>
            </div>
            {job.extractionStatus && job.extractionStatus !== "COMPLETED" && (
              <span
                className={`status-state-pill status-state-pill--${job.extractionStatus.toLowerCase()}`}
              >
                {job.extractionStatus}
              </span>
            )}
          </div>

          <div className="job-brief-facts">
            <div className="brief-fact">
              <span className="brief-fact-label">Location</span>
              <span className="brief-fact-value">
                {job.location || "Not specified"}
              </span>
            </div>
            <div className="brief-fact">
              <span className="brief-fact-label">Work Mode</span>
              <span className="brief-fact-value">
                {workMode || "Not specified"}
              </span>
            </div>
            <div className="brief-fact">
              <span className="brief-fact-label">Employment</span>
              <span className="brief-fact-value">
                {empType || "Not specified"}
              </span>
            </div>
            <div className="brief-fact">
              <span className="brief-fact-label">Experience / Pay</span>
              <span className="brief-fact-value">
                {salary || expText || "Not specified"}
              </span>
            </div>
          </div>
        </div>
      </article>

      {!isCapturedView && (
        <ComparisonSection
          jobPostingId={job.id}
          savedJobId={currentSavedJobId || capturedJob?.captureId}
          userId={userId}
          activeResume={activeResume}
        />
      )}

      {(skills.length > 0 || paragraphs.length > 0) && (
        <article className="job-brief-card">
          <div className="job-brief-body">
            {skills.length > 0 && (
              <section className="job-brief-section">
                <h3 className="resume-section-title">Skills Matrix</h3>
                <div className="skills-matrix">
                  {highPrioritySkills.length > 0 && (
                    <div className="skills-matrix-group">
                      <span className="skills-group-label">Core Required</span>
                      <div className="job-skills-wrap">
                        {highPrioritySkills.map((skill, idx) => (
                          <span
                            key={skill.id || skill.slug || idx}
                            className="job-skill-pill job-skill-pill--high"
                          >
                            {skill.name}
                          </span>
                        ))}
                      </div>
                    </div>
                  )}

                  {coreRequiredSkills.length > 0 && (
                    <div className="skills-matrix-group">
                      <span className="skills-group-label">
                        Additional Required
                      </span>
                      <div className="job-skills-wrap">
                        {coreRequiredSkills.map((skill, idx) => (
                          <span
                            key={skill.id || skill.slug || idx}
                            className="job-skill-pill job-skill-pill--req"
                          >
                            {skill.name}
                          </span>
                        ))}
                      </div>
                    </div>
                  )}

                  {preferredSkills.length > 0 && (
                    <div className="skills-matrix-group">
                      <span className="skills-group-label">Nice to Have</span>
                      <div className="job-skills-wrap">
                        {preferredSkills.map((skill, idx) => (
                          <span
                            key={skill.id || skill.slug || idx}
                            className="job-skill-pill job-skill-pill--pref"
                          >
                            {skill.name}
                          </span>
                        ))}
                      </div>
                    </div>
                  )}
                </div>
              </section>
            )}

            {paragraphs.length > 0 && (
              <section className="job-brief-section">
                <h3 className="resume-section-title">Role Overview</h3>
                <div className="job-description-body">
                  {paragraphs.map((para, idx) => (
                    <p key={idx}>{para}</p>
                  ))}
                </div>
              </section>
            )}
          </div>
        </article>
      )}

      <ConfirmDeleteModal
        isOpen={showDeleteConfirm}
        title="Delete Saved Job?"
        message="Are you sure you want to remove this saved job? This action cannot be undone."
        isDeleting={isDeleting}
        onCancel={() => setShowDeleteConfirm(false)}
        onConfirm={handleConfirmDelete}
      />
    </div>
  );
}
