import { useEffect, useState } from "react";
import { API_ENDPOINTS, apiFetch } from "../../config/api.js";
import ComparisonSection from "./ComparisonSection.jsx";
import ConfirmDeleteModal from "./ConfirmDeleteModal.jsx";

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
  savedJob,
  userId,
  resumes = [],
  activeResume,
  onBack,
  onDeleted,
  onApplied,
}) {
  const jobPostingId = savedJob?.jobPostingId;
  const [job, setJob] = useState(null);
  const [isLoading, setIsLoading] = useState(true);
  const [errorMsg, setErrorMsg] = useState("");
  const [showDeleteConfirm, setShowDeleteConfirm] = useState(false);
  const [isDeleting, setIsDeleting] = useState(false);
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
          setErrorMsg(body?.error?.message || "Unable to load job details.");
          return;
        }
        setJob(body?.data || null);
      })
      .catch(() => {
        if (!cancelled) {
          setErrorMsg("Could not connect to the server to load job details.");
        }
      })
      .finally(() => {
        if (!cancelled) setIsLoading(false);
      });

    return () => {
      cancelled = true;
    };
  }, [jobPostingId, userId]);

  const handleConfirmDelete = async () => {
    if (!savedJob?.id || !userId || isDeleting) return;
    setApplyError("");
    setIsDeleting(true);

    try {
      const response = await apiFetch(
        API_ENDPOINTS.JOBS.DELETE_SAVED(savedJob.id, userId),
        { method: "DELETE" }
      );
      if (response.status === 204 || response.ok) {
        setShowDeleteConfirm(false);
        setIsCloudBursting(true);
        if (typeof window !== "undefined") {
          window.dispatchEvent(new CustomEvent("applyflow:analytics-updated"));
        }
        window.setTimeout(() => {
          if (onDeleted) onDeleted(savedJob.id);
        }, 460);
        return;
      }
      const body = await response.json().catch(() => null);
      setApplyError(body?.error?.message || "Unable to delete saved job.");
      setShowDeleteConfirm(false);
    } catch {
      setApplyError("Could not connect to the server to delete saved job.");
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
          savedJobId: savedJob?.id ?? null,
          profileId: chosenResume.profileId,
          resumeId: chosenResume.id,
          selectedResumeName: chosenResume.fileName || "",
          jobTitle: job.title || savedJob?.jobTitle || "",
          jobUrl: job.canonicalUrl || savedJob?.canonicalUrl || "",
          companyName: job.company?.name || savedJob?.company?.name || "",
          status: "APPLIED",
        }),
      });

      const body = await response.json().catch(() => null);
      if (!response.ok) {
        setApplyError(
          body?.error?.message || "Unable to submit application."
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
      setApplyError("Could not connect to the server to submit application.");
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
          ← Saved Jobs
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
          <span>Saved Jobs</span>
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
          <button
            type="button"
            className="btn-delete-sm"
            onClick={() => setShowDeleteConfirm(true)}
            disabled={isDeleting}
          >
            Delete
          </button>
          <button
            type="button"
            className={`btn-apply-top ${
              hasApplied ? "btn-apply-top--applied" : ""
            }`}
            onClick={() => {
              if (!hasApplied) {
                setApplyError("");
                setShowResumePicker((prev) => !prev);
              }
            }}
            disabled={isApplying || hasApplied}
          >
            {hasApplied ? "Applied ✓" : "Apply"}
          </button>
        </div>
      </div>

      {showResumePicker && !hasApplied && (
        <div
          className="apply-picker-card"
          role="region"
          aria-label="Choose resume to apply"
        >
          <div className="apply-picker-head">
            <h3 className="apply-picker-title">Choose Resume to Apply</h3>
            <button
              type="button"
              className="capture-banner-close"
              onClick={() => setShowResumePicker(false)}
              aria-label="Close resume picker"
            >
              ×
            </button>
          </div>

          {resumes.length === 0 ? (
            <p className="dash-empty-sub">
              No resumes found. Upload a resume in Settings first.
            </p>
          ) : (
            <>
              <div className="apply-picker-list">
                {resumes.map((r) => (
                  <label
                    key={r.id}
                    className={`apply-picker-option ${
                      selectedResumeId === r.id
                        ? "apply-picker-option--active"
                        : ""
                    }`}
                  >
                    <input
                      type="radio"
                      name="apply-resume"
                      checked={selectedResumeId === r.id}
                      onChange={() => setSelectedResumeId(r.id)}
                    />
                    <span className="apply-picker-name">{r.fileName}</span>
                  </label>
                ))}
              </div>
              <div className="apply-picker-actions">
                <button
                  type="button"
                  className="btn-refresh-sm"
                  onClick={() => setShowResumePicker(false)}
                >
                  Cancel
                </button>
                <button
                  type="button"
                  className="btn-apply-top"
                  onClick={handleConfirmApply}
                  disabled={isApplying || !selectedResumeId}
                >
                  {isApplying ? "Submitting..." : "Confirm & Apply"}
                </button>
              </div>
            </>
          )}
        </div>
      )}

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
            {job.extractionStatus && (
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
                    <span className="skills-group-label">Additional Required</span>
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

      <ComparisonSection
        jobPostingId={job.id}
        savedJobId={savedJob?.id}
        userId={userId}
        activeResume={activeResume}
      />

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
