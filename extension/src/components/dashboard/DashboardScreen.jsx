import { useCallback, useEffect, useState } from "react";
import { getWalletBalance } from "../../api/billing.js";
import { API_ENDPOINTS, apiFetch, getAuthTokens } from "../../config/api.js";
import { sanitizeUserError } from "../../utils/errorMessages.js";
import MyProfileTab from "./MyProfileTab.jsx";
import SettingsTab from "./SettingsTab.jsx";
import SavedJobsTab from "./SavedJobsTab.jsx";
import JobDetailsTab from "./JobDetailsTab.jsx";
import ApplicationsTab from "./ApplicationsTab.jsx";
import ApplicationDetailsTab from "./ApplicationDetailsTab.jsx";
import HomeTab from "./HomeTab.jsx";
import PricingTab from "./PricingTab.jsx";

const NAV_ITEMS = [
  { id: "home", label: "Home" },
  { id: "saved-jobs", label: "Saved Jobs" },
  { id: "applications", label: "Applications" },
  { id: "profile", label: "My Profile" },
  { id: "buy-credits", label: "Buy Credits" },
  { id: "settings", label: "Settings" },
];

export default function DashboardScreen({
  userProfile,
  activeTab,
  onTabChange,
  activeResumeId,
  onSelectResumeId,
  theme = "light",
  onToggleTheme,
  onLogoutSuccess,
}) {
  const [resumes, setResumes] = useState([]);
  const [isLoadingResumes, setIsLoadingResumes] = useState(false);
  const [resumesError, setResumesError] = useState("");
  const [isLoggingOut, setIsLoggingOut] = useState(false);
  const [selectedSavedJob, setSelectedSavedJob] = useState(null);
  const [selectedApplicationId, setSelectedApplicationId] = useState(null);
  const [walletBalance, setWalletBalance] = useState(null);
  const [walletStatusCode, setWalletStatusCode] = useState(null);
  const [isSidebarLocked, setIsSidebarLocked] = useState(false);
  const [isProfileRefreshing, setIsProfileRefreshing] = useState(false);
  const [profileRefreshKey, setProfileRefreshKey] = useState(0);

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
    setSelectedApplicationId(null);
    onTabChange(tabId);
  };

  const renderContent = () => {
    if (activeTab === "saved-jobs") {
      if (selectedSavedJob) {
        return (
          <JobDetailsTab
            savedJob={selectedSavedJob}
            userId={userProfile?.id}
            resumes={resumes}
            activeResume={activeResume}
            onBack={() => setSelectedSavedJob(null)}
            onDeleted={() => setSelectedSavedJob(null)}
          />
        );
      }
      return (
        <SavedJobsTab
          userId={userProfile?.id}
          onViewDetails={(job) => setSelectedSavedJob(job)}
        />
      );
    }

    if (activeTab === "applications") {
      if (selectedApplicationId) {
        return (
          <ApplicationDetailsTab
            applicationId={selectedApplicationId}
            userId={userProfile?.id}
            onBack={() => setSelectedApplicationId(null)}
            onDeleted={() => setSelectedApplicationId(null)}
          />
        );
      }
      return (
        <ApplicationsTab
          userId={userProfile?.id}
          onViewApplication={(appId) => setSelectedApplicationId(appId)}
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
      />
    );
  };

  const contentViewKey = `${activeTab}:${
    selectedSavedJob?.id || ""
  }:${selectedApplicationId || ""}`;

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
              <span>{item.label}</span>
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
        <div key={contentViewKey} className="dash-view-transition">
          {renderContent()}
        </div>
      </section>
    </main>
  );
}
