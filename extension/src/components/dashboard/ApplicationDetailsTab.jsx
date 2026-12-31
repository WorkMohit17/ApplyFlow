import { useEffect, useState } from "react";
import { API_ENDPOINTS, apiFetch } from "../../config/api.js";
import { sanitizeUserError } from "../../utils/errorMessages.js";
import ConfirmDeleteModal from "./ConfirmDeleteModal.jsx";
import {
  ApplicationStatusModal,
  ResumePickerModal,
  getStatusOption,
} from "./SelectionModals.jsx";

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

function formatDate(dateStr) {
  if (!dateStr) return "";
  const date = new Date(dateStr);
  if (Number.isNaN(date.getTime())) return "";
  return date.toLocaleDateString("en-US", {
    month: "short",
    day: "numeric",
    year: "numeric",
  });
}

export default function ApplicationDetailsTab({
  applicationId,
  userId,
  resumes = [],
  onBack,
  onDeleted,
}) {
  const [app, setApp] = useState(null);
  const [isLoading, setIsLoading] = useState(true);
  const [showDeleteConfirm, setShowDeleteConfirm] = useState(false);
  const [isDeleting, setIsDeleting] = useState(false);
  const [isUpdatingStatus, setIsUpdatingStatus] = useState(false);
  const [showStatusModal, setShowStatusModal] = useState(false);
  const [showResumeEditor, setShowResumeEditor] = useState(false);
  const [selectedNewResumeId, setSelectedNewResumeId] = useState(null);
  const [isSavingResume, setIsSavingResume] = useState(false);
  const [modalError, setModalError] = useState("");
  const [isCloudBursting, setIsCloudBursting] = useState(false);
  const [activeSubTab, setActiveSubTab] = useState("overview");
  const [errorMsg, setErrorMsg] = useState("");

  useEffect(() => {
    if (!applicationId || !userId) return undefined;

    let cancelled = false;
    setIsLoading(true);
    setErrorMsg("");

    apiFetch(API_ENDPOINTS.APPLICATIONS.DETAIL(applicationId, userId), {
      method: "GET",
    })
      .then(async (res) => {
        const body = await res.json().catch(() => null);
        if (cancelled) return;
        if (!res.ok) {
          setErrorMsg(
            sanitizeUserError(
              body?.error?.message,
              "Unable to load application details."
            )
          );
          return;
        }
        setApp(body?.data || null);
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
  }, [applicationId, userId]);

  const handleConfirmDelete = async () => {
    if (!applicationId || !userId || isDeleting) return;
    setErrorMsg("");
    setIsDeleting(true);

    try {
      const response = await apiFetch(
        API_ENDPOINTS.APPLICATIONS.DELETE(applicationId, userId),
        { method: "DELETE" }
      );
      if (response.status === 204 || response.ok) {
        setShowDeleteConfirm(false);
        setIsCloudBursting(true);
        window.setTimeout(() => {
          onDeleted(applicationId);
        }, 460);
        return;
      }

      const body = await response.json().catch(() => null);
      setErrorMsg(
        sanitizeUserError(
          body?.error?.message,
          "Unable to delete application."
        )
      );
      setShowDeleteConfirm(false);
    } catch {
      setErrorMsg("Unable to connect right now. Please try again.");
      setShowDeleteConfirm(false);
    } finally {
      setIsDeleting(false);
    }
  };

  const handleStatusChange = async (nextStatus) => {
    if (!applicationId || !userId || !nextStatus || isUpdatingStatus) return;
    setErrorMsg("");
    setModalError("");
    setIsUpdatingStatus(true);
    try {
      const response = await apiFetch(
        API_ENDPOINTS.APPLICATIONS.UPDATE_STATUS(applicationId, userId),
        {
          method: "PATCH",
          body: JSON.stringify({ status: nextStatus }),
        }
      );
      const body = await response.json().catch(() => null);
      if (!response.ok) {
        setModalError(
          sanitizeUserError(
            body?.error?.message,
            "Unable to update application status."
          )
        );
        return;
      }
      setApp((prev) =>
        body?.data
          ? { ...prev, ...body.data }
          : { ...prev, status: nextStatus }
      );
      setShowStatusModal(false);
      if (typeof window !== "undefined") {
        window.dispatchEvent(new CustomEvent("applyflow:analytics-updated"));
      }
    } catch {
      setModalError("Unable to connect right now. Please try again.");
    } finally {
      setIsUpdatingStatus(false);
    }
  };

  const handleUpdateResume = async () => {
    if (!applicationId || !userId || isSavingResume) return;
    const chosen = resumes.find(
      (r) => Number(r.id) === Number(selectedNewResumeId)
    );
    if (!chosen?.id || !chosen?.profileId) {
      setModalError("Please select a valid resume profile.");
      return;
    }

    setErrorMsg("");
    setModalError("");
    setIsSavingResume(true);
    try {
      const response = await apiFetch(
        API_ENDPOINTS.APPLICATIONS.UPDATE_RESUME(applicationId, userId),
        {
          method: "PATCH",
          body: JSON.stringify({
            profileId: chosen.profileId,
            resumeId: chosen.id,
            selectedResumeName: (chosen.fileName || "").slice(0, 255),
          }),
        }
      );
      const body = await response.json().catch(() => null);
      if (!response.ok) {
        setModalError(
          sanitizeUserError(
            body?.error?.message,
            "Unable to update application resume."
          )
        );
        return;
      }
      setApp((prev) => (body?.data ? { ...prev, ...body.data } : prev));
      setShowResumeEditor(false);
    } catch {
      setModalError("Unable to connect right now. Please try again.");
    } finally {
      setIsSavingResume(false);
    }
  };

  if (isLoading) {
    return (
      <div className="dash-empty">
        <div className="status-spinner status-spinner--sm" aria-hidden="true" />
        <p className="dash-empty-sub">Loading application details...</p>
      </div>
    );
  }

  if (errorMsg && !app) {
    return (
      <div className="job-details-panel">
        <button type="button" className="back-btn" onClick={onBack}>
          ← Applications
        </button>
        <div className="api-error-box" role="alert">
          <p className="api-error-item">{errorMsg}</p>
        </div>
      </div>
    );
  }

  if (!app) return null;

  const posting = app.jobPosting || {};
  const skills = Array.isArray(posting.skills)
    ? posting.skills
    : posting.extractedJson?.skills || [];
  const requiredSkills = skills.filter((s) => s.skillType === "REQUIRED");
  const preferredSkills = skills.filter((s) => s.skillType !== "REQUIRED");
  const salary = formatSalary(
    posting.salaryMin,
    posting.salaryMax,
    posting.salaryCurrency
  );
  const workMode = formatEnum(posting.workMode);
  const empType = formatEnum(posting.employmentType);
  const expText =
    posting.experienceMin !== null || posting.experienceMax !== null
      ? `${posting.experienceMin ?? 0}–${posting.experienceMax ?? "+"} yrs`
      : "";
  const paragraphs = (posting.description || "")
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
          <span>Applications</span>
        </button>

        <div className="job-details-top-actions">
          {(app.jobUrl || posting.canonicalUrl) && (
            <a
              href={app.jobUrl || posting.canonicalUrl}
              target="_blank"
              rel="noopener noreferrer"
              className="job-external-link"
            >
              Job URL ↗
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
        </div>
      </div>

      {errorMsg && (
        <div className="api-error-box" role="alert">
          <p className="api-error-item">{errorMsg}</p>
        </div>
      )}

      <div className="app-tracker-hero">
        <div className="app-tracker-hero-top">
          <div>
            <span className="app-tracker-company">
              {app.companyName || posting.company?.name || "Unknown Company"}
              {posting.sourceDomain ? ` • ${posting.sourceDomain}` : ""}
            </span>
            <h2 className="app-tracker-title">
              {app.jobTitle || posting.title}
            </h2>
          </div>
          <div className="app-hero-status-wrap">
            {(() => {
              const statusOpt = getStatusOption(app.status);
              return (
                <button
                  type="button"
                  className={`app-status-trigger app-status-trigger--${statusOpt.slug}`}
                  aria-label="Update application status"
                  onClick={() => {
                    setModalError("");
                    setShowStatusModal(true);
                  }}
                >
                  <span className="app-status-dot" aria-hidden="true" />
                  <span>{statusOpt.label}</span>
                  <span className="app-status-caret" aria-hidden="true">▾</span>
                </button>
              );
            })()}
          </div>
        </div>

        <div className="app-tracker-grid">
          <div className="app-tracker-stat">
            <div className="app-stat-head">
              <span className="app-tracker-stat-label">Resume Used</span>
              {resumes.length > 0 && (
                <button
                  type="button"
                  className="btn-link-inline"
                  onClick={() => {
                    setModalError("");
                    setSelectedNewResumeId(app.resumeId || resumes[0]?.id || null);
                    setShowResumeEditor(true);
                  }}
                >
                  Update Resume
                </button>
              )}
            </div>
            <span className="app-tracker-stat-value">
              {app.selectedResumeName || "—"}
            </span>
          </div>
          <div className="app-tracker-stat">
            <span className="app-tracker-stat-label">Applied Date</span>
            <span className="app-tracker-stat-value">
              {formatDate(app.appliedAt) || "—"}
            </span>
          </div>
          <div className="app-tracker-stat">
            <span className="app-tracker-stat-label">Role Type</span>
            <span className="app-tracker-stat-value">
              {[empType, workMode, posting.location]
                .filter(Boolean)
                .join(" • ") || "Not specified"}
            </span>
          </div>
          <div className="app-tracker-stat">
            <span className="app-tracker-stat-label">Compensation / Exp</span>
            <span className="app-tracker-stat-value">
              {salary || expText || "Not specified"}
            </span>
          </div>
        </div>
      </div>

      <div className="app-subtabs" role="tablist">
        <button
          type="button"
          role="tab"
          aria-selected={activeSubTab === "overview"}
          className={`app-subtab ${
            activeSubTab === "overview" ? "app-subtab--active" : ""
          }`}
          onClick={() => setActiveSubTab("overview")}
        >
          Job Overview
        </button>
        <button
          type="button"
          role="tab"
          aria-selected={activeSubTab === "skills"}
          className={`app-subtab ${
            activeSubTab === "skills" ? "app-subtab--active" : ""
          }`}
          onClick={() => setActiveSubTab("skills")}
        >
          Skills ({skills.length})
        </button>
      </div>

      {activeSubTab === "overview" ? (
        <section className="app-overview-card">
          {paragraphs.length > 0 ? (
            <div className="job-description-body">
              {paragraphs.map((para, idx) => (
                <p key={idx}>{para}</p>
              ))}
            </div>
          ) : (
            <p className="dash-empty-sub">No job description available.</p>
          )}
        </section>
      ) : (
        <section className="app-overview-card">
          {skills.length === 0 ? (
            <p className="dash-empty-sub">No extracted skills listed.</p>
          ) : (
            <div className="skills-matrix">
              {requiredSkills.length > 0 && (
                <div className="skills-matrix-group">
                  <span className="skills-group-label">
                    Required ({requiredSkills.length})
                  </span>
                  <div className="job-skills-wrap">
                    {requiredSkills.map((skill, idx) => (
                      <span
                        key={skill.id || skill.slug || idx}
                        className={`job-skill-pill ${
                          skill.skillImportance === "HIGH"
                            ? "job-skill-pill--high"
                            : "job-skill-pill--req"
                        }`}
                      >
                        {skill.name}
                      </span>
                    ))}
                  </div>
                </div>
              )}

              {preferredSkills.length > 0 && (
                <div className="skills-matrix-group">
                  <span className="skills-group-label">
                    Preferred ({preferredSkills.length})
                  </span>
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
          )}
        </section>
      )}

      <ApplicationStatusModal
        isOpen={showStatusModal}
        subtitle={
          `${app.jobTitle || "Application"}${
            app.companyName ? ` • ${app.companyName}` : ""
          }`
        }
        currentStatus={app.status}
        isUpdating={isUpdatingStatus}
        scrollToTopOnOpen={true}
        errorMsg={modalError}
        onSelect={handleStatusChange}
        onClose={() => setShowStatusModal(false)}
      />

      <ResumePickerModal
        isOpen={showResumeEditor}
        title="Update Application Resume"
        subtitle={
          `${app.jobTitle || "Application"}${
            app.companyName ? ` • ${app.companyName}` : ""
          }`
        }
        resumes={resumes}
        selectedResumeId={selectedNewResumeId}
        isSaving={isSavingResume}
        scrollToTopOnOpen={true}
        confirmLabel="Save Resume"
        savingLabel="Saving..."
        errorMsg={modalError}
        onSelectResume={setSelectedNewResumeId}
        onConfirm={handleUpdateResume}
        onClose={() => setShowResumeEditor(false)}
      />

      <ConfirmDeleteModal
        isOpen={showDeleteConfirm}
        title="Delete Application?"
        message="Are you sure you want to delete this application record? This action cannot be undone."
        isDeleting={isDeleting}
        onCancel={() => setShowDeleteConfirm(false)}
        onConfirm={handleConfirmDelete}
      />
    </div>
  );
}
