import { useState } from "react";
import {
  API_ENDPOINTS,
  extractAndStoreTokens,
  getApiUrl,
} from "../config/api.js";
import {
  STRONG_PASSWORD_MESSAGE,
  STRONG_PASSWORD_REGEX,
} from "../utils/validation.js";

export default function ResetPasswordScreen({
  resetToken,
  onBack,
  onResetSuccess,
}) {
  const [newPassword, setNewPassword] = useState("");
  const [showPassword, setShowPassword] = useState(false);
  const [fieldError, setFieldError] = useState("");
  const [apiErrors, setApiErrors] = useState([]);
  const [isSubmitting, setIsSubmitting] = useState(false);

  const handleSubmit = async (event) => {
    event.preventDefault();
    setFieldError("");
    setApiErrors([]);

    if (!STRONG_PASSWORD_REGEX.test(newPassword)) {
      setFieldError(STRONG_PASSWORD_MESSAGE);
      return;
    }

    setIsSubmitting(true);
    try {
      const response = await fetch(
        getApiUrl(API_ENDPOINTS.AUTH.RESET_PASSWORD),
        {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          credentials: "include",
          body: JSON.stringify({ resetToken, newPassword }),
        }
      );

      if (response.status === 204) {
        await extractAndStoreTokens(response, null);
        onResetSuccess();
        return;
      }

      const body = await response.json().catch(() => null);
      if (response.ok) {
        await extractAndStoreTokens(response, body);
        onResetSuccess();
        return;
      }

      const subErrors = body?.error?.subErrors;
      if (Array.isArray(subErrors) && subErrors.length > 0) {
        setApiErrors(subErrors);
      } else {
        setApiErrors([
          body?.error?.message || "Unable to reset password. Please try again.",
        ]);
      }
    } catch {
      setApiErrors(["Unable to connect right now. Please try again."]);
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <main className="popup popup--auth">
      <div className="auth-topbar">
        <button
          type="button"
          className="back-btn"
          onClick={onBack}
          aria-label="Back to OTP verification"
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
          <span>Back</span>
        </button>
      </div>

      <header className="auth-header">
        <h1 className="auth-title">Set New Password</h1>
        <p className="auth-subtitle">
          Create a strong new password for your ApplyJobs account.
        </p>
      </header>

      <form className="auth-form" onSubmit={handleSubmit} noValidate>
        <div className="form-group">
          <label htmlFor="reset-new-password" className="form-label">
            New Password
          </label>
          <div
            className={`input-wrap ${fieldError ? "input-wrap--error" : ""}`}
          >
            <span className="input-icon" aria-hidden="true">
              <svg viewBox="0 0 20 20" fill="none">
                <rect
                  x="4"
                  y="8.75"
                  width="12"
                  height="8.25"
                  rx="2"
                  stroke="currentColor"
                  strokeWidth="1.5"
                />
                <path
                  d="M6.75 8.75V6.5C6.75 4.70507 8.20507 3.25 10 3.25C11.7949 3.25 13.25 4.70507 13.25 6.5V8.75"
                  stroke="currentColor"
                  strokeWidth="1.5"
                  strokeLinecap="round"
                />
              </svg>
            </span>
            <input
              id="reset-new-password"
              type={showPassword ? "text" : "password"}
              className="form-input"
              placeholder="Create a strong password"
              autoComplete="new-password"
              value={newPassword}
              onChange={(e) => {
                setNewPassword(e.target.value);
                if (fieldError) setFieldError("");
              }}
            />
            <button
              type="button"
              className="eye-toggle"
              onClick={() => setShowPassword((prev) => !prev)}
              aria-label={showPassword ? "Hide password" : "Show password"}
            >
              {showPassword ? (
                <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
                  <path
                    d="M3 3L17 17"
                    stroke="currentColor"
                    strokeWidth="1.5"
                    strokeLinecap="round"
                  />
                  <path
                    d="M8.5 8.6C8.18 8.95 8 9.45 8 10C8 11.1 8.9 12 10 12C10.55 12 11.05 11.82 11.4 11.5"
                    stroke="currentColor"
                    strokeWidth="1.5"
                    strokeLinecap="round"
                  />
                  <path
                    d="M5.6 5.8C3.95 6.95 2.75 8.65 2.25 10C3.35 12.95 6.4 15 10 15C11.4 15 12.7 14.68 13.85 14.12M16.15 12.4C16.95 11.7 17.5 10.85 17.75 10C16.65 7.05 13.6 5 10 5C9.3 5 8.65 5.08 8 5.24"
                    stroke="currentColor"
                    strokeWidth="1.5"
                    strokeLinecap="round"
                    strokeLinejoin="round"
                  />
                </svg>
              ) : (
                <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
                  <path
                    d="M2.25 10C3.35 7.05 6.4 5 10 5C13.6 5 16.65 7.05 17.75 10C16.65 12.95 13.6 15 10 15C6.4 15 3.35 12.95 2.25 10Z"
                    stroke="currentColor"
                    strokeWidth="1.5"
                    strokeLinejoin="round"
                  />
                  <circle
                    cx="10"
                    cy="10"
                    r="2.25"
                    stroke="currentColor"
                    strokeWidth="1.5"
                  />
                </svg>
              )}
            </button>
          </div>
          {fieldError && (
            <p className="field-error" role="alert">
              {fieldError}
            </p>
          )}
        </div>

        {apiErrors.length > 0 && (
          <div className="api-error-box" role="alert">
            {apiErrors.map((err, idx) => (
              <p key={idx} className="api-error-item">
                {err}
              </p>
            ))}
          </div>
        )}

        <button
          type="submit"
          className="btn-signup-gradient"
          disabled={isSubmitting}
        >
          {isSubmitting ? "Updating Password..." : "Reset Password"}
        </button>
      </form>
    </main>
  );
}
