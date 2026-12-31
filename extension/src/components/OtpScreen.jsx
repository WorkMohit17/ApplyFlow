import { useEffect, useRef, useState } from "react";
import {
  API_ENDPOINTS,
  extractAndStoreTokens,
  getApiUrl,
  isInputValidationError,
} from "../config/api.js";

const OTP_LENGTH = 6;

export default function OtpScreen({
  mode = "signup",
  email,
  signupData,
  otpMeta,
  onBack,
  onVerified,
}) {
  const targetEmail = email || signupData?.email || "";
  const isForgotMode = mode === "forgot-password";

  const [digits, setDigits] = useState(Array(OTP_LENGTH).fill(""));
  const [resendTimer, setResendTimer] = useState(
    otpMeta?.resendAvailableInSeconds ?? 60
  );
  const [statusMessage, setStatusMessage] = useState(
    otpMeta?.message || `Verification OTP sent to ${targetEmail}`
  );
  const [apiErrors, setApiErrors] = useState([]);
  const [isVerifying, setIsVerifying] = useState(false);
  const [isResending, setIsResending] = useState(false);
  const [showSpamNotice, setShowSpamNotice] = useState(true);
  const inputRefs = useRef([]);

  useEffect(() => {
    inputRefs.current[0]?.focus();
  }, []);

  useEffect(() => {
    if (resendTimer <= 0) return undefined;
    const timer = window.setInterval(() => {
      setResendTimer((prev) => (prev > 0 ? prev - 1 : 0));
    }, 1000);
    return () => window.clearInterval(timer);
  }, [resendTimer]);

  const handleChange = (index, value) => {
    const numeric = value.replace(/\D/g, "");
    if (!numeric) {
      const updated = [...digits];
      updated[index] = "";
      setDigits(updated);
      return;
    }

    if (numeric.length > 1) {
      const pasted = numeric.slice(0, OTP_LENGTH).split("");
      const updated = Array(OTP_LENGTH).fill("");
      pasted.forEach((char, idx) => {
        updated[idx] = char;
      });
      setDigits(updated);
      const nextFocus = Math.min(pasted.length, OTP_LENGTH - 1);
      inputRefs.current[nextFocus]?.focus();
      return;
    }

    const updated = [...digits];
    updated[index] = numeric;
    setDigits(updated);
    if (index < OTP_LENGTH - 1) {
      inputRefs.current[index + 1]?.focus();
    }
  };

  const handleKeyDown = (index, event) => {
    if (event.key === "Backspace" && !digits[index] && index > 0) {
      inputRefs.current[index - 1]?.focus();
    }
  };

  const handlePaste = (event) => {
    const pasted = event.clipboardData
      .getData("text")
      .replace(/\D/g, "")
      .slice(0, OTP_LENGTH);
    if (!pasted) return;
    event.preventDefault();
    const updated = Array(OTP_LENGTH).fill("");
    pasted.split("").forEach((char, idx) => {
      updated[idx] = char;
    });
    setDigits(updated);
    const nextFocus = Math.min(pasted.length, OTP_LENGTH - 1);
    inputRefs.current[nextFocus]?.focus();
  };

  const handleVerify = async (event) => {
    event.preventDefault();
    setApiErrors([]);

    const otp = digits.join("");
    if (!/^\d{6}$/.test(otp)) {
      setApiErrors(["OTP must be a 6-digit numeric code."]);
      return;
    }

    const verifyEndpoint = isForgotMode
      ? API_ENDPOINTS.AUTH.FORGOT_PASSWORD_VERIFY_OTP
      : API_ENDPOINTS.AUTH.REGISTER_VERIFY_OTP;

    setIsVerifying(true);
    try {
      const response = await fetch(getApiUrl(verifyEndpoint), {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        credentials: "include",
        body: JSON.stringify({
          email: targetEmail,
          otp,
        }),
      });

      if (isForgotMode) {
        const body = await response.json().catch(() => null);
        if (!response.ok) {
          if (isInputValidationError(body)) return;
          const subErrors = body?.error?.subErrors;
          setApiErrors(
            Array.isArray(subErrors) && subErrors.length > 0
              ? subErrors
              : [
                  body?.error?.message ||
                    "Invalid or expired OTP. Please try again.",
                ]
          );
          return;
        }

        const resetToken = body?.data?.resetToken || "";
        onVerified({ resetToken });
        return;
      }

      if (response.status === 204) {
        await extractAndStoreTokens(response, null);
        onVerified({});
        return;
      }

      const body = await response.json().catch(() => null);
      if (response.ok) {
        await extractAndStoreTokens(response, body);
        onVerified({ user: body?.data?.user || null });
        return;
      }

      if (isInputValidationError(body)) return;
      const subErrors = body?.error?.subErrors;
      if (Array.isArray(subErrors) && subErrors.length > 0) {
        setApiErrors(subErrors);
      } else {
        setApiErrors([
          body?.error?.message || "Invalid or expired OTP. Please try again.",
        ]);
      }
    } catch {
      setApiErrors(["Unable to connect right now. Please try again."]);
    } finally {
      setIsVerifying(false);
    }
  };

  const handleResend = async () => {
    if (resendTimer > 0 || isResending) return;
    setApiErrors([]);

    if (!isForgotMode && !signupData?.password) {
      setApiErrors(["Please go back and re-enter your signup details to resend OTP."]);
      return;
    }

    const requestEndpoint = isForgotMode
      ? API_ENDPOINTS.AUTH.FORGOT_PASSWORD_REQUEST_OTP
      : API_ENDPOINTS.AUTH.REGISTER_REQUEST_OTP;

    const payload = isForgotMode ? { email: targetEmail } : signupData;

    setIsResending(true);
    try {
      const response = await fetch(getApiUrl(requestEndpoint), {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        credentials: "include",
        body: JSON.stringify(payload),
      });

      const body = await response.json().catch(() => null);
      if (!response.ok) {
        const subErrors = body?.error?.subErrors;
        setApiErrors(
          Array.isArray(subErrors) && subErrors.length > 0
            ? subErrors
            : [body?.error?.message || "Failed to resend OTP."]
        );
        return;
      }

      setStatusMessage(
        body?.data?.message || `Verification OTP resent to ${targetEmail}`
      );
      setResendTimer(body?.data?.resendAvailableInSeconds ?? 60);
      setDigits(Array(OTP_LENGTH).fill(""));
      setShowSpamNotice(true);
      inputRefs.current[0]?.focus();
    } catch {
      setApiErrors(["Unable to connect right now. Please try again."]);
    } finally {
      setIsResending(false);
    }
  };

  return (
    <main className="popup popup--auth">
      <div className="auth-topbar">
        <button
          type="button"
          className="back-btn"
          onClick={onBack}
          aria-label="Go back"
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

      {showSpamNotice && (
        <div className="otp-top-notice" role="status" aria-live="polite">
          <span className="otp-top-notice-icon" aria-hidden="true">
            📩
          </span>
          <span className="otp-top-notice-text">
            Check both your <strong>Inbox</strong> and{" "}
            <strong>Spam / Junk</strong> folder for the OTP.
          </span>
          <button
            type="button"
            className="otp-top-notice-close"
            onClick={() => setShowSpamNotice(false)}
            aria-label="Dismiss OTP notice"
          >
            ×
          </button>
        </div>
      )}

      <header className="auth-header">
        <h1 className="auth-title">Verify Your Email</h1>
        <p className="auth-subtitle">{statusMessage}</p>
      </header>

      <form className="auth-form" onSubmit={handleVerify} noValidate>
        <div className="otp-grid" onPaste={handlePaste}>
          {digits.map((digit, index) => (
            <input
              key={index}
              ref={(el) => {
                inputRefs.current[index] = el;
              }}
              type="text"
              inputMode="numeric"
              maxLength={1}
              className="otp-box"
              aria-label={`OTP digit ${index + 1}`}
              value={digit}
              onChange={(e) => handleChange(index, e.target.value)}
              onKeyDown={(e) => handleKeyDown(index, e)}
            />
          ))}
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
          disabled={isVerifying}
        >
          {isVerifying
            ? "Verifying..."
            : isForgotMode
            ? "Verify OTP"
            : "Verify & Create Account"}
        </button>
      </form>

      <p className="auth-signin-prompt">
        Didn&apos;t receive the code?{" "}
        {resendTimer > 0 ? (
          <span className="resend-countdown">Resend in {resendTimer}s</span>
        ) : (
          <button
            type="button"
            className="inline-link inline-link-btn"
            onClick={handleResend}
            disabled={isResending}
          >
            {isResending ? "Sending..." : "Resend OTP"}
          </button>
        )}
      </p>
    </main>
  );
}
