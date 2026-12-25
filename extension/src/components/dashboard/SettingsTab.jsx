import { useEffect, useState } from "react";
import UploadResumeScreen from "../UploadResumeScreen.jsx";
import ResumeStatusScreen from "../ResumeStatusScreen.jsx";

export default function SettingsTab({
  resumes,
  activeResumeId,
  isLoading,
  errorMsg,
  onSelectProfile,
  onRefresh,
  onUploadLockChange,
  theme = "light",
  onToggleTheme,
}) {
  const [settingsView, setSettingsView] = useState("list");
  const [uploadingResumeMeta, setUploadingResumeMeta] = useState(null);
  const [isUploadingFile, setIsUploadingFile] = useState(false);

  const isLocked = isUploadingFile || settingsView === "polling";
  const isDark = theme === "dark";

  useEffect(() => {
    onUploadLockChange?.(isLocked);
  }, [isLocked, onUploadLockChange]);

  useEffect(() => {
    return () => {
      onUploadLockChange?.(false);
    };
  }, [onUploadLockChange]);

  if (settingsView === "upload") {
    return (
      <UploadResumeScreen
        embedded
        onUploadingChange={setIsUploadingFile}
        onCancel={() => {
          if (isUploadingFile) return;
          setSettingsView("list");
        }}
        onUploadSuccess={(meta) => {
          setIsUploadingFile(false);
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

      {/* Appearance / Dark Mode Toggle above Active Profile */}
      <section
        className="settings-property-card"
        aria-labelledby="setting-appearance"
      >
        <div className="settings-theme-row">
          <div>
            <h3 id="setting-appearance" className="settings-property-title">
              Dark Mode
            </h3>
            <p className="dash-page-sub">
              Switch between light and dark theme across the extension.
            </p>
          </div>

          <button
            type="button"
            role="switch"
            aria-checked={isDark}
            aria-label="Toggle dark mode"
            className={`theme-switch ${isDark ? "theme-switch--dark" : ""}`}
            onClick={onToggleTheme}
          >
            <span className="theme-switch-track">
              <span className="theme-switch-thumb">
                {isDark ? "🌙" : "☀️"}
              </span>
            </span>
            <span className="theme-switch-text">
              {isDark ? "Dark" : "Light"}
            </span>
          </button>
        </div>
      </section>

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
              Select which resume profile ApplyFlow should use.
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
          <div className="profile-list" role="list" aria-label="User Profiles">
            {validResumes.map((item) => {
              const isCurrent = item.id === activeResumeId;
              return (
                <div
                  key={item.id}
                  role="listitem"
                  className={`profile-option ${
                    isCurrent ? "profile-option--active" : ""
                  }`}
                >
                  <div className="profile-option-body">
                    <div className="profile-option-top">
                      <span className="profile-option-name">
                        {item.fileName}
                      </span>
                    </div>
                    <div className="profile-option-meta">
                      <span>{item.fileType || "PDF"}</span>
                      {typeof item.completenessScore === "number" && (
                        <>
                          <span>•</span>
                          <span>{item.completenessScore}% complete</span>
                        </>
                      )}
                    </div>
                  </div>

                  <div className="profile-option-action">
                    {isCurrent ? (
                      <span className="current-profile-badge">Active ✓</span>
                    ) : (
                      <button
                        type="button"
                        className="btn-set-active"
                        onClick={() => onSelectProfile(item)}
                      >
                        Set as Active
                      </button>
                    )}
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </section>
    </div>
  );
}
