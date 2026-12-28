import { useEffect } from "react";
import { createPortal } from "react-dom";
import { scrollDashboardToTop } from "../../utils/scroll.js";

export const APPLICATION_STATUS_OPTIONS = [
  { value: "READY_TO_APPLY", label: "Ready to Apply", slug: "ready_to_apply" },
  { value: "APPLIED", label: "Applied", slug: "applied" },
  { value: "INTERVIEWING", label: "Interviewing", slug: "interviewing" },
  { value: "OFFER", label: "Offer", slug: "offer" },
  { value: "Rejected", label: "Rejected", slug: "rejected" },
];

export function getStatusOption(status) {
  return (
    APPLICATION_STATUS_OPTIONS.find(
      (opt) => opt.value.toUpperCase() === String(status || "").toUpperCase()
    ) || APPLICATION_STATUS_OPTIONS[1]
  );
}

const RESUME_ACCENTS = ["blue", "cyan", "green", "amber", "red"];

/**
 * Full-screen frozen modal for selecting an application status in ApplyJobs logo colors.
 */
export function ApplicationStatusModal({
  isOpen,
  title = "Change Application Status",
  subtitle = "",
  currentStatus = "",
  isUpdating = false,
  scrollToTopOnOpen = false,
  errorMsg = "",
  onSelect,
  onClose,
}) {
  useEffect(() => {
    if (isOpen && scrollToTopOnOpen) {
      scrollDashboardToTop();
    }
  }, [isOpen, scrollToTopOnOpen]);

  if (!isOpen || typeof document === "undefined") return null;

  return createPortal(
    <div
      className="app-modal-backdrop"
      role="dialog"
      aria-modal="true"
      aria-labelledby="app-status-modal-title"
      onClick={() => {
        if (!isUpdating) onClose?.();
      }}
    >
      <div className="app-modal-card" onClick={(e) => e.stopPropagation()}>
        <div className="app-modal-head">
          <div>
            <h3 id="app-status-modal-title" className="app-modal-title">
              {title}
            </h3>
            {subtitle && <p className="app-modal-sub">{subtitle}</p>}
          </div>
          <button
            type="button"
            className="capture-banner-close"
            aria-label="Close status picker"
            disabled={isUpdating}
            onClick={onClose}
          >
            ×
          </button>
        </div>

        {errorMsg && (
          <div className="api-error-box" role="alert">
            <p className="api-error-item">{errorMsg}</p>
          </div>
        )}

        <div className="app-status-option-list">
          {APPLICATION_STATUS_OPTIONS.map((opt) => {
            const isSelected =
              String(currentStatus || "").toUpperCase() ===
              opt.value.toUpperCase();
            return (
              <button
                key={opt.value}
                type="button"
                disabled={isUpdating}
                className={`app-status-option app-status-option--${opt.slug} ${
                  isSelected ? "app-status-option--active" : ""
                }`}
                onClick={() => onSelect?.(opt.value)}
              >
                <span className="app-status-option-left">
                  <span className="app-status-dot" aria-hidden="true" />
                  <span>{opt.label}</span>
                </span>
                {isSelected && (
                  <span className="app-status-check" aria-hidden="true">
                    Current ✓
                  </span>
                )}
              </button>
            );
          })}
        </div>
      </div>
    </div>,
    document.body
  );
}

/**
 * Full-screen frozen modal for selecting a resume profile with ApplyJobs logo colors.
 */
export function ResumePickerModal({
  isOpen,
  title = "Choose Resume",
  subtitle = "",
  resumes = [],
  selectedResumeId = null,
  isSaving = false,
  scrollToTopOnOpen = false,
  confirmLabel = "Save Resume",
  savingLabel = "Saving...",
  errorMsg = "",
  onSelectResume,
  onConfirm,
  onClose,
}) {
  useEffect(() => {
    if (isOpen && scrollToTopOnOpen) {
      scrollDashboardToTop();
    }
  }, [isOpen, scrollToTopOnOpen]);

  if (!isOpen || typeof document === "undefined") return null;

  return createPortal(
    <div
      className="app-modal-backdrop"
      role="dialog"
      aria-modal="true"
      aria-labelledby="app-resume-modal-title"
      onClick={() => {
        if (!isSaving) onClose?.();
      }}
    >
      <div className="app-modal-card" onClick={(e) => e.stopPropagation()}>
        <div className="app-modal-head">
          <div>
            <h3 id="app-resume-modal-title" className="app-modal-title">
              {title}
            </h3>
            {subtitle && <p className="app-modal-sub">{subtitle}</p>}
          </div>
          <button
            type="button"
            className="capture-banner-close"
            aria-label="Close resume picker"
            disabled={isSaving}
            onClick={onClose}
          >
            ×
          </button>
        </div>

        {errorMsg && (
          <div className="api-error-box" role="alert">
            <p className="api-error-item">{errorMsg}</p>
          </div>
        )}

        {resumes.length === 0 ? (
          <p className="dash-empty-sub">
            No resumes found. Upload a resume in Settings first.
          </p>
        ) : (
          <div className="app-resume-option-list">
            {resumes.map((r, index) => {
              const isSelected = Number(selectedResumeId) === Number(r.id);
              const accent = RESUME_ACCENTS[index % RESUME_ACCENTS.length];
              return (
                <button
                  key={r.id}
                  type="button"
                  disabled={isSaving}
                  className={`app-resume-option app-resume-option--${accent} ${
                    isSelected ? "app-resume-option--active" : ""
                  }`}
                  onClick={() => onSelectResume?.(r.id)}
                >
                  <span className="app-status-option-left">
                    <span className="app-status-dot" aria-hidden="true" />
                    <span className="app-resume-option-name">{r.fileName}</span>
                  </span>
                  {isSelected && (
                    <span className="app-status-check" aria-hidden="true">
                      Selected ✓
                    </span>
                  )}
                </button>
              );
            })}
          </div>
        )}

        <div className="app-modal-actions">
          <button
            type="button"
            className="btn-mini-dismiss"
            disabled={isSaving}
            onClick={onClose}
          >
            Cancel
          </button>
          {resumes.length > 0 && (
            <button
              type="button"
              className="btn-mini-view-status"
              disabled={isSaving || !selectedResumeId}
              onClick={onConfirm}
            >
              {isSaving ? savingLabel : confirmLabel}
            </button>
          )}
        </div>
      </div>
    </div>,
    document.body
  );
}
