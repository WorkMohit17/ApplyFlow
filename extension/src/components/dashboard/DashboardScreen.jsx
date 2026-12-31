import { useCallback, useEffect, useState } from "react";
import { getWalletBalance } from "../../api/billing.js";
import { API_ENDPOINTS, apiFetch, getAuthTokens } from "../../config/api.js";
import { sanitizeUserError } from "../../utils/errorMessages.js";
import MyProfileTab from "./MyProfileTab.jsx";
import SettingsTab from "./SettingsTab.jsx";
import SavedJobsTab from "./SavedJobsTab.jsx";
import CapturedJobsTab from "./CapturedJobsTab.jsx";
import JobDetailsTab from "./JobDetailsTab.jsx";
import ApplicationsTab from "./ApplicationsTab.jsx";
import ApplicationDetailsTab from "./ApplicationDetailsTab.jsx";
import HomeTab from "./HomeTab.jsx";
import PricingTab from "./PricingTab.jsx";
import { scrollDashboardToTop } from "../../utils/scroll.js";

const CAPTURE_STATUS_KEY = "applyflow_capture_status";
const CAPTURED_JOBS_KEY = "applyflow_captured_jobs";

const NAV_ITEMS = [
  { id: "home", label: "Home" },
  { id: "captured", label: "Captured" },
  { id: "saved-jobs", label: "Saved Jobs" },
  { id: "applications", label: "Applications" },
  { id: "profile", label: "My Resume" },
  { id: "buy-credits", label: "Buy Credits" },
  { id: "settings", label: "Settings" },
];

function NavIcon({ id }) {
  switch (id) {
    case "home":
      return (
        <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
          <path
            d="M3.5 9.2L10 3.8L16.5 9.2V16.2C16.5 16.75 16.05 17.2 15.5 17.2H4.5C3.95 17.2 3.5 16.75 3.5 16.2V9.2Z"
            stroke="currentColor"
            strokeWidth="1.6"
            strokeLinejoin="round"
          />
        </svg>
      );
    case "captured":
      return (
        <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
          <path
            d="M4 5.5C4 4.67 4.67 4 5.5 4H14.5C15.33 4 16 4.67 16 5.5V16L10 12.6L4 16V5.5Z"
            stroke="currentColor"
            strokeWidth="1.6"
            strokeLinejoin="round"
          />
        </svg>
      );
    case "saved-jobs":
      return (
        <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
          <rect
            x="3.2"
            y="4.2"
            width="13.6"
            height="11.6"
            rx="2.2"
            stroke="currentColor"
            strokeWidth="1.6"
          />
          <path
            d="M6.8 8.5H13.2M6.8 11.8H11"
            stroke="currentColor"
            strokeWidth="1.6"
            strokeLinecap="round"
          />
        </svg>
      );
    case "applications":
      return (
        <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
          <path
            d="M6 10.2L8.7 12.9L14.2 7.4"
            stroke="currentColor"
            strokeWidth="1.7"
            strokeLinecap="round"
            strokeLinejoin="round"
          />
          <circle
            cx="10"
            cy="10"
            r="7"
            stroke="currentColor"
            strokeWidth="1.6"
          />
        </svg>
      );
    case "profile":
      return (
        <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
          <circle
            cx="10"
            cy="7"
            r="3"
            stroke="currentColor"
            strokeWidth="1.6"
          />
          <path
            d="M4.5 16C5.5 13.6 7.5 12.5 10 12.5C12.5 12.5 14.5 13.6 15.5 16"
            stroke="currentColor"
            strokeWidth="1.6"
            strokeLinecap="round"
          />
        </svg>
      );
    case "buy-credits":
      return (
        <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
          <rect
            x="3"
            y="5"
            width="14"
            height="10"
            rx="2.2"
            stroke="currentColor"
            strokeWidth="1.6"
          />
          <path
            d="M12.5 10H17"
            stroke="currentColor"
            strokeWidth="1.6"
            strokeLinecap="round"
          />
        </svg>
      );
    default:
      return (
        <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
          <circle
            cx="10"
            cy="10"
            r="2.6"
            stroke="currentColor"
            strokeWidth="1.6"
          />
          <path
            d="M10 3.2V5M10 15V16.8M3.2 10H5M15 10H16.8M5.2 5.2L6.5 6.5M13.5 13.5L14.8 14.8M14.8 5.2L13.5 6.5M6.5 13.5L5.2 14.8"
            stroke="currentColor"
            strokeWidth="1.5"
            strokeLinecap="round"
          />
        </svg>
      );
  }
}

export default function DashboardScreen({
  userProfile,
  activeTab,
  onTabChange,
  activeResumeId,
  onSelectResumeId,
  theme = "light",
  onToggleTheme,
  onLogoutSuccess,
  manualCaptureTrigger = null,
}) {
  const [resumes, setResumes] = useState([]);
  const [isLoadingResumes, setIsLoadingResumes] = useState(false);
  const [resumesError, setResumesError] = useState("");
  const [isLoggingOut, setIsLoggingOut] = useState(false);
  const [selectedSavedJob, setSelectedSavedJob] = useState(null);
  const [selectedCapturedJob, setSelectedCapturedJob] = useState(null);
  const [selectedApplicationId, setSelectedApplicationId] = useState(null);
  const [walletBalance, setWalletBalance] = useState(null);
  const [walletStatusCode, setWalletStatusCode] = useState(null);
  const [isSidebarLocked, setIsSidebarLocked] = useState(false);
  const [isProfileRefreshing, setIsProfileRefreshing] = useState(false);
  const [profileRefreshKey, setProfileRefreshKey] = useState(0);
  const [captureNotice, setCaptureNotice] = useState(null);
  const [capturedCount, setCapturedCount] = useState(0);
  const [internalManualTrigger, setInternalManualTrigger] = useState(null);

  useEffect(() => {
    if (manualCaptureTrigger?.token) {
      setInternalManualTrigger(manualCaptureTrigger);
    }
  }, [manualCaptureTrigger]);

  const handleOpenManualCapture = (prefill = null) => {
    setSelectedSavedJob(null);
    setSelectedCapturedJob(null);
    setSelectedApplicationId(null);
    setInternalManualTrigger({
      token: Date.now(),
      pageUrl: prefill?.pageUrl || "",
      pageTitle: prefill?.pageTitle || "",
    });
    scrollDashboardToTop();
    onTabChange("captured");
  };

  useEffect(() => {
    if (typeof chrome === "undefined" || !chrome.storage?.local) return undefined;

    const syncCapturedCount = (rawList) => {
      const list = Array.isArray(rawList) ? rawList : [];
      const count = list.filter(
        (item) =>
          (!userProfile?.id ||
            String(item.userId) === String(userProfile.id)) &&
          !item.savedJobId &&
          item.extractionStatus !== "FAILED" &&
          item.extractionStatus !== "WAITING_FOR_CREDITS"
      ).length;
      setCapturedCount(count);
    };

    chrome.storage.local.get(
      [CAPTURE_STATUS_KEY, CAPTURED_JOBS_KEY],
      (res) => {
        const next = res?.[CAPTURE_STATUS_KEY];
        if (next && next.extractionStatus) {
          setCaptureNotice(next);
        }
        syncCapturedCount(res?.[CAPTURED_JOBS_KEY]);
      }
    );

    const handleStorage = (changes, area) => {
      if (area !== "local") return;
      if (changes[CAPTURE_STATUS_KEY]) {
        const next = changes[CAPTURE_STATUS_KEY].newValue || null;
        setCaptureNotice(next);
      }
      if (changes[CAPTURED_JOBS_KEY]) {
        syncCapturedCount(changes[CAPTURED_JOBS_KEY].newValue);
      }
    };

    chrome.storage.onChanged.addListener(handleStorage);
    return () => chrome.storage.onChanged.removeListener(handleStorage);
  }, [userProfile?.id]);

  const loadWalletBalance = useCallback(async () => {
    if (!userProfile?.id) return null;
    try {
      const data = await getWalletBalance();
      setWalletBalance(data || null);
      setWalletStatusCode(200);
      return data;
    } catch (err) {
      if (err?.status) {
        setWalletStatusCode(err.status);
      }
      return null;
    }
  }, [userProfile?.id]);

  const handleWalletBalanceChange = useCallback((nextBalance) => {
    setWalletBalance(nextBalance);
    setWalletStatusCode(200);
  }, []);

  useEffect(() => {
    loadWalletBalance();
  }, [loadWalletBalance]);

  useEffect(() => {
    const handleWalletUpdated = () => {
      loadWalletBalance();
    };
    window.addEventListener("applyflow:wallet-updated", handleWalletUpdated);
    return () => {
      window.removeEventListener("applyflow:wallet-updated", handleWalletUpdated);
    };
  }, [loadWalletBalance]);

  const loadResumes = useCallback(
    async (selectResumeId = null) => {
      if (!userProfile?.id) return;
      setIsLoadingResumes(true);
      setResumesError("");
      try {
        const response = await apiFetch(
          API_ENDPOINTS.RESUMES.LIST(userProfile.id),
          { method: "GET" }
        );
        const body = await response.json().catch(() => null);
        if (!response.ok) {
          setResumesError(
            sanitizeUserError(
              body?.error?.message,
              "Unable to fetch profiles right now."
            )
          );
          return;
        }

        const rawList = Array.isArray(body?.data) ? body.data : [];
        const list = rawList.filter(
          (r) =>
            r.parsingStatus !== "WAITING_FOR_CREDITS" &&
            r.parsingStatus !== "FAILED"
        );
        setResumes(list);

        if (selectResumeId) {
          const selectedValid = list.some((r) => r.id === selectResumeId);
          if (selectedValid) {
            onSelectResumeId(selectResumeId);
          } else if (list.length > 0) {
            const defaultActive =
              list.find((r) => r.isActiveProfile) || list[0];
            onSelectResumeId(defaultActive?.id || null);
          } else {
            onSelectResumeId(null);
          }
        } else {
          const activeInList = list.some((r) => r.id === activeResumeId);
          if (!activeInList) {
            if (list.length > 0) {
              const defaultActive =
                list.find((r) => r.isActiveProfile) || list[0];
              if (defaultActive?.id) {
                onSelectResumeId(defaultActive.id);
              }
            } else if (activeResumeId) {
              onSelectResumeId(null);
            }
          }
        }
      } catch {
        setResumesError("Unable to connect right now. Please try again.");
      } finally {
        setIsLoadingResumes(false);
      }
    },
    [userProfile?.id, activeResumeId, onSelectResumeId]
  );

  useEffect(() => {
    loadResumes();
  }, [loadResumes]);

  const activeResume =
    resumes.find((r) => r.id === activeResumeId) || resumes[0] || null;

  const handleLogout = async () => {
    setIsLoggingOut(true);
    try {
      const { refreshToken } = await getAuthTokens();
      await apiFetch(
        API_ENDPOINTS.AUTH.LOGOUT,
        {
          method: "POST",
          ...(refreshToken
            ? { body: JSON.stringify({ refreshToken }) }
            : {}),
        },
        false
      );
    } catch {
      // Proceed with local logout even if server is unreachable.
    } finally {
      setIsLoggingOut(false);
      onLogoutSuccess();
    }
  };

  const handleSelectActiveProfile = useCallback(
    (item) => {
      if (!item?.id || item.id === activeResumeId) return;
      onSelectResumeId(item.id);
      setIsProfileRefreshing(true);
      setProfileRefreshKey((k) => k + 1);
      loadWalletBalance();
      window.dispatchEvent(new CustomEvent("applyflow:analytics-updated"));
      window.setTimeout(() => {
        setIsProfileRefreshing(false);
      }, 750);
    },
    [activeResumeId, onSelectResumeId, loadWalletBalance]
  );

  const handleTabClick = (tabId) => {
    if (isSidebarLocked) return;
    setSelectedSavedJob(null);
    setSelectedCapturedJob(null);
    setSelectedApplicationId(null);
    if (tabId === "captured" && captureNotice?.extractionStatus === "COMPLETED") {
      setCaptureNotice(null);
      if (typeof chrome !== "undefined" && chrome.storage?.local) {
        chrome.storage.local.remove([CAPTURE_STATUS_KEY]);
      }
    }
    scrollDashboardToTop();
    onTabChange(tabId);
  };

  const renderContent = () => {
    if (activeTab === "captured") {
      if (selectedCapturedJob) {
        return (
          <JobDetailsTab
            capturedJob={selectedCapturedJob}
            userId={userProfile?.id}
            resumes={resumes}
            activeResume={activeResume}
            onBack={() => setSelectedCapturedJob(null)}
            onSaved={() => {
              setSelectedCapturedJob(null);
            }}
            onDeleted={() => {
              setSelectedCapturedJob((prev) =>
                prev ? { ...prev, savedJobId: null, savedJobStatus: null } : prev
              );
            }}
          />
        );
      }
      return (
        <CapturedJobsTab
          userId={userProfile?.id}
          onViewDetails={(item) => {
            scrollDashboardToTop();
            setSelectedCapturedJob(item);
          }}
          onOpenSavedJobs={() => handleTabClick("saved-jobs")}
          manualTrigger={internalManualTrigger}
        />
      );
    }

    if (activeTab === "saved-jobs") {
      if (selectedSavedJob) {
        return (
          <JobDetailsTab
            savedJob={selectedSavedJob}
            userId={userProfile?.id}
            resumes={resumes}
            activeResume={activeResume}
            onBack={() => {
              scrollDashboardToTop();
              setSelectedSavedJob(null);
            }}
            onDeleted={() => {
              scrollDashboardToTop();
              setSelectedSavedJob(null);
            }}
          />
        );
      }
      return (
        <SavedJobsTab
          userId={userProfile?.id}
          onViewDetails={(job) => {
            scrollDashboardToTop();
            setSelectedSavedJob(job);
          }}
        />
      );
    }

    if (activeTab === "applications") {
      if (selectedApplicationId) {
        return (
          <ApplicationDetailsTab
            applicationId={selectedApplicationId}
            userId={userProfile?.id}
            resumes={resumes}
            onBack={() => {
              scrollDashboardToTop();
              setSelectedApplicationId(null);
            }}
            onDeleted={() => {
              scrollDashboardToTop();
              setSelectedApplicationId(null);
            }}
          />
        );
      }
      return (
        <ApplicationsTab
          userId={userProfile?.id}
          resumes={resumes}
          onViewApplication={(appId) => {
            scrollDashboardToTop();
            setSelectedApplicationId(appId);
          }}
        />
      );
    }

    if (activeTab === "profile") {
      return (
        <MyProfileTab
          resumeId={activeResumeId}
          onGoToSettings={() => handleTabClick("settings")}
        />
      );
    }

    if (activeTab === "settings") {
      return (
        <SettingsTab
          resumes={resumes}
          activeResumeId={activeResumeId}
          isLoading={isLoadingResumes}
          errorMsg={resumesError}
          onSelectProfile={handleSelectActiveProfile}
          onRefresh={loadResumes}
          onUploadLockChange={setIsSidebarLocked}
          theme={theme}
          onToggleTheme={onToggleTheme}
        />
      );
    }

    if (activeTab === "buy-credits") {
      return (
        <PricingTab
          userProfile={userProfile}
          sharedWalletBalance={walletBalance}
          sharedWalletStatusCode={walletStatusCode}
          onWalletBalanceChange={handleWalletBalanceChange}
          onRefreshGlobalWallet={loadWalletBalance}
        />
      );
    }

    return (
      <HomeTab
        userId={userProfile?.id}
        userName={userProfile?.fullName}
        sharedWalletBalance={walletBalance}
        onWalletBalanceChange={handleWalletBalanceChange}
        onOpenBuyCredits={() => handleTabClick("buy-credits")}
        onNavigateTab={handleTabClick}
      />
    );
  };

  const contentViewKey = `${activeTab}:${
    selectedCapturedJob?.captureId || ""
  }:${selectedSavedJob?.id || ""}:${selectedApplicationId || ""}`;

  return (
    <main
      key={profileRefreshKey}
      className={`dashboard-shell ${
        isProfileRefreshing ? "dashboard-shell--refreshing" : ""
      }`}
    >
      {isProfileRefreshing && (
        <div className="extension-refresh-bar" aria-hidden="true" />
      )}
      <aside
        className={`dashboard-sidebar ${
          isSidebarLocked ? "dashboard-sidebar--locked" : ""
        }`}
        aria-label="Dashboard navigation"
      >
        <div className="sidebar-brand">
          <img
            src="assets/logo.png"
            alt="ApplyJobs logo"
            className="sidebar-logo"
            width="24"
            height="24"
          />
          <span className="sidebar-brand-name">ApplyJobs</span>
        </div>

        <nav className="sidebar-nav">
          {NAV_ITEMS.map((item) => (
            <button
              key={item.id}
              type="button"
              disabled={isSidebarLocked}
              className={`sidebar-tab ${
                activeTab === item.id ? "sidebar-tab--active" : ""
              }`}
              onClick={() => handleTabClick(item.id)}
            >
              <span className="sidebar-tab-icon">
                <NavIcon id={item.id} />
              </span>
              <span className="sidebar-tab-label">{item.label}</span>
              {item.id === "captured" && capturedCount > 0 && (
                <span className="sidebar-count-badge">{capturedCount}</span>
              )}
            </button>
          ))}
        </nav>

        <div className="sidebar-footer">
          <button
            type="button"
            className="sidebar-logout"
            onClick={handleLogout}
            disabled={isLoggingOut || isSidebarLocked}
          >
            {isLoggingOut ? "Logging out..." : "Logout"}
          </button>
        </div>
      </aside>

      <section className="dashboard-content">
        {activeTab !== "captured" && captureNotice && (
          <div className="dash-capture-toast" role="status">
            <div className="dash-capture-toast-info">
              <span className="dash-capture-toast-title">
                {captureNotice.pageTitle || "Job Capture"}
              </span>
              <span className="dash-capture-toast-status">
                {captureNotice.extractionStatus === "COMPLETED"
                  ? "Ready to review in Captured"
                  : captureNotice.extractionStatus === "FAILED" ||
                    captureNotice.outOfCredits ||
                    captureNotice.extractionStatus === "WAITING_FOR_CREDITS"
                  ? sanitizeUserError(
                      captureNotice.message,
                      "Unable to capture this job.",
                      "job"
                    )
                  : "Capturing job..."}
              </span>
            </div>
            <div className="dash-capture-toast-actions">
              {captureNotice.extractionStatus === "FAILED" &&
                !captureNotice.outOfCredits && (
                  <button
                    type="button"
                    className="btn-manual-add"
                    onClick={() =>
                      handleOpenManualCapture({
                        pageUrl: captureNotice.pageUrl || "",
                        pageTitle: captureNotice.pageTitle || "",
                      })
                    }
                  >
                    Add Job
                  </button>
                )}
              <button
                type="button"
                className="btn-mini-view-status"
                onClick={() => handleTabClick("captured")}
              >
                View Status
              </button>
              <button
                type="button"
                className="capture-banner-close"
                aria-label="Dismiss capture notice"
                onClick={() => {
                  setCaptureNotice(null);
                  if (typeof chrome !== "undefined" && chrome.storage?.local) {
                    chrome.storage.local.remove([CAPTURE_STATUS_KEY]);
                  }
                }}
              >
                ×
              </button>
            </div>
          </div>
        )}
        <div key={contentViewKey} className="dash-view-transition">
          {renderContent()}
        </div>
      </section>
    </main>
  );
}
