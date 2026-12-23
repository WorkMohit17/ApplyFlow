import { useState } from "react";
import { API_ENDPOINTS, getApiUrl } from "../config/api.js";
import { EMAIL_REGEX } from "../utils/validation.js";

export default function ForgotPasswordScreen({
  initialEmail = "",
  onBack,
  onOtpSent,
}) {
  const [email, setEmail] = useState(initialEmail);
  const [fieldError, setFieldError] = useState("");
  const [apiError, setApiError] = useState("");
  const [isSubmitting, setIsSubmitting] = useState(false);

  const handleSubmit = async (event) => {
    event.preventDefault();
    setFieldError("");
    setApiError("");

    const trimmedEmail = email.trim();
    if (!EMAIL_REGEX.test(trimmedEmail)) {
      setFieldError("Please enter a valid email address.");
      return;
    }

    setIsSubmitting(true);
    try {
      const response = await fetch(
        getApiUrl(API_ENDPOINTS.AUTH.FORGOT_PASSWORD_REQUEST_OTP),
        {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          credentials: "include",
          body: JSON.stringify({ email: trimmedEmail }),
        }
      );

      const body = await response.json().catch(() => null);
      if (!response.ok) {
        const subErrors = body?.error?.subErrors;
        setApiError(
          Array.isArray(subErrors) && subErrors.length > 0
            ? subErrors.join(" ")
            : body?.error?.message || "Unable to send reset OTP."
        );
        return;
      }

      onOtpSent({
        email: trimmedEmail,
        otpMeta: body?.data || {
          message: `If an active account exists for ${trimmedEmail}, a verification OTP has been sent.`,
          expiresInSeconds: 300,
          resendAvailableInSeconds: 60,
        },
      });
    } catch {
      setApiError(
        "Could not connect to the server. Make sure ApplyFlow backend is running on localhost:8080."
      );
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
          aria-label="Back to login"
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
        <h1 className="auth-title">Forgot Password</h1>
        <p className="auth-subtitle">
          Enter your email address to receive a 6-digit verification OTP.
        </p>
      </header>

      <form className="auth-form" onSubmit={handleSubmit} noValidate>
        <div className="form-group">
          <label htmlFor="forgot-email" className="form-label">
            Email Address
          </label>
          <div className={`input-wrap ${fieldError ? "input-wrap--error" : ""}`}>
            <span className="input-icon" aria-hidden="true">
              <svg viewBox="0 0 20 20" fill="none">
                <rect
                  x="2.75"
                  y="4.5"
                  width="14.5"
                  height="11"
                  rx="2"
                  stroke="currentColor"
                  strokeWidth="1.5"
                />
                <path
                  d="M3.5 5.5L10 10.5L16.5 5.5"
                  stroke="currentColor"
                  strokeWidth="1.5"
                  strokeLinecap="round"
                  strokeLinejoin="round"
                />
              </svg>
            </span>
            <input
              id="forgot-email"
              type="email"
              className="form-input"
              placeholder="Enter your email address"
              autoComplete="email"
              value={email}
              onChange={(e) => {
                setEmail(e.target.value);
                if (fieldError) setFieldError("");
              }}
            />
          </div>
          {fieldError && (
            <p className="field-error" role="alert">
              {fieldError}
            </p>
          )}
        </div>

        {apiError && (
          <div className="api-error-box" role="alert">
            <p className="api-error-item">{apiError}</p>
          </div>
        )}

        <button
          type="submit"
          className="btn-signup-gradient"
          disabled={isSubmitting}
        >
          {isSubmitting ? "Sending OTP..." : "Send Verification OTP"}
        </button>
      </form>
    </main>
  );
}
