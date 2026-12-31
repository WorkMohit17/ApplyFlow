import { useCallback, useEffect, useState } from "react";
import { API_ENDPOINTS, apiFetch } from "../../config/api.js";
import { sanitizeUserError } from "../../utils/errorMessages.js";

const CAPTURE_STATUS_KEY = "applyflow_capture_status";

function formatRelativeTime(dateStr) {
  if (!dateStr) return "";
  const date = new Date(dateStr);
  if (Number.isNaN(date.getTime())) return "";
  return date.toLocaleString("en-US", {
    month: "short",
    day: "numeric",
    hour: "numeric",
    minute: "2-digit",
  });
}

function formatActivityType(type) {
  if (!type) return "Activity";
  return type
    .replace(/_/g, " ")
    .toLowerCase()
    .replace(/\b\w/g, (c) => c.toUpperCase());
}

export default function HomeTab({
  userId,
  userName,
  sharedWalletBalance = null,
  onWalletBalanceChange,
  onOpenBuyCredits,
  onNavigateTab,
}) {
  const [dashboard, setDashboard] = useState(null);
  const [walletBalance, setWalletBalance] = useState(sharedWalletBalance);
  const [isLoading, setIsLoading] = useState(true);
  const [errorMsg, setErrorMsg] = useState("");

  const [companyQuery, setCompanyQuery] = useState("");
  const [searchedCompanies, setSearchedCompanies] = useState(null);

  const [locationQuery, setLocationQuery] = useState("");
  const [searchedLocations, setSearchedLocations] = useState(null);

  const [showAllActivities, setShowAllActivities] = useState(false);
  const [allActivities, setAllActivities] = useState([]);
  const [isLoadingActivities, setIsLoadingActivities] = useState(false);
  const [isRefreshing, setIsRefreshing] = useState(false);

  useEffect(() => {
    if (sharedWalletBalance) {
      setWalletBalance(sharedWalletBalance);
    }
  }, [sharedWalletBalance]);

  const loadDashboardData = useCallback(
    async ({ silent = false } = {}) => {
      if (!userId) return;
      if (!silent) {
        setIsLoading(true);
      } else {
        setIsRefreshing(true);
      }
      setErrorMsg("");

      try {
        const [dashRes, walletRes] = await Promise.all([
          apiFetch(API_ENDPOINTS.ANALYTICS.DASHBOARD(userId), { method: "GET" }),
          apiFetch(API_ENDPOINTS.BILLING.BALANCE, { method: "GET" }),
        ]);
        const dashBody = await dashRes.json().catch(() => null);
        const walletBody = await walletRes.json().catch(() => null);

        if (!dashRes.ok) {
          setErrorMsg(
            sanitizeUserError(
              dashBody?.error?.message,
              "Unable to load analytics dashboard."
            )
          );
          return;
        }

        const dashData = dashBody?.data || {};
        setDashboard(dashData);
        setAllActivities([]);

        if (walletRes.ok && walletBody?.data) {
          setWalletBalance(walletBody.data);
          onWalletBalanceChange?.(walletBody.data);
        }
      } catch {
        setErrorMsg("Unable to connect right now. Please try again.");
      } finally {
        setIsLoading(false);
        setIsRefreshing(false);
      }
    },
    [userId, onWalletBalanceChange]
  );

  useEffect(() => {
    loadDashboardData();
  }, [loadDashboardData]);

  useEffect(() => {
    const handleAnalyticsUpdated = () => {
      loadDashboardData({ silent: true });
    };
    const handleFocusOrVisible = () => {
      if (document.visibilityState === "hidden") return;
      loadDashboardData({ silent: true });
    };

    window.addEventListener("applyflow:analytics-updated", handleAnalyticsUpdated);
    window.addEventListener("focus", handleFocusOrVisible);
    document.addEventListener("visibilitychange", handleFocusOrVisible);

    let storageListener = null;
    if (typeof chrome !== "undefined" && chrome.storage?.onChanged) {
      storageListener = (changes, area) => {
        if (area === "local" && changes[CAPTURE_STATUS_KEY]) {
          const next = changes[CAPTURE_STATUS_KEY].newValue;
          if (next?.extractionStatus === "COMPLETED") {
            loadDashboardData({ silent: true });
          }
        }
      };
      chrome.storage.onChanged.addListener(storageListener);
    }

    return () => {
      window.removeEventListener(
        "applyflow:analytics-updated",
        handleAnalyticsUpdated
      );
      window.removeEventListener("focus", handleFocusOrVisible);
      document.removeEventListener("visibilitychange", handleFocusOrVisible);
      if (storageListener && chrome.storage?.onChanged) {
        chrome.storage.onChanged.removeListener(storageListener);
      }
    };
  }, [loadDashboardData]);

  useEffect(() => {
    const trimmed = companyQuery.trim();
    if (!trimmed) {
      setSearchedCompanies(null);
      return undefined;
    }

    let cancelled = false;
    const timer = window.setTimeout(async () => {
      try {
        const res = await apiFetch(
          API_ENDPOINTS.ANALYTICS.COMPANIES({ search: trimmed, page: 0, size: 10 }),
          { method: "GET" }
        );
        const body = await res.json().catch(() => null);
        if (!cancelled && res.ok) {
          setSearchedCompanies(
            Array.isArray(body?.data?.content) ? body.data.content : []
          );
        }
      } catch {
        // Keep existing list on transient search error.
      }
    }, 280);

    return () => {
      cancelled = true;
      window.clearTimeout(timer);
    };
  }, [companyQuery]);

  useEffect(() => {
    const trimmed = locationQuery.trim();
    if (!trimmed) {
      setSearchedLocations(null);
      return undefined;
    }

    let cancelled = false;
    const timer = window.setTimeout(async () => {
      try {
        const res = await apiFetch(
          API_ENDPOINTS.ANALYTICS.LOCATIONS({ search: trimmed, page: 0, size: 10 }),
          { method: "GET" }
        );
        const body = await res.json().catch(() => null);
        if (!cancelled && res.ok) {
          setSearchedLocations(
            Array.isArray(body?.data?.content) ? body.data.content : []
          );
        }
      } catch {
        // Keep existing list on transient search error.
      }
    }, 280);

    return () => {
      cancelled = true;
      window.clearTimeout(timer);
    };
  }, [locationQuery]);

  const handleToggleAllActivities = async () => {
    if (showAllActivities) {
      setShowAllActivities(false);
      return;
    }
    setShowAllActivities(true);
    if (allActivities.length > 0 || !userId) return;

    setIsLoadingActivities(true);
    try {
      const res = await apiFetch(
        API_ENDPOINTS.ANALYTICS.ACTIVITIES({ userId, page: 0, size: 20 }),
        { method: "GET" }
      );
      const body = await res.json().catch(() => null);
      if (res.ok && Array.isArray(body?.data?.content)) {
        setAllActivities(body.data.content);
      }
    } catch {
      // Fallback to recentActivities.
    } finally {
      setIsLoadingActivities(false);
    }
  };

  if (isLoading) {
    return (
      <div className="dash-empty">
        <div className="status-spinner status-spinner--sm" aria-hidden="true" />
        <p className="dash-empty-sub">Loading your dashboard...</p>
      </div>
    );
  }

  if (errorMsg) {
    return (
      <div className="home-panel">
        <div className="api-error-box" role="alert">
          <p className="api-error-item">{errorMsg}</p>
        </div>
      </div>
    );
  }

  const companies = searchedCompanies ?? dashboard?.topCompanies ?? [];
  const locations = searchedLocations ?? dashboard?.topLocations ?? [];
  const requestedSkills = dashboard?.topRequestedSkills || [];
  const missingSkills = dashboard?.topMissingSkills || [];
  const recentActivities = dashboard?.recentActivities || [];
  const displayedActivities = showAllActivities
    ? allActivities.length > 0
      ? allActivities
      : recentActivities
    : recentActivities.slice(0, 6);

  return (
    <div className="home-panel">
      <section className="home-welcome-card">
        <div className="home-welcome-top">
          <div className="home-welcome-copy">
            <h2 className="dash-page-title">
              {userName
                ? `Welcome, ${userName.split(" ")[0]}`
                : "Welcome to ApplyJobs"}
            </h2>
            <p className="dash-page-sub">
              Explore top hiring companies, locations, and requested skills from
              your saved jobs.
            </p>
          </div>

          <div className="home-head-actions">
            <button
              type="button"
              className="btn-view-resume"
              onClick={() => loadDashboardData({ silent: true })}
              disabled={isRefreshing}
            >
              {isRefreshing ? "Refreshing..." : "Refresh"}
            </button>

            <button
              type="button"
              className="wallet-pill"
              onClick={onOpenBuyCredits}
              title="View wallet & buy credits"
            >
              <span className="wallet-pill-icon" aria-hidden="true">
                <svg viewBox="0 0 20 20" fill="none">
                  <rect
                    x="2.5"
                    y="4.5"
                    width="15"
                    height="11"
                    rx="2.5"
                    stroke="currentColor"
                    strokeWidth="1.6"
                  />
                  <path
                    d="M13 10H17.5"
                    stroke="currentColor"
                    strokeWidth="1.6"
                    strokeLinecap="round"
                  />
                  <circle cx="14" cy="10" r="1" fill="currentColor" />
                </svg>
              </span>
              <span className="wallet-pill-label">Wallet</span>
              <span className="wallet-pill-amount">
                {walletBalance?.totalAvailableCredits ?? 0}
              </span>
            </button>
          </div>
        </div>

        <div className="home-official-bar">
          <span className="home-official-note">
            Manage guides, updates, and resources on our web portal
          </span>
          <a
            href="https://applyflow-site.vercel.app/"
            target="_blank"
            rel="noopener noreferrer"
            className="btn-official-site"
          >
            <span>Visit Official Site</span>
            <span aria-hidden="true">↗</span>
          </a>
        </div>
      </section>

      <section className="home-workflow-grid" aria-label="Quick workflow guide">
        <button
          type="button"
          className="home-workflow-step home-workflow-step--blue"
          onClick={() => onNavigateTab?.("captured")}
        >
          <span className="home-step-num">1</span>
          <span className="home-step-copy">
            <strong>Capture</strong>
            <span>Right-click any job page → Save to ApplyJobs</span>
          </span>
        </button>

        <button
          type="button"
          className="home-workflow-step home-workflow-step--green"
          onClick={() => onNavigateTab?.("saved-jobs")}
        >
          <span className="home-step-num">2</span>
          <span className="home-step-copy">
            <strong>Save &amp; Compare</strong>
            <span>Check resume fit &amp; mark Ready to Apply</span>
          </span>
        </button>

        <button
          type="button"
          className="home-workflow-step home-workflow-step--amber"
          onClick={() => onNavigateTab?.("applications")}
        >
          <span className="home-step-num">3</span>
          <span className="home-step-copy">
            <strong>Track Progress</strong>
            <span>Update status &amp; tailored resumes</span>
          </span>
        </button>
      </section>

      <div className="home-two-col">
        <section className="analytics-card">
          <div className="analytics-card-head">
            <h3 className="analytics-card-title">Top Companies</h3>
            <input
              type="search"
              className="analytics-search"
              placeholder="Search..."
              aria-label="Search companies"
              value={companyQuery}
              onChange={(e) => setCompanyQuery(e.target.value)}
            />
          </div>
          {companies.length === 0 ? (
            <p className="analytics-empty">No companies found.</p>
          ) : (
            <div className="analytics-list">
              {companies.map((c) => (
                <div key={c.id || c.companyName} className="analytics-row">
                  <span className="analytics-row-name">{c.companyName}</span>
                  <span className="analytics-row-meta">
                    {c.jobCount} jobs • {c.appliedCount} applied
                  </span>
                </div>
              ))}
            </div>
          )}
        </section>

        <section className="analytics-card">
          <div className="analytics-card-head">
            <h3 className="analytics-card-title">Top Locations</h3>
            <input
              type="search"
              className="analytics-search"
              placeholder="Search..."
              aria-label="Search locations"
              value={locationQuery}
              onChange={(e) => setLocationQuery(e.target.value)}
            />
          </div>
          {locations.length === 0 ? (
            <p className="analytics-empty">No locations found.</p>
          ) : (
            <div className="analytics-list">
              {locations.map((loc) => (
                <div key={loc.id || loc.location} className="analytics-row">
                  <span className="analytics-row-name">{loc.location}</span>
                  <span className="analytics-row-meta">{loc.jobCount} jobs</span>
                </div>
              ))}
            </div>
          )}
        </section>
      </div>

      {(requestedSkills.length > 0 || missingSkills.length > 0) && (
        <section className="analytics-card">
          <h3 className="analytics-card-title">Top Requested Skills</h3>
          <div className="analytics-skills-wrap">
            {requestedSkills.map((skill) => (
              <span
                key={skill.id || skill.normalizedSkill}
                className="analytics-skill-pill"
              >
                {skill.skillName}
                <span className="analytics-skill-count">
                  {skill.requestCount}
                </span>
              </span>
            ))}
          </div>

          {missingSkills.length > 0 && (
            <>
              <h3 className="analytics-card-title analytics-card-title--mt">
                Top Missing Skills
              </h3>
              <div className="analytics-skills-wrap">
                {missingSkills.map((skill, idx) => (
                  <span
                    key={skill.id || idx}
                    className="analytics-skill-pill analytics-skill-pill--missing"
                  >
                    {skill.skillName || skill.name}
                  </span>
                ))}
              </div>
            </>
          )}
        </section>
      )}

      <section className="analytics-card">
        <div className="analytics-card-head">
          <h3 className="analytics-card-title">Recent Activity</h3>
          {recentActivities.length > 0 && (
            <button
              type="button"
              className="inline-link inline-link-btn analytics-toggle-btn"
              onClick={handleToggleAllActivities}
              disabled={isLoadingActivities}
            >
              {isLoadingActivities
                ? "Loading..."
                : showAllActivities
                ? "Show Less"
                : "View All"}
            </button>
          )}
        </div>

        {displayedActivities.length === 0 ? (
          <p className="analytics-empty">No recent activity yet.</p>
        ) : (
          <div className="activity-feed">
            {displayedActivities.map((act) => (
              <div key={act.id} className="activity-item">
                <div className="activity-dot" aria-hidden="true" />
                <div className="activity-body">
                  <div className="activity-top">
                    <span className="activity-title">
                      {act.title}
                      {act.companyName ? ` • ${act.companyName}` : ""}
                    </span>
                    <span className="activity-time">
                      {formatRelativeTime(act.occurredAt)}
                    </span>
                  </div>
                  <p className="activity-desc">{act.description}</p>
                  <span className="activity-badge">
                    {formatActivityType(act.activityType)}
                  </span>
                </div>
              </div>
            ))}
          </div>
        )}
      </section>
    </div>
  );
}
