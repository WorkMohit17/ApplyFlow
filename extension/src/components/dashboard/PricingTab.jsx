import { useEffect, useState } from "react";
import { API_ENDPOINTS, APP_URL, apiFetch } from "../../config/api.js";

function formatPrice(price, currency) {
  if (!price || Number(price) === 0) return "Free";
  if (currency === "INR") return `₹${Number(price).toLocaleString("en-IN")}`;
  return `${Number(price).toLocaleString("en-US")} ${currency || ""}`.trim();
}

function formatDate(dateStr) {
  if (!dateStr) return "";
  const d = new Date(dateStr);
  if (Number.isNaN(d.getTime())) return "";
  return d.toLocaleDateString("en-US", {
    month: "short",
    day: "numeric",
    hour: "numeric",
    minute: "2-digit",
  });
}

function formatEntryType(entryType) {
  const map = {
    CAPTURE: "Used",
    RESERVE: "Reserved",
    RELEASE: "Refunded",
    MONTHLY_FREE_GRANT: "Monthly Grant",
    PURCHASE: "Purchased",
  };
  return map[entryType] || entryType;
}

export default function PricingTab({ userId }) {
  const [balance, setBalance] = useState(null);
  const [packages, setPackages] = useState([]);
  const [transactions, setTransactions] = useState([]);
  const [isLoading, setIsLoading] = useState(true);

  useEffect(() => {
    if (!userId) return undefined;

    let cancelled = false;
    setIsLoading(true);

    Promise.all([
      apiFetch(API_ENDPOINTS.BILLING.BALANCE(userId), { method: "GET" }),
      apiFetch(API_ENDPOINTS.BILLING.PACKAGES, { method: "GET" }),
      apiFetch(
        API_ENDPOINTS.BILLING.TRANSACTIONS({ userId, page: 0, size: 20 }),
        { method: "GET" }
      ),
    ])
      .then(async ([balRes, pkgRes, txRes]) => {
        const balBody = await balRes.json().catch(() => null);
        const pkgBody = await pkgRes.json().catch(() => null);
        const txBody = await txRes.json().catch(() => null);
        if (cancelled) return;

        if (balRes.ok && balBody?.data) {
          setBalance(balBody.data);
        }
        if (pkgRes.ok && Array.isArray(pkgBody?.data)) {
          const activeSorted = pkgBody.data
            .filter((p) => p.active !== false)
            .sort((a, b) => (a.displayOrder ?? 0) - (b.displayOrder ?? 0));
          setPackages(activeSorted);
        }
        if (txRes.ok && Array.isArray(txBody?.data?.content)) {
          setTransactions(txBody.data.content);
        }
      })
      .finally(() => {
        if (!cancelled) setIsLoading(false);
      });

    return () => {
      cancelled = true;
    };
  }, [userId]);

  const handleSelectPlan = (pkg) => {
    const url = `${APP_URL}/pricing?package=${encodeURIComponent(pkg.code)}`;
    if (typeof chrome !== "undefined" && chrome.tabs?.create) {
      chrome.tabs.create({ url });
    } else {
      window.open(url, "_blank", "noopener,noreferrer");
    }
  };

  if (isLoading) {
    return (
      <div className="dash-empty">
        <div className="status-spinner status-spinner--sm" aria-hidden="true" />
        <p className="dash-empty-sub">Loading wallet &amp; plans...</p>
      </div>
    );
  }

  return (
    <div className="pricing-panel">
      <div className="settings-head">
        <div>
          <h2 className="dash-page-title">Buy Credits</h2>
          <p className="dash-page-sub">
            Manage your credit balance, view plans, and track usage.
          </p>
        </div>
      </div>

      {/* Big Balance Table */}
      <div className="wallet-table-card">
        <table className="wallet-big-table">
          <thead>
            <tr>
              <th>Total Available Credits</th>
              <th>Monthly Free Credits</th>
              <th>Purchased Credits</th>
            </tr>
          </thead>
          <tbody>
            <tr>
              <td className="wallet-big-val wallet-big-val--primary">
                {balance?.totalAvailableCredits ?? 0}
              </td>
              <td className="wallet-big-val">
                {balance?.monthlyFreeCredits ?? 0}
              </td>
              <td className="wallet-big-val">
                {balance?.purchasedCredits ?? 0}
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      {/* Available Plans */}
      {packages.length > 0 && (
        <section className="pricing-section">
          <h3 className="resume-section-title">Available Plans</h3>
          <div className="plans-grid">
            {packages.map((pkg) => {
              const isFree = !pkg.price || Number(pkg.price) === 0;
              return (
                <article
                  key={pkg.id}
                  className={`plan-card ${
                    pkg.popular ? "plan-card--popular" : ""
                  }`}
                >
                  {pkg.popular && (
                    <span className="plan-popular-badge">Most Popular</span>
                  )}
                  <h4 className="plan-name">{pkg.name}</h4>
                  <div className="plan-price">
                    {formatPrice(pkg.price, pkg.currency)}
                  </div>
                  <div className="plan-credits">
                    {Number(pkg.totalCredits).toLocaleString()} Credits
                  </div>
                  <p className="plan-desc">{pkg.description}</p>
                  <button
                    type="button"
                    className={
                      pkg.popular
                        ? "btn-signup-gradient plan-btn"
                        : isFree
                        ? "btn-plan-free"
                        : "btn-view-details plan-btn"
                    }
                    disabled={isFree}
                    onClick={() => !isFree && handleSelectPlan(pkg)}
                  >
                    {isFree ? "Included Monthly" : "Buy Now"}
                  </button>
                </article>
              );
            })}
          </div>
        </section>
      )}

      {/* Useful Transactions Table */}
      <section className="pricing-section">
        <h3 className="resume-section-title">Credit Transactions</h3>
        {transactions.length === 0 ? (
          <p className="analytics-empty">No transactions yet.</p>
        ) : (
          <div className="tx-table-wrap">
            <table className="tx-table">
              <thead>
                <tr>
                  <th>Date</th>
                  <th>Activity</th>
                  <th>Type</th>
                  <th className="tx-col-right">Credits</th>
                </tr>
              </thead>
              <tbody>
                {transactions.map((tx) => {
                  const isPositive = tx.amount > 0;
                  return (
                    <tr key={tx.id}>
                      <td className="tx-date">{formatDate(tx.createdAt)}</td>
                      <td className="tx-desc">{tx.description}</td>
                      <td>
                        <span
                          className={`tx-type-pill tx-type-pill--${(
                            tx.entryType || ""
                          ).toLowerCase()}`}
                        >
                          {formatEntryType(tx.entryType)}
                        </span>
                      </td>
                      <td
                        className={`tx-amount ${
                          isPositive
                            ? "tx-amount--pos"
                            : "tx-amount--neg"
                        }`}
                      >
                        {isPositive ? `+${tx.amount}` : tx.amount}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </div>
  );
}
