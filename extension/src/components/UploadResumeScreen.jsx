import { useRef, useState } from "react";
import {
  API_ENDPOINTS,
  apiFetch,
  isInputValidationError,
} from "../config/api.js";
import { sanitizeUserError } from "../utils/errorMessages.js";

const ALLOWED_EXTENSIONS = [".pdf", ".docx"];

function isValidResumeFile(file) {
  if (!file?.name) return false;
  const lower = file.name.toLowerCase();
  return ALLOWED_EXTENSIONS.some((ext) => lower.endsWith(ext));
}

function formatFileSize(bytes) {
  if (!bytes && bytes !== 0) return "";
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(2)} MB`;
}

export default function UploadResumeScreen({
  onUploadSuccess,
  embedded = false,
  onCancel,
  onUploadingChange,
}) {
  const [selectedFile, setSelectedFile] = useState(null);
  const [isDragging, setIsDragging] = useState(false);
  const [errorMsg, setErrorMsg] = useState("");
  const [isUploading, setIsUploading] = useState(false);
  const [isShaking, setIsShaking] = useState(false);
  const [creditToast, setCreditToast] = useState(false);
  const fileInputRef = useRef(null);

  const triggerOutOfCreditsFeedback = () => {
    setIsShaking(true);
    setCreditToast(true);
    window.setTimeout(() => setIsShaking(false), 500);
    window.setTimeout(() => setCreditToast(false), 2800);
  };

  const handleFilePick = (file) => {
    setErrorMsg("");
    if (!file) return;
    if (!isValidResumeFile(file)) {
      setSelectedFile(null);
      setErrorMsg("Please select a valid PDF or DOCX resume file.");
      return;
    }
    setSelectedFile(file);
  };

  const handleDrop = (event) => {
    event.preventDefault();
    setIsDragging(false);
    const file = event.dataTransfer?.files?.[0];
    handleFilePick(file);
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    setErrorMsg("");

    if (!selectedFile) {
      setErrorMsg("Please choose a PDF or DOCX file to upload.");
      return;
    }

    const formData = new FormData();
    formData.append("file", selectedFile);

    setIsUploading(true);
    onUploadingChange?.(true);
    try {
      const response = await apiFetch(API_ENDPOINTS.RESUMES.UPLOAD, {
        method: "POST",
        body: formData,
      });

      const body = await response.json().catch(() => null);
      if (!response.ok) {
        if (isInputValidationError(body)) return;
        const subErrors = body?.error?.subErrors;
        const message =
          Array.isArray(subErrors) && subErrors.length > 0
            ? subErrors.join(" ")
            : body?.error?.message || "Failed to upload resume. Please try again.";
        if (
          response.status === 402 ||
          message.toLowerCase().includes("insufficient credits")
        ) {
          triggerOutOfCreditsFeedback();
          return;
        }
        setErrorMsg(
          sanitizeUserError(
            message,
            "Failed to upload resume. Please try again.",
            "resume"
          )
        );
        return;
      }

      if (!body?.data?.resumeId) {
        setErrorMsg("Unable to upload resume. Please try again.");
        return;
      }

      onUploadSuccess(body.data);
    } catch {
      setErrorMsg("Unable to connect right now. Please try again.");
    } finally {
      setIsUploading(false);
      onUploadingChange?.(false);
    }
  };

  const Wrapper = embedded ? "div" : "main";
  const wrapperClass = embedded ? "embedded-panel" : "popup popup--auth";

  return (
    <Wrapper className={wrapperClass}>
      {embedded && onCancel && (
        <div className="auth-topbar">
          <button
            type="button"
            className="back-btn"
            onClick={onCancel}
            disabled={isUploading}
            aria-label="Back to settings"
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
            <span>Back to Profiles</span>
          </button>
        </div>
      )}
      <header className="auth-header">
        <h1 className="auth-title">Upload Your Resume</h1>
        <p className="auth-subtitle">
          Upload your resume in PDF or DOCX so ApplyFlow can extract your skills
          and experience.
        </p>
      </header>

      <form className="auth-form" onSubmit={handleSubmit} noValidate>
        <div
          className={`dropzone ${isDragging ? "dropzone--active" : ""} ${
            selectedFile ? "dropzone--selected" : ""
          } ${isUploading ? "dropzone--disabled" : ""}`}
          onClick={() => !isUploading && fileInputRef.current?.click()}
          onDragOver={(e) => {
            e.preventDefault();
            if (!isUploading) setIsDragging(true);
          }}
          onDragLeave={() => setIsDragging(false)}
          onDrop={(e) => {
            if (isUploading) {
              e.preventDefault();
              return;
            }
            handleDrop(e);
          }}
          role="button"
          tabIndex={isUploading ? -1 : 0}
          aria-disabled={isUploading}
          onKeyDown={(e) => {
            if (isUploading) return;
            if (e.key === "Enter" || e.key === " ") {
              e.preventDefault();
              fileInputRef.current?.click();
            }
          }}
          aria-label="Select PDF or DOCX resume file"
        >
          <input
            ref={fileInputRef}
            type="file"
            accept=".pdf,.docx,application/pdf,application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            className="dropzone-input"
            onChange={(e) => handleFilePick(e.target.files?.[0])}
          />

          <div className="dropzone-icon" aria-hidden="true">
            <svg viewBox="0 0 40 40" fill="none">
              <circle cx="20" cy="20" r="20" fill="#EFF6FF" />
              <path
                d="M20 26V14M20 14L15.5 18.5M20 14L24.5 18.5"
                stroke="#2563EB"
                strokeWidth="2"
                strokeLinecap="round"
                strokeLinejoin="round"
              />
              <path
                d="M13 26.5H27"
                stroke="#93C5FD"
                strokeWidth="2"
                strokeLinecap="round"
              />
            </svg>
          </div>

          {selectedFile ? (
            <div className="dropzone-file">
              <p className="dropzone-filename">{selectedFile.name}</p>
              <p className="dropzone-filesize">
                {formatFileSize(selectedFile.size)} • Click to change
              </p>
            </div>
          ) : (
            <div className="dropzone-placeholder">
              <p className="dropzone-title">
                Drop your resume here or <span>browse</span>
              </p>
              <p className="dropzone-hint">Supports PDF and DOCX</p>
            </div>
          )}
        </div>

        {errorMsg && (
          <div className="api-error-box" role="alert">
            <p className="api-error-item">{errorMsg}</p>
          </div>
        )}

        <button
          type="submit"
          className={`btn-signup-gradient ${isShaking ? "btn-shake" : ""}`}
          disabled={isUploading}
        >
          {isUploading ? "Uploading Resume..." : "Submit"}
        </button>
      </form>

      {creditToast && (
        <div className="credits-toast" role="status">
          Out of credits
        </div>
      )}
    </Wrapper>
  );
}
