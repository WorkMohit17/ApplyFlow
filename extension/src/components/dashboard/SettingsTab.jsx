import { useState } from "react";
import UploadResumeScreen from "../UploadResumeScreen.jsx";
import ResumeStatusScreen from "../ResumeStatusScreen.jsx";

export default function SettingsTab({
  resumes,
  activeResumeId,
  isLoading,
  errorMsg,
  onSelectProfile,
  onRefresh,
}) {
  const [settingsView, setSettingsView] = useState("list");
  const [uploadingResumeMeta, setUploadingResumeMeta] = useState(null);

  if (settingsView === "upload") {
    return (
      <UploadResumeScreen
        embedded
        onCancel={() => setSettingsView("list")}
        onUploadSuccess={(meta) => {
          setUploadingResumeMeta(meta);
          setSettingsView("polling");
        }}
      />
    );
  }

  if (settingsView === "polling") {
    return (
      <ResumeStatusScreen
        embedded
        resumeMeta={uploadingResumeMeta}
        onRetryUpload={() => setSettingsView("upload")}
        onCompleted={async () => {
          await onRefresh(uploadingResumeMeta?.resumeId);
          setUploadingResumeMeta(null);
          setSettingsView("list");
        }}
      />
    );
  }

  const validResumes = resumes.filter(
    (item) =>
      item &&
      item.parsingStatus !== "FAILED" &&
      item.parsingStatus !== "WAITING_FOR_CREDITS"
  );

  return (
    <div className="settings-panel">
      <div className="settings-head">
        <div>
          <h2 className="dash-page-title">Settings</h2>
        </div>
      </div>

      <section
        className="settings-property-card"
        aria-labelledby="setting-active-profile"
      >
        <div className="settings-property-head">
          <div>
            <h3 id="setting-active-profile" className="settings-property-title">
              Active Profile
            </h3>
            <p className="dash-page-sub">
              Please select your active <strong>profile</strong>.
            </p>
          </div>
          <button
            type="button"
            className="btn-primary-sm btn-add-resume"
            onClick={() => setSettingsView("upload")}
          >
            + Add New Resume
          </button>
        </div>

        {errorMsg && (
          <div className="api-error-box" role="alert">
            <p className="api-error-item">{errorMsg}</p>
          </div>
        )}

        {isLoading && validResumes.length === 0 ? (
          <div className="dash-empty">
            <div
              className="status-spinner status-spinner--sm"
              aria-hidden="true"
            />
            <p className="dash-empty-sub">Loading your profiles...</p>
          </div>
        ) : validResumes.length === 0 ? (
          <div className="dash-empty">
            <p className="dash-empty-title">No Resumes Found</p>
            <p className="dash-empty-sub">
              Click Add New Resume to upload your first PDF or DOCX resume.
            </p>
          </div>
        ) : (
          <div
            className="profile-list"
            role="radiogroup"
            aria-label="User Profiles"
          >
            {validResumes.map((item) => {
              const isCurrent = item.id === activeResumeId;
              return (
                <button
                  key={item.id}
                  type="button"
                  role="radio"
                  aria-checked={isCurrent}
                  className={`profile-option ${isCurrent ? "profile-option--active" : ""
                    }`}
                  onClick={() => onSelectProfile(item)}
                >
                  <span className="profile-radio" aria-hidden="true">
                    {isCurrent && <span className="profile-radio-dot" />}
                  </span>

                  <div className="profile-option-body">
                    <div className="profile-option-top">
                      <span className="profile-option-name">
                        {item.fileName}
                      </span>
                      {isCurrent && (
                        <span className="current-profile-badge">
                          currentProfile
                        </span>
                      )}
                    </div>
                    <div className="profile-option-meta">
                      <span>Profile #{item.profileId}</span>
                      <span>•</span>
                      <span>{item.fileType || "PDF"}</span>
                      {typeof item.completenessScore === "number" && (
                        <>
                          <span>•</span>
                          <span>{item.completenessScore}% complete</span>
                        </>
                      )}
                    </div>
                  </div>
                </button>
              );
            })}
          </div>
        )}
      </section>
    </div>
  );
}
