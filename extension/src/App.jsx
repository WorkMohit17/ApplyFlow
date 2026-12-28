import { useEffect, useRef, useState } from "react";
import StepCarousel from "./components/StepCarousel.jsx";
import SignupScreen from "./components/SignupScreen.jsx";
import OtpScreen from "./components/OtpScreen.jsx";
import LoginScreen from "./components/LoginScreen.jsx";
import ForgotPasswordScreen from "./components/ForgotPasswordScreen.jsx";
import ResetPasswordScreen from "./components/ResetPasswordScreen.jsx";
import UploadResumeScreen from "./components/UploadResumeScreen.jsx";
import ResumeStatusScreen from "./components/ResumeStatusScreen.jsx";
import DashboardScreen from "./components/dashboard/DashboardScreen.jsx";
import {
  API_ENDPOINTS,
  apiFetch,
  clearAuthTokens,
  refreshSessionToken,
} from "./config/api.js";
import { loadPopupState, savePopupState } from "./utils/storage.js";

const FIVE_MINUTES_MS = 5 * 60 * 1000;
const SESSION_EXPIRED_KEY = "applyflow_session_expired";

export default function App() {
  const [isHydrated, setIsHydrated] = useState(false);
  const [screen, setScreen] = useState("get-started");
  const [signupData, setSignupData] = useState({
    fullName: "",
    email: "",
    password: "",
  });
  const [otpMeta, setOtpMeta] = useState(null);
  const [forgotEmail, setForgotEmail] = useState("");
  const [resetToken, setResetToken] = useState("");
  const [rememberedEmail, setRememberedEmail] = useState("");
  const [rememberMe, setRememberMe] = useState(false);
  const [userProfile, setUserProfile] = useState(null);
  const [resumeMeta, setResumeMeta] = useState(null);
  const [dashboardTab, setDashboardTab] = useState("home");
  const [activeResumeId, setActiveResumeId] = useState(null);
  const [theme, setTheme] = useState("light");
  const [isSessionExpired, setIsSessionExpired] = useState(false);
  const fetchingUserRef = useRef(false);

  const isDashboardThemeAllowed =
    screen === "dashboard" ||
    screen === "authenticated" ||
    screen === "upload-resume" ||
    screen === "resume-status";

  useEffect(() => {
    document.documentElement.setAttribute(
      "data-theme",
      isDashboardThemeAllowed ? theme : "light"
    );
  }, [theme, isDashboardThemeAllowed]);

  useEffect(() => {
    let active = true;
    loadPopupState().then((saved) => {
      if (!active) return;
      if (saved) {
        if (saved.screen) setScreen(saved.screen);
        if (saved.signupData) {
          setSignupData({
            fullName: saved.signupData.fullName || "",
            email: saved.signupData.email || "",
            password: "",
          });
        }
        if (saved.otpMeta) setOtpMeta(saved.otpMeta);
        if (saved.forgotEmail) setForgotEmail(saved.forgotEmail);
        if (saved.resetToken) setResetToken(saved.resetToken);
        if (saved.rememberedEmail) setRememberedEmail(saved.rememberedEmail);
        if (typeof saved.rememberMe === "boolean") {
          setRememberMe(saved.rememberMe);
        }
        if (saved.userProfile) setUserProfile(saved.userProfile);
        if (saved.resumeMeta) setResumeMeta(saved.resumeMeta);
        if (saved.dashboardTab) setDashboardTab(saved.dashboardTab);
        if (saved.activeResumeId) setActiveResumeId(saved.activeResumeId);
        if (saved.theme === "dark" || saved.theme === "light") {
          setTheme(saved.theme);
        }
      }
      setIsHydrated(true);
    });
    return () => {
      active = false;
    };
  }, []);

  useEffect(() => {
    if (!isHydrated) return;
    savePopupState({
      screen,
      signupData: {
        fullName: signupData.fullName,
        email: signupData.email,
      },
      otpMeta,
      forgotEmail,
      resetToken,
      rememberedEmail,
      rememberMe,
      userProfile,
      resumeMeta,
      dashboardTab,
      activeResumeId,
      theme,
    });
  }, [
    isHydrated,
    screen,
    signupData.fullName,
    signupData.email,
    otpMeta,
    forgotEmail,
    resetToken,
    rememberedEmail,
    rememberMe,
    userProfile,
    resumeMeta,
    dashboardTab,
    activeResumeId,
    theme,
  ]);

  const fetchCurrentUser = async (fallbackEmail = "") => {
    if (fetchingUserRef.current) return;
    fetchingUserRef.current = true;
    try {
      const response = await apiFetch(API_ENDPOINTS.USERS.ME, {
        method: "GET",
      });
      if (response.ok) {
        const body = await response.json().catch(() => null);
        if (body?.data) {
          setUserProfile(body.data);
          return;
        }
      }
    } catch {
      // Keep fallback profile if user endpoint is temporarily unavailable.
    } finally {
      fetchingUserRef.current = false;
    }

    if (fallbackEmail) {
      setUserProfile((prev) => prev || { email: fallbackEmail });
    }
  };

  useEffect(() => {
    const handleExpired = () => {
      setIsSessionExpired(true);
    };
    window.addEventListener("applyflow:session-expired", handleExpired);

    if (typeof chrome !== "undefined" && chrome.storage?.local) {
      chrome.storage.local.get([SESSION_EXPIRED_KEY], (res) => {
        if (res?.[SESSION_EXPIRED_KEY]) {
          setIsSessionExpired(true);
        }
      });

      const handleStorage = (changes, area) => {
        if (area === "local" && changes[SESSION_EXPIRED_KEY]) {
          setIsSessionExpired(Boolean(changes[SESSION_EXPIRED_KEY].newValue));
        }
      };
      chrome.storage.onChanged.addListener(handleStorage);

      return () => {
        window.removeEventListener("applyflow:session-expired", handleExpired);
        chrome.storage.onChanged.removeListener(handleStorage);
      };
    }

    return () => {
      window.removeEventListener("applyflow:session-expired", handleExpired);
    };
  }, []);

  useEffect(() => {
    const isAuthedScreen =
      screen === "dashboard" ||
      screen === "authenticated" ||
      screen === "upload-resume" ||
      screen === "resume-status";

    if (!isHydrated || !isAuthedScreen || isSessionExpired) return undefined;

    const timer = window.setInterval(async () => {
      const ok = await refreshSessionToken();
      if (!ok) {
        setIsSessionExpired(true);
      }
    }, FIVE_MINUTES_MS);

    return () => window.clearInterval(timer);
  }, [isHydrated, screen, isSessionExpired]);

  useEffect(() => {
    if (
      isHydrated &&
      (screen === "authenticated" || screen === "dashboard") &&
      !userProfile?.id
    ) {
      fetchCurrentUser(userProfile?.email || signupData.email || rememberedEmail);
    }
  }, [isHydrated, screen]);

  const handleSignInClick = (event) => {
    event.preventDefault();
    setScreen("login");
  };

  const handleAuthSuccess = async (email = "") => {
    setResetToken("");
    setIsSessionExpired(false);
    if (typeof chrome !== "undefined" && chrome.storage?.local) {
      await chrome.storage.local.remove([SESSION_EXPIRED_KEY]);
    }
    setScreen("authenticated");
    await fetchCurrentUser(email);
  };

  const handleSignupVerified = async (email = "", user = null) => {
    setResetToken("");
    setIsSessionExpired(false);
    if (typeof chrome !== "undefined" && chrome.storage?.local) {
      await chrome.storage.local.remove([SESSION_EXPIRED_KEY]);
    }
    if (user) {
      setUserProfile(user);
    }
    setScreen("upload-resume");
    if (!user?.id) {
      await fetchCurrentUser(email);
    }
  };

  const handleSignOut = () => {
    setIsSessionExpired(false);
    clearAuthTokens();
    if (typeof chrome !== "undefined" && chrome.storage?.local) {
      chrome.storage.local.remove([
        SESSION_EXPIRED_KEY,
        "applyflow_job_comparisons",
      ]);
    }
    try {
      window.localStorage.removeItem("applyflow_job_comparisons");
    } catch {
      // Ignore storage cleanup errors.
    }
    setUserProfile(null);
    setResumeMeta(null);
    setActiveResumeId(null);
    setDashboardTab("home");
    setScreen("login");
  };

  const renderActiveScreen = () => {
    if (!isHydrated) {
      return <main className="popup popup--auth" aria-busy="true" />;
    }

    if (screen === "signup") {
      return (
        <SignupScreen
          initialData={signupData}
          onBack={() => setScreen("get-started")}
          onOtpSent={({ signupData: nextData, otpMeta: meta }) => {
            setSignupData(nextData);
            setOtpMeta(meta);
            setScreen("signup-otp");
          }}
          onSignIn={handleSignInClick}
        />
      );
    }

    if (screen === "signup-otp") {
      return (
        <OtpScreen
          mode="signup"
          email={signupData.email}
          signupData={signupData}
          otpMeta={otpMeta}
          onBack={() => setScreen("signup")}
          onVerified={({ user }) =>
            handleSignupVerified(signupData.email, user)
          }
        />
      );
    }

    if (screen === "upload-resume") {
      return (
        <UploadResumeScreen
          onUploadSuccess={(meta) => {
            setResumeMeta(meta);
            setScreen("resume-status");
          }}
        />
      );
    }

    if (screen === "resume-status") {
      return (
        <ResumeStatusScreen
          resumeMeta={resumeMeta}
          onRetryUpload={() => setScreen("upload-resume")}
          onOpenDashboard={() => {
            if (resumeMeta?.resumeId) {
              setActiveResumeId(resumeMeta.resumeId);
            }
            setDashboardTab("home");
            setScreen("dashboard");
          }}
        />
      );
    }

    if (screen === "dashboard") {
      return (
        <DashboardScreen
          userProfile={userProfile}
          activeTab={dashboardTab}
          onTabChange={setDashboardTab}
          activeResumeId={activeResumeId}
          onSelectResumeId={setActiveResumeId}
          theme={theme}
          onToggleTheme={() =>
            setTheme((prev) => (prev === "dark" ? "light" : "dark"))
          }
          onLogoutSuccess={handleSignOut}
        />
      );
    }

    if (screen === "login") {
      return (
        <LoginScreen
          initialEmail={rememberMe ? rememberedEmail : ""}
          initialRememberMe={rememberMe}
          onBack={() => setScreen("get-started")}
          onCreateAccount={() => setScreen("signup")}
          onLoginSuccess={({ email, rememberMe: nextRemember }) => {
            setRememberMe(nextRemember);
            setRememberedEmail(nextRemember ? email : "");
            handleAuthSuccess(email);
          }}
          onForgotPasswordNeedEmail={(typedEmail) => {
            setForgotEmail(typedEmail);
            setScreen("forgot-email");
          }}
          onForgotPasswordOtpSent={({ email, otpMeta: meta }) => {
            setForgotEmail(email);
            setOtpMeta(meta);
            setScreen("forgot-otp");
          }}
        />
      );
    }

    if (screen === "forgot-email") {
      return (
        <ForgotPasswordScreen
          initialEmail={forgotEmail}
          onBack={() => setScreen("login")}
          onOtpSent={({ email, otpMeta: meta }) => {
            setForgotEmail(email);
            setOtpMeta(meta);
            setScreen("forgot-otp");
          }}
        />
      );
    }

    if (screen === "forgot-otp") {
      return (
        <OtpScreen
          mode="forgot-password"
          email={forgotEmail}
          otpMeta={otpMeta}
          onBack={() => setScreen("login")}
          onVerified={({ resetToken: token }) => {
            setResetToken(token);
            setScreen("reset-password");
          }}
        />
      );
    }

    if (screen === "reset-password") {
      return (
        <ResetPasswordScreen
          resetToken={resetToken}
          onBack={() => setScreen("forgot-otp")}
          onResetSuccess={() => handleAuthSuccess(forgotEmail)}
        />
      );
    }

    if (screen === "authenticated") {
      const displayName =
        userProfile?.fullName ||
        userProfile?.email ||
        signupData.fullName ||
        signupData.email ||
        "there";

      return (
        <main className="popup popup--verified">
          <div className="verified-badge" aria-hidden="true">
            <svg viewBox="0 0 48 48" fill="none">
              <circle cx="24" cy="24" r="24" fill="#ECFDF5" />
              <path
                d="M15.5 24.5L21 30L33 18"
                stroke="#059669"
                strokeWidth="3.2"
                strokeLinecap="round"
                strokeLinejoin="round"
              />
            </svg>
          </div>
          <h1 className="auth-title">You&apos;re Signed In</h1>
          <p className="auth-subtitle">
            Welcome to ApplyJobs, {displayName}! You are ready to save and track
            jobs.
          </p>
          <button
            type="button"
            className="btn-signup-gradient"
            onClick={() => {
              setDashboardTab("home");
              setScreen("dashboard");
            }}
          >
            Open Dashboard
          </button>
          <button
            type="button"
            className="btn-secondary-outline"
            onClick={handleSignOut}
          >
            Sign Out
          </button>
        </main>
      );
    }

    return (
      <main className="popup">
        <header className="popup-header">
          <div className="brand-lockup">
            <img
              src="assets/logo.png"
              alt="ApplyJobs logo"
              className="brand-logo"
              width="28"
              height="28"
            />
            <span className="brand-name">ApplyJobs</span>
          </div>
        </header>

        <section className="hero" aria-labelledby="hero-title">
          <h1 id="hero-title" className="hero-title">
            Welcome to ApplyJobs
          </h1>
          <p className="hero-subtitle">Your job search, organized.</p>
          <p className="hero-description">
            Save jobs from across the web, analyze how well they match your
            resume, and manage all your applications in one place.
          </p>
        </section>

        <StepCarousel />

        <section className="cta-section" aria-labelledby="cta-heading">
          <h2 id="cta-heading" className="cta-title">
            One workspace. Every opportunity.
          </h2>
          <p className="cta-description">
            Stop managing job applications across scattered tabs and
            spreadsheets. Focus on finding the right opportunity.
          </p>

          <button
            type="button"
            className="btn-primary"
            onClick={() => setScreen("signup")}
          >
            <span>Get Started</span>
            <svg
              className="btn-arrow"
              viewBox="0 0 20 20"
              fill="none"
              xmlns="http://www.w3.org/2000/svg"
              aria-hidden="true"
            >
              <path
                d="M4.5 10H15.5M15.5 10L10.75 5.25M15.5 10L10.75 14.75"
                stroke="currentColor"
                strokeWidth="1.8"
                strokeLinecap="round"
                strokeLinejoin="round"
              />
            </svg>
          </button>

          <p className="signin-prompt">
            Already have an account?{" "}
            <a
              href="#sign-in"
              className="signin-link"
              onClick={handleSignInClick}
            >
              Sign in
            </a>
          </p>
        </section>
      </main>
    );
  };

  return (
    <>
      <div className={isSessionExpired ? "app-blurred" : ""}>
        {renderActiveScreen()}
      </div>

      {isSessionExpired && (
        <div
          className="session-expired-backdrop"
          role="dialog"
          aria-modal="true"
          aria-labelledby="session-expired-title"
        >
          <div className="session-expired-card">
            <div className="session-expired-icon" aria-hidden="true">
              <svg viewBox="0 0 24 24" fill="none">
                <circle
                  cx="12"
                  cy="12"
                  r="9"
                  stroke="#EA580C"
                  strokeWidth="2"
                />
                <path
                  d="M12 7V12.5L15.5 14.5"
                  stroke="#EA580C"
                  strokeWidth="2"
                  strokeLinecap="round"
                  strokeLinejoin="round"
                />
              </svg>
            </div>
            <h2 id="session-expired-title" className="session-expired-title">
              Session Expired
            </h2>
            <p className="session-expired-text">
              Your session has expired. Please sign in again to continue.
            </p>
            <button
              type="button"
              className="btn-signup-gradient"
              onClick={handleSignOut}
            >
              Sign In
            </button>
          </div>
        </div>
      )}
    </>
  );
}
