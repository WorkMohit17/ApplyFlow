import { useCallback, useEffect, useState } from "react";
import { API_ENDPOINTS, apiFetch } from "../../config/api.js";
import { sanitizeUserError } from "../../utils/errorMessages.js";
import {
  APPLICATION_STATUS_OPTIONS,
  ApplicationStatusModal,
  ResumePickerModal,
  getStatusOption,
} from "./SelectionModals.jsx";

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

function formatStatusLabel(status) {
  const found = APPLICATION_STATUS_OPTIONS.find(
    (opt) => opt.value.toUpperCase() === String(status || "").toUpperCase()
  );
  return found ? found.label : status;
}

export default function ApplicationsTab({
  userId,
  resumes = [],
  onViewApplication,
}) {
  const [applications, setApplications] = useState([]);
  const [statusFilter, setStatusFilter] = useState("");
  const [companyFilter, setCompanyFilter] = useState("");
  const [sortDir, setSortDir] = useState("desc");
  const [isLoading, setIsLoading] = useState(false);
  const [viewingResumeAppId, setViewingResumeAppId] = useState(null);
  const [previewResume, setPreviewResume] = useState(null);
  const [updatingStatusAppId, setUpdatingStatusAppId] = useState(null);
  const [statusModalApp, setStatusModalApp] = useState(null);
  const [resumeModalApp, setResumeModalApp] = useState(null);
  const [selectedNewResumeId, setSelectedNewResumeId] = useState(null);
  const [isSavingResume, setIsSavingResume] = useState(false);
  const [modalError, setModalError] = useState("");
  const [errorMsg, setErrorMsg] = useState("");

  const loadApplications = useCallback(async () => {
    if (!userId) return;
    setIsLoading(true);
    setErrorMsg("");

    try {
      const endpoint = API_ENDPOINTS.APPLICATIONS.LIST({
        userId,
        status: statusFilter,
        companyName: companyFilter.trim(),
        page: 0,
        size: 20,
        sortDir,
      });

      const response = await apiFetch(endpoint, { method: "GET" });
      const body = await response.json().catch(() => null);
      if (!response.ok) {
        setErrorMsg(
          sanitizeUserError(
            body?.error?.message,
            "Unable to load applications."
          )
        );
        return;
      }

      const pageData = body?.data;
      setApplications(
        Array.isArray(pageData?.content) ? pageData.content : []
      );
    } catch {
      setErrorMsg("Unable to connect right now. Please try again.");
    } finally {
      setIsLoading(false);
    }
  }, [userId, statusFilter, companyFilter, sortDir]);

  useEffect(() => {
    loadApplications();
  }, [loadApplications]);

  useEffect(() => {
    return () => {
      if (previewResume?.url) {
        URL.revokeObjectURL(previewResume.url);
      }
    };
  }, [previewResume]);

  const handleClosePreview = () => {
    if (previewResume?.url) {
      URL.revokeObjectURL(previewResume.url);
    }
    setPreviewResume(null);
  };

  const handleViewResume = async (app) => {
    if (!app?.resumeId) return;
    setErrorMsg("");
    setViewingResumeAppId(app.id);

    try {
      const response = await apiFetch(
        API_ENDPOINTS.RESUMES.DOWNLOAD(app.resumeId),
        { method: "GET" }
      );

      if (!response.ok) {
        const body = await response.json().catch(() => null);
        setErrorMsg(
          sanitizeUserError(
            body?.error?.message,
            "Unable to load resume for this application."
          )
        );
        return;
      }

      const blob = await response.blob();
      const blobUrl = URL.createObjectURL(blob);
      setPreviewResume({
        url: blobUrl,
        fileName: app.selectedResumeName || `resume-${app.resumeId}.pdf`,
        contentType: blob.type || "",
      });
    } catch {
      setErrorMsg("Unable to connect right now. Please try again.");
    } finally {
      setViewingResumeAppId(null);
    }
  };

  const openStatusModal = (app) => {
    setErrorMsg("");
    setModalError("");
    setResumeModalApp(null);
    setStatusModalApp(app);
  };

  const handleStatusChange = async (app, nextStatus) => {
    if (!app?.id || !userId || !nextStatus || updatingStatusAppId) return;
    setErrorMsg("");
    setModalError("");
    setUpdatingStatusAppId(app.id);

    try {
      const response = await apiFetch(
        API_ENDPOINTS.APPLICATIONS.UPDATE_STATUS(app.id, userId),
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

      const updated = body?.data;
      setApplications((prev) =>
        prev.map((item) =>
          item.id === app.id
            ? {
                ...item,
                ...(updated || {}),
                status: updated?.status || nextStatus,
              }
            : item
        )
      );
      setStatusModalApp(null);
      if (typeof window !== "undefined") {
        window.dispatchEvent(new CustomEvent("applyflow:analytics-updated"));
      }
    } catch {
      setModalError("Unable to connect right now. Please try again.");
    } finally {
      setUpdatingStatusAppId(null);
    }
  };

  const openResumeModal = (app) => {
    setErrorMsg("");
    setModalError("");
    setStatusModalApp(null);
    setResumeModalApp(app);
    setSelectedNewResumeId(app.resumeId || resumes[0]?.id || null);
  };

  const handleUpdateApplicationResume = async (app) => {
    if (!app?.id || !userId || isSavingResume) return;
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
        API_ENDPOINTS.APPLICATIONS.UPDATE_RESUME(app.id, userId),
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

      const updated = body?.data;
      setApplications((prev) =>
        prev.map((item) =>
          item.id === app.id
            ? {
                ...item,
                ...(updated || {}),
                profileId: updated?.profileId ?? chosen.profileId,
                resumeId: updated?.resumeId ?? chosen.id,
                selectedResumeName:
                  updated?.selectedResumeName ?? chosen.fileName,
              }
            : item
        )
      );
      setResumeModalApp(null);
    } catch {
      setModalError("Unable to connect right now. Please try again.");
    } finally {
      setIsSavingResume(false);
    }
  };

  if (previewResume) {
    return (
      <div className="resume-viewer-panel">
        <div className="job-details-topbar">
          <button
            type="button"
            className="back-btn"
            onClick={handleClosePreview}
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
            <span>Applications</span>
          </button>

          <div className="resume-viewer-actions">
            <span className="resume-viewer-filename">
              {previewResume.fileName}
            </span>
            <a
              href={previewResume.url}
              download={previewResume.fileName}
              className="btn-view-resume"
            >
              Download
            </a>
          </div>
        </div>

        <iframe
          src={previewResume.url}
          title={previewResume.fileName}
          className="resume-viewer-frame"
        />
      </div>
    );
  }

  return (
    <div className="saved-jobs-panel">
      <div className="settings-head">
        <div>
          <h2 className="dash-page-title">Applications</h2>
          <p className="dash-page-sub">
            Click any status pill or Update Resume to keep your progress updated.
          </p>
        </div>
      </div>

      <div className="jobs-filter-bar">
        <input
          type="search"
          className="filter-search"
          placeholder="Filter by company..."
          aria-label="Filter by company name"
          value={companyFilter}
          onChange={(e) => setCompanyFilter(e.target.value)}
        />

        <select
          className="filter-select"
          aria-label="Filter by application status"
          value={statusFilter}
          onChange={(e) => setStatusFilter(e.target.value)}
        >
          <option value="">All statuses</option>
          {APPLICATION_STATUS_OPTIONS.map((opt) => (
            <option key={opt.value} value={opt.value}>
              {opt.label}
            </option>
          ))}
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

      {isLoading && applications.length === 0 ? (
        <div className="dash-empty">
          <div className="status-spinner status-spinner--sm" aria-hidden="true" />
          <p className="dash-empty-sub">Loading applications...</p>
        </div>
      ) : applications.length === 0 ? (
        <div className="dash-empty">
          <p className="dash-empty-title">No Applications Yet</p>
          <p className="dash-empty-sub">
            Open any saved job and click Ready to Apply to track it here.
          </p>
        </div>
      ) : (
        <div className="jobs-list">
          {applications.map((app) => {
            const statusOpt = getStatusOption(app.status);

            return (
              <article key={app.id} className="job-card job-card--col">
                <div className="job-card-main">
                  <div className="job-card-top">
                    <h3 className="job-card-title">
                      {app.jobTitle || "Untitled Role"}
                    </h3>
                    {app.status && (
                      <span
                        className={`job-pill job-pill--${statusOpt.slug}`}
                      >
                        {formatStatusLabel(app.status)}
                      </span>
                    )}
                  </div>

                  <p className="job-card-company">
                    {app.companyName || "Unknown Company"}
                    {app.appliedAt
                      ? ` • Applied ${formatDate(app.appliedAt)}`
                      : ""}
                  </p>

                  <div className="job-card-meta">
                    {app.selectedResumeName && (
                      <span className="job-meta-tag">
                        Resume: {app.selectedResumeName}
                      </span>
                    )}
                  </div>
                </div>

                <div className="app-card-actions-bar">
                  <button
                    type="button"
                    className={`app-status-trigger app-status-trigger--${statusOpt.slug}`}
                    aria-label={`Update status for ${app.jobTitle || "application"}`}
                    onClick={() => openStatusModal(app)}
                  >
                    <span className="app-status-dot" aria-hidden="true" />
                    <span>{statusOpt.label}</span>
                    <span className="app-status-caret" aria-hidden="true">▾</span>
                  </button>

                  <div className="app-card-action-btns">
                    <button
                      type="button"
                      className="btn-view-resume"
                      onClick={() => openResumeModal(app)}
                      disabled={resumes.length === 0}
                    >
                      Update Resume
                    </button>

                    <button
                      type="button"
                      className="btn-view-resume"
                      onClick={() => handleViewResume(app)}
                      disabled={viewingResumeAppId === app.id || !app.resumeId}
                    >
                      {viewingResumeAppId === app.id
                        ? "Loading..."
                        : "View Resume"}
                    </button>

                    <button
                      type="button"
                      className="btn-view-details"
                      onClick={() => onViewApplication(app.id)}
                    >
                      View Application
                    </button>
                  </div>
                </div>
              </article>
            );
          })}
        </div>
      )}

      <ApplicationStatusModal
        isOpen={Boolean(statusModalApp)}
        subtitle={
          statusModalApp
            ? `${statusModalApp.jobTitle || "Application"}${
                statusModalApp.companyName
                  ? ` • ${statusModalApp.companyName}`
                  : ""
              }`
            : ""
        }
        currentStatus={statusModalApp?.status}
        isUpdating={Boolean(
          statusModalApp && updatingStatusAppId === statusModalApp.id
        )}
        errorMsg={modalError}
        onSelect={(nextStatus) => handleStatusChange(statusModalApp, nextStatus)}
        onClose={() => setStatusModalApp(null)}
      />

      <ResumePickerModal
        isOpen={Boolean(resumeModalApp)}
        title="Update Application Resume"
        subtitle={
          resumeModalApp
            ? `${resumeModalApp.jobTitle || "Application"}${
                resumeModalApp.companyName
                  ? ` • ${resumeModalApp.companyName}`
                  : ""
              }`
            : ""
        }
        resumes={resumes}
        selectedResumeId={selectedNewResumeId}
        isSaving={isSavingResume}
        confirmLabel="Save Resume"
        savingLabel="Updating..."
        errorMsg={modalError}
        onSelectResume={setSelectedNewResumeId}
        onConfirm={() => handleUpdateApplicationResume(resumeModalApp)}
        onClose={() => setResumeModalApp(null)}
      />
    </div>
  );
}
