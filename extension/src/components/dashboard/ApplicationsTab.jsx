import { useCallback, useEffect, useState } from "react";
import { API_ENDPOINTS, apiFetch } from "../../config/api.js";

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

export default function ApplicationsTab({ userId, onViewApplication }) {
  const [applications, setApplications] = useState([]);
  const [statusFilter, setStatusFilter] = useState("");
  const [companyFilter, setCompanyFilter] = useState("");
  const [sortDir, setSortDir] = useState("desc");
  const [isLoading, setIsLoading] = useState(false);
  const [viewingResumeAppId, setViewingResumeAppId] = useState(null);
  const [previewResume, setPreviewResume] = useState(null);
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
        setErrorMsg(body?.error?.message || "Unable to load applications.");
        return;
      }

      const pageData = body?.data;
      setApplications(
        Array.isArray(pageData?.content) ? pageData.content : []
      );
    } catch {
      setErrorMsg("Could not connect to the server to load applications.");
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
          body?.error?.message || "Unable to load resume for this application."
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
      setErrorMsg("Could not connect to the server to view resume.");
    } finally {
      setViewingResumeAppId(null);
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
          <option value="">All Statuses</option>
          <option value="APPLIED">Applied</option>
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
            Open any saved job and click Apply to track it here.
          </p>
        </div>
      ) : (
        <div className="jobs-list">
          {applications.map((app) => (
            <article key={app.id} className="job-card">
              <div className="job-card-main">
                <div className="job-card-top">
                  <h3 className="job-card-title">
                    {app.jobTitle || "Untitled Role"}
                  </h3>
                  {app.status && (
                    <span
                      className={`job-pill job-pill--${app.status.toLowerCase()}`}
                    >
                      {app.status}
                    </span>
                  )}
                </div>

                <p className="job-card-company">
                  {app.companyName || "Unknown Company"}
                  {app.appliedAt ? ` • Applied ${formatDate(app.appliedAt)}` : ""}
                </p>

                <div className="job-card-meta">
                  {app.selectedResumeName && (
                    <span className="job-meta-tag">
                      Resume: {app.selectedResumeName}
                    </span>
                  )}
                </div>
              </div>

              <div className="job-card-actions">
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
            </article>
          ))}
        </div>
      )}
    </div>
  );
}
