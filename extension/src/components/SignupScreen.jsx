import { useState } from "react";
import {
  API_ENDPOINTS,
  APP_URL,
  getApiUrl,
  isInputValidationError,
} from "../config/api.js";
import {
  EMAIL_REGEX,
  STRONG_PASSWORD_MESSAGE,
  STRONG_PASSWORD_REGEX,
} from "../utils/validation.js";

export default function SignupScreen({
  initialData,
  onBack,
  onOtpSent,
  onSignIn,
}) {
  const [fullName, setFullName] = useState(initialData?.fullName || "");
  const [email, setEmail] = useState(initialData?.email || "");
  const [password, setPassword] = useState(initialData?.password || "");
  const [showPassword, setShowPassword] = useState(false);
  const [fieldErrors, setFieldErrors] = useState({});
  const [apiErrors, setApiErrors] = useState([]);
  const [isSubmitting, setIsSubmitting] = useState(false);

  const validate = () => {
    const errors = {};
    const trimmedName = fullName.trim();
    const trimmedEmail = email.trim();

    if (trimmedName.length < 2 || trimmedName.length > 100) {
      errors.fullName = "Full name must be between 2 and 100 characters.";
    }

    if (!EMAIL_REGEX.test(trimmedEmail)) {
      errors.email = "Please enter a valid email address.";
    }

    if (!STRONG_PASSWORD_REGEX.test(password)) {
      errors.password = STRONG_PASSWORD_MESSAGE;
    }

    setFieldErrors(errors);
    return Object.keys(errors).length === 0;
  };

  const handleSubmit = async (event) => {
    event.preventDefault();
    setApiErrors([]);

    if (!validate()) return;

    const payload = {
      fullName: fullName.trim(),
      email: email.trim(),
      password,
    };

    setIsSubmitting(true);
    try {
      const response = await fetch(
        getApiUrl(API_ENDPOINTS.AUTH.REGISTER_REQUEST_OTP),
        {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
        },
        credentials: "include",
        body: JSON.stringify(payload),
      });

      const body = await response.json().catch(() => null);

      if (!response.ok) {
        if (isInputValidationError(body)) return;
        const subErrors = body?.error?.subErrors;
        if (Array.isArray(subErrors) && subErrors.length > 0) {
          setApiErrors(subErrors);
        } else {
          setApiErrors([
            body?.error?.message || "Unable to complete signup. Please try again.",
          ]);
        }
        return;
      }

      onOtpSent({
        signupData: payload,
        otpMeta: body?.data || {
          message: `Verification OTP sent to ${payload.email}`,
          expiresInSeconds: 300,
          resendAvailableInSeconds: 60,
        },
      });
    } catch {
      setApiErrors([
        "Could not connect to the server. Make sure ApplyFlow backend is running on localhost:8080.",
      ]);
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
        <h1 className="auth-title">Create Your Account</h1>
        <p className="auth-subtitle">Get started with ApplyFlow for free</p>
      </header>

      <form className="auth-form" onSubmit={handleSubmit} noValidate>
        <div className="form-group">
          <label htmlFor="signup-fullname" className="form-label">
            Full Name
          </label>
          <div
            className={`input-wrap ${
              fieldErrors.fullName ? "input-wrap--error" : ""
            }`}
          >
            <span className="input-icon" aria-hidden="true">
              <svg viewBox="0 0 20 20" fill="none">
                <circle
                  cx="10"
                  cy="6.75"
                  r="3.25"
                  stroke="currentColor"
                  strokeWidth="1.5"
                />
                <path
                  d="M4.25 16.25C4.85 13.5 7.15 12 10 12C12.85 12 15.15 13.5 15.75 16.25"
                  stroke="currentColor"
                  strokeWidth="1.5"
                  strokeLinecap="round"
                />
              </svg>
            </span>
            <input
              id="signup-fullname"
              type="text"
              className="form-input"
              placeholder="Your full name"
              autoComplete="name"
              value={fullName}
              onChange={(e) => {
                setFullName(e.target.value);
                if (fieldErrors.fullName) {
                  setFieldErrors((prev) => ({ ...prev, fullName: "" }));
                }
              }}
            />
          </div>
          {fieldErrors.fullName && (
            <p className="field-error" role="alert">
              {fieldErrors.fullName}
            </p>
          )}
        </div>

        <div className="form-group">
          <label htmlFor="signup-email" className="form-label">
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
              id="signup-email"
              type="email"
              className="form-input"
              placeholder="you@example.com"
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
          <label htmlFor="signup-password" className="form-label">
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
              id="signup-password"
              type={showPassword ? "text" : "password"}
              className="form-input"
              placeholder="Create a strong password"
              autoComplete="new-password"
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
          {isSubmitting ? "Sending OTP..." : "Sign Up"}
        </button>
      </form>

      <p className="terms-text">
        By signing up, you agree to our{" "}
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

      <p className="auth-signin-prompt">
        Already have an account?{" "}
        <a href="#sign-in" className="inline-link" onClick={onSignIn}>
          Sign In
        </a>
      </p>
    </main>
  );
}
