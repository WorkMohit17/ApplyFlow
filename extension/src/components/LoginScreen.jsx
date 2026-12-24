import { useState } from "react";
import {
  API_ENDPOINTS,
  APP_URL,
  extractAndStoreAccessToken,
  getApiUrl,
  isInputValidationError,
} from "../config/api.js";
import { EMAIL_REGEX } from "../utils/validation.js";

export default function LoginScreen({
  initialEmail = "",
  initialRememberMe = false,
  onBack,
  onCreateAccount,
  onLoginSuccess,
  onForgotPasswordNeedEmail,
  onForgotPasswordOtpSent,
}) {
  const [email, setEmail] = useState(initialEmail);
  const [password, setPassword] = useState("");
  const [rememberMe, setRememberMe] = useState(initialRememberMe);
  const [showPassword, setShowPassword] = useState(false);
  const [fieldErrors, setFieldErrors] = useState({});
  const [apiError, setApiError] = useState("");
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [isSendingForgot, setIsSendingForgot] = useState(false);

  const validate = () => {
    const errors = {};
    if (!EMAIL_REGEX.test(email.trim())) {
      errors.email = "Please enter a valid email address.";
    }
    if (!password) {
      errors.password = "Please enter your password.";
    }
    setFieldErrors(errors);
    return Object.keys(errors).length === 0;
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    setApiError("");
    if (!validate()) return;

    const trimmedEmail = email.trim();
    setIsSubmitting(true);
    try {
      const response = await fetch(getApiUrl(API_ENDPOINTS.AUTH.LOGIN), {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        credentials: "include",
        body: JSON.stringify({ email: trimmedEmail, password }),
      });

      if (response.status === 204) {
        extractAndStoreAccessToken(response, null);
        onLoginSuccess({ email: trimmedEmail, rememberMe });
        return;
      }

      if (response.ok) {
        const contentType = String(
          response.headers.get("content-type") || ""
        ).toLowerCase();
        if (contentType.includes("text/html")) {
          setApiError(
            "Received an HTML page instead of the API response. Check your VITE_API_HOST / ngrok tunnel."
          );
          return;
        }
        const body = await response.json().catch(() => null);
        extractAndStoreAccessToken(response, body);
        onLoginSuccess({ email: trimmedEmail, rememberMe });
        return;
      }

      const body = await response.json().catch(() => null);
      if (isInputValidationError(body)) return;
      const subErrors = body?.error?.subErrors;
      if (Array.isArray(subErrors) && subErrors.length > 0) {
        setApiError(subErrors.join(" "));
      } else {
        setApiError(
          body?.error?.message || "Invalid email or password. Please try again."
        );
      }
    } catch {
      setApiError("Unable to connect right now. Please try again.");
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleForgotPassword = async () => {
    setApiError("");
    const trimmedEmail = email.trim();

    if (!EMAIL_REGEX.test(trimmedEmail)) {
      onForgotPasswordNeedEmail(trimmedEmail);
      return;
    }

    setIsSendingForgot(true);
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
        if (isInputValidationError(body)) return;
        const subErrors = body?.error?.subErrors;
        setApiError(
          Array.isArray(subErrors) && subErrors.length > 0
            ? subErrors.join(" ")
            : body?.error?.message || "Unable to send reset OTP."
        );
        return;
      }

      onForgotPasswordOtpSent({
        email: trimmedEmail,
        otpMeta: body?.data || {
          message: `If an active account exists for ${trimmedEmail}, a verification OTP has been sent.`,
          expiresInSeconds: 300,
          resendAvailableInSeconds: 60,
        },
      });
    } catch {
      setApiError("Unable to connect right now. Please try again.");
    } finally {
      setIsSendingForgot(false);
    }
  };

  return (
    <main className="popup popup--auth">
      <div className="auth-topbar">
        <button
          type="button"
          className="back-btn"
          onClick={onBack}
          aria-label="Back to welcome screen"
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
        <h1 className="auth-title">Welcome Back</h1>
        <p className="auth-subtitle">Sign in to continue with ApplyFlow.</p>
      </header>

      <form className="auth-form" onSubmit={handleSubmit} noValidate>
        <div className="form-group">
          <label htmlFor="login-email" className="form-label">
            Email Address
          </label>
          <div
            className={`input-wrap ${
              fieldErrors.email ? "input-wrap--error" : ""
            }`}
          >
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
              id="login-email"
              type="email"
              className="form-input"
              placeholder="Enter your email address"
              autoComplete="email"
              value={email}
              onChange={(e) => {
                setEmail(e.target.value);
                if (fieldErrors.email) {
                  setFieldErrors((prev) => ({ ...prev, email: "" }));
                }
              }}
            />
          </div>
          {fieldErrors.email && (
            <p className="field-error" role="alert">
              {fieldErrors.email}
            </p>
          )}
        </div>

        <div className="form-group">
          <label htmlFor="login-password" className="form-label">
            Password
          </label>
          <div
            className={`input-wrap ${
              fieldErrors.password ? "input-wrap--error" : ""
            }`}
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
              id="login-password"
              type={showPassword ? "text" : "password"}
              className="form-input"
              placeholder="Enter your password"
              autoComplete="current-password"
              value={password}
              onChange={(e) => {
                setPassword(e.target.value);
                if (fieldErrors.password) {
                  setFieldErrors((prev) => ({ ...prev, password: "" }));
                }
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
          {fieldErrors.password && (
            <p className="field-error" role="alert">
              {fieldErrors.password}
            </p>
          )}
        </div>

        <div className="login-options-row">
          <label className="remember-label">
            <input
              type="checkbox"
              className="remember-checkbox"
              checked={rememberMe}
              onChange={(e) => setRememberMe(e.target.checked)}
            />
            <span>Remember me</span>
          </label>

          <button
            type="button"
            className="inline-link inline-link-btn forgot-link"
            onClick={handleForgotPassword}
            disabled={isSendingForgot}
          >
            {isSendingForgot ? "Sending..." : "Forgot password?"}
          </button>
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
          {isSubmitting ? "Signing In..." : "Sign In"}
        </button>
      </form>

      <p className="auth-signin-prompt">
        Don&apos;t have an account?{" "}
        <button
          type="button"
          className="inline-link inline-link-btn"
          onClick={onCreateAccount}
        >
          Create Account
        </button>
      </p>

      <hr className="auth-divider" />

      <p className="terms-text terms-text--compact">
        By continuing, you agree to our{" "}
        <a
          href={`${APP_URL}/terms`}
          target="_blank"
          rel="noopener noreferrer"
          className="inline-link"
        >
          Terms of Service
        </a>{" "}
        and{" "}
        <a
          href={`${APP_URL}/privacy`}
          target="_blank"
          rel="noopener noreferrer"
          className="inline-link"
        >
          Privacy Policy
        </a>
        .
      </p>
    </main>
  );
}
