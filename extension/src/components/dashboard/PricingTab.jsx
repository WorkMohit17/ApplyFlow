import { useCallback, useEffect, useRef, useState } from "react";
import {
  BillingApiError,
  cancelPaymentOrder,
  createPaymentOrder,
  emitWalletUpdated,
  getPackages,
  getPaymentOrders,
  getWalletBalance,
  syncPaymentOrder,
} from "../../api/billing.js";
import {
  PACKAGE_TIER,
  PAYMENT_ORDER_STATUS,
  STARTER_PLAN_INFO,
  WALLET_STATUS,
} from "../../types/billing.js";
import {
  clearPendingCheckoutOrder,
  isOrderPendingStatus,
  loadPendingCheckoutOrder,
  openHostedRazorpayCheckout,
  savePendingCheckoutOrder,
  startOrderPolling,
} from "../../utils/checkout.js";
import { sanitizeUserError } from "../../utils/errorMessages.js";

const PAGE_SIZE = 10;

function formatPrice(price, currency) {
  if (!price || Number(price) <= 0) return "Free";
  if (currency === "INR") return `₹${Number(price).toLocaleString("en-IN")}`;
  return `${Number(price).toLocaleString("en-US")} ${currency || ""}`.trim();
}

function formatDate(dateStr) {
  if (!dateStr) return "—";
  const d = new Date(dateStr);
  if (Number.isNaN(d.getTime())) return "—";
  return d.toLocaleDateString("en-US", {
    month: "short",
    day: "numeric",
    hour: "numeric",
    minute: "2-digit",
  });
}

function formatOrderStatus(status) {
  const map = {
    INITIATED: "Initiated",
    PENDING: "Pending",
    SUCCESS: "Success",
    CANCELED: "Canceled",
    FAILED: "Failed",
  };
  return map[status] || status || "Unknown";
}

export default function PricingTab({
  userProfile = null,
  sharedWalletBalance = null,
  sharedWalletStatusCode = null,
  onWalletBalanceChange,
  onRefreshGlobalWallet,
}) {
  const [balance, setBalance] = useState(sharedWalletBalance);
  const [balanceLoading, setBalanceLoading] = useState(!sharedWalletBalance);
  const [balanceStatusCode, setBalanceStatusCode] = useState(
    sharedWalletStatusCode
  );
  const [balanceError, setBalanceError] = useState("");

  const [packages, setPackages] = useState([]);
  const [packagesLoading, setPackagesLoading] = useState(true);
  const [packagesError, setPackagesError] = useState("");

  const [ordersPageData, setOrdersPageData] = useState({
    content: [],
    page: 0,
    size: PAGE_SIZE,
    totalElements: 0,
    totalPages: 0,
    last: true,
  });
  const [ordersPage, setOrdersPage] = useState(0);
  const [ordersLoading, setOrdersLoading] = useState(true);
  const [ordersError, setOrdersError] = useState("");

  const [purchasingPackageCode, setPurchasingPackageCode] = useState("");
  const [actionOrderId, setActionOrderId] = useState(null);
  const [banner, setBanner] = useState(null);

  const pollingRef = useRef(null);
  const mountedRef = useRef(true);
  const onWalletBalanceChangeRef = useRef(onWalletBalanceChange);

  useEffect(() => {
    onWalletBalanceChangeRef.current = onWalletBalanceChange;
  }, [onWalletBalanceChange]);

  useEffect(() => {
    if (sharedWalletBalance) {
      setBalance(sharedWalletBalance);
      setBalanceStatusCode(200);
      setBalanceLoading(false);
    }
  }, [sharedWalletBalance]);

  const fetchBalance = useCallback(async () => {
    setBalanceLoading(true);
    setBalanceError("");
    try {
      const data = await getWalletBalance();
      if (!mountedRef.current) return null;
      setBalance(data || null);
      setBalanceStatusCode(200);
      onWalletBalanceChangeRef.current?.(data || null);
      return data;
    } catch (err) {
      if (!mountedRef.current) return null;
      const status = err instanceof BillingApiError ? err.status : 500;
      setBalanceStatusCode(status);
      if (status !== 404) {
        setBalanceError(
          sanitizeUserError(
            err?.message,
            "Unable to load wallet balance.",
            "billing"
          )
        );
      }
      return null;
    } finally {
      if (mountedRef.current) setBalanceLoading(false);
    }
  }, []);

  const fetchPackages = useCallback(async () => {
    setPackagesLoading(true);
    setPackagesError("");
    try {
      const list = await getPackages();
      if (!mountedRef.current) return;
      setPackages(list);
    } catch (err) {
      if (!mountedRef.current) return;
      setPackagesError(
        sanitizeUserError(
          err?.message,
          "Unable to load credit plans.",
          "billing"
        )
      );
    } finally {
      if (mountedRef.current) setPackagesLoading(false);
    }
  }, []);

  const fetchOrders = useCallback(
    async (pageToLoad = ordersPage) => {
      setOrdersLoading(true);
      setOrdersError("");
      try {
        const pageData = await getPaymentOrders({
          page: pageToLoad,
          size: PAGE_SIZE,
        });
        if (!mountedRef.current) return;
        if (pageData) {
          setOrdersPageData(pageData);
        }
      } catch (err) {
        if (!mountedRef.current) return;
        setOrdersError(
          sanitizeUserError(
            err?.message,
            "Unable to load payment orders.",
            "billing"
          )
        );
      } finally {
        if (mountedRef.current) setOrdersLoading(false);
      }
    },
    [ordersPage]
  );

  const refreshAfterSettlement = useCallback(async () => {
    await Promise.all([fetchBalance(), fetchOrders(0)]);
    setOrdersPage(0);
    onRefreshGlobalWallet?.();
    emitWalletUpdated();
  }, [fetchBalance, fetchOrders, onRefreshGlobalWallet]);

  const handleSettledOrder = useCallback(
    async (order, fallbackCredits = null) => {
      clearPendingCheckoutOrder();
      if (!mountedRef.current || !order) return;

      if (order.status === PAYMENT_ORDER_STATUS.SUCCESS) {
        const granted = order.creditsToGrant ?? fallbackCredits ?? 0;
        await refreshAfterSettlement();
        if (!mountedRef.current) return;
        setBanner({
          variant: "success",
          message: `Payment successful! +${granted} credits added to your wallet.`,
        });
        return;
      }

      await fetchOrders(ordersPage);
      if (!mountedRef.current) return;

      if (order.status === PAYMENT_ORDER_STATUS.CANCELED) {
        setBanner({
          variant: "info",
          message: sanitizeUserError(
            order.failureReason,
            "Payment order was canceled.",
            "billing"
          ),
        });
      } else if (order.status === PAYMENT_ORDER_STATUS.FAILED) {
        setBanner({
          variant: "error",
          message: sanitizeUserError(
            order.failureReason,
            "Payment failed. Please try again.",
            "billing"
          ),
        });
      }
    },
    [fetchOrders, ordersPage, refreshAfterSettlement]
  );

  const beginOrderPolling = useCallback(
    (orderId, fallbackCredits = null) => {
      pollingRef.current?.stop();
      pollingRef.current = startOrderPolling({
        orderId,
        intervalMs: 3000,
        timeoutMs: 60000,
        onSettled: (settledOrder) => {
          handleSettledOrder(settledOrder, fallbackCredits);
        },
        onTimeout: async () => {
          if (!mountedRef.current) return;
          try {
            const synced = await syncPaymentOrder(orderId);
            if (!mountedRef.current) return;
            if (synced && !isOrderPendingStatus(synced.status)) {
              await handleSettledOrder(synced, fallbackCredits);
              return;
            }
          } catch {
            // Fall through to gentle timeout notice.
          }
          if (!mountedRef.current) return;
          fetchOrders(ordersPage);
          setBanner({
            variant: "info",
            message:
              "Still awaiting payment confirmation. Click Check Status on your pending order once payment is complete.",
          });
        },
      });
    },
    [fetchOrders, handleSettledOrder, ordersPage]
  );

  useEffect(() => {
    mountedRef.current = true;
    fetchBalance();
    fetchPackages();
    return () => {
      mountedRef.current = false;
      pollingRef.current?.stop();
    };
  }, [fetchBalance, fetchPackages]);

  useEffect(() => {
    fetchOrders(ordersPage);
  }, [fetchOrders, ordersPage]);

  useEffect(() => {
    let active = true;
    loadPendingCheckoutOrder().then((pending) => {
      if (!active || !pending?.orderId) return;
      beginOrderPolling(pending.orderId, pending.creditsToGrant);
      pollingRef.current?.checkNow();
    });
    return () => {
      active = false;
    };
  }, [beginOrderPolling]);

  useEffect(() => {
    const handleFocusOrVisible = () => {
      if (document.visibilityState === "hidden") return;
      fetchBalance();
      fetchOrders(ordersPage);
      pollingRef.current?.checkNow();
    };

    window.addEventListener("focus", handleFocusOrVisible);
    document.addEventListener("visibilitychange", handleFocusOrVisible);
    return () => {
      window.removeEventListener("focus", handleFocusOrVisible);
      document.removeEventListener("visibilitychange", handleFocusOrVisible);
    };
  }, [fetchBalance, fetchOrders, ordersPage]);

  const handleRefreshAll = async () => {
    await Promise.all([
      fetchBalance(),
      fetchPackages(),
      fetchOrders(ordersPage),
    ]);
    emitWalletUpdated();
  };

  const handleBuyPlan = async (pkg) => {
    const isStarterOrFree =
      pkg.tier === PACKAGE_TIER.STARTER || Number(pkg.price) <= 0;
    if (
      isStarterOrFree ||
      purchasingPackageCode ||
      balance?.status !== WALLET_STATUS.ACTIVE
    ) {
      return;
    }

    setBanner(null);
    setPurchasingPackageCode(pkg.code);

    try {
      const order = await createPaymentOrder({ packageCode: pkg.code });
      savePendingCheckoutOrder({
        orderId: order.orderId,
        packageName: order.packageName,
        creditsToGrant: order.creditsToGrant,
      });

      openHostedRazorpayCheckout({
        order,
        userProfile,
      });

      setBanner({
        variant: "info",
        message:
          "Complete your payment in the newly opened checkout tab. Your balance will update automatically once confirmed.",
      });

      setOrdersPage(0);
      fetchOrders(0);
      beginOrderPolling(order.orderId, order.creditsToGrant);
    } catch (err) {
      const status = err instanceof BillingApiError ? err.status : 0;
      if (status === 403) {
        fetchBalance();
      } else if (status === 409) {
        fetchPackages();
      }
      setBanner({
        variant: "error",
        message: sanitizeUserError(
          err?.message,
          "Unable to start checkout. Please try again.",
          "billing"
        ),
      });
    } finally {
      if (mountedRef.current) {
        setPurchasingPackageCode("");
      }
    }
  };

  const handleSyncOrder = async (order) => {
    if (!order?.id || actionOrderId) return;
    setActionOrderId(order.id);
    setBanner(null);
    try {
      const updated = await syncPaymentOrder(order.id);
      if (!mountedRef.current) return;

      if (updated?.status === PAYMENT_ORDER_STATUS.SUCCESS) {
        await handleSettledOrder(updated, order.creditsToGrant);
        return;
      }

      await fetchOrders(ordersPage);
      if (!mountedRef.current) return;

      if (
        updated?.status === PAYMENT_ORDER_STATUS.FAILED ||
        updated?.status === PAYMENT_ORDER_STATUS.CANCELED
      ) {
        clearPendingCheckoutOrder();
        setBanner({
          variant:
            updated.status === PAYMENT_ORDER_STATUS.FAILED ? "error" : "info",
          message: sanitizeUserError(
            updated.failureReason,
            `Order #${order.id} status is ${formatOrderStatus(updated.status)}.`,
            "billing"
          ),
        });
      } else {
        setBanner({
          variant: "info",
          message: `Order #${order.id} is still ${formatOrderStatus(
            updated?.status
          )}. Please try again shortly.`,
        });
      }
    } catch (err) {
      if (!mountedRef.current) return;
      setBanner({
        variant: "error",
        message: sanitizeUserError(
          err?.message,
          "Unable to check payment order status.",
          "billing"
        ),
      });
    } finally {
      if (mountedRef.current) setActionOrderId(null);
    }
  };

  const handleCancelOrder = async (order) => {
    if (!order?.id || actionOrderId) return;
    setActionOrderId(order.id);
    setBanner(null);
    try {
      const updated = await cancelPaymentOrder(order.id);
      if (!mountedRef.current) return;

      if (updated?.status === PAYMENT_ORDER_STATUS.SUCCESS) {
        await refreshAfterSettlement();
        if (!mountedRef.current) return;
        setBanner({
          variant: "success",
          message: `Payment was already captured! +${updated.creditsToGrant} credits added to your wallet.`,
        });
        return;
      }

      clearPendingCheckoutOrder();
      await fetchOrders(ordersPage);
      if (!mountedRef.current) return;
      setBanner({
        variant: "info",
        message: `Order #${order.id} was canceled.`,
      });
    } catch (err) {
      if (!mountedRef.current) return;
      setBanner({
        variant: "warn",
        message: sanitizeUserError(
          err?.message,
          "This order cannot be canceled right now. Please click Check Status again shortly.",
          "billing"
        ),
      });
    } finally {
      if (mountedRef.current) setActionOrderId(null);
    }
  };

  const hasStarterInApi = packages.some(
    (p) => p.tier === PACKAGE_TIER.STARTER || Number(p.price) <= 0
  );
  const displayPlans = hasStarterInApi
    ? packages
    : [STARTER_PLAN_INFO, ...packages];

  const isWalletProvisioning = balanceStatusCode === 404 && !balance;
  const isWalletInactive =
    Boolean(balance?.status) && balance.status !== WALLET_STATUS.ACTIVE;
  const canPurchase =
    !isWalletProvisioning &&
    !isWalletInactive &&
    balance?.status === WALLET_STATUS.ACTIVE;

  const orders = Array.isArray(ordersPageData?.content)
    ? ordersPageData.content
    : [];

  return (
    <div className="pricing-panel">
      <div className="settings-head">
        <div>
          <h2 className="dash-page-title">Buy Credits</h2>
          <p className="dash-page-sub">
            Manage your credit balance, purchase packs, and track orders.
          </p>
        </div>

        <button
          type="button"
          className="btn-view-resume"
          onClick={handleRefreshAll}
          disabled={balanceLoading}
        >
          {balanceLoading ? "Refreshing..." : "Refresh Balance"}
        </button>
      </div>

      {banner && (
        <div
          className={`billing-banner billing-banner--${banner.variant}`}
          role="status"
        >
          <span>{banner.message}</span>
          <button
            type="button"
            className="capture-banner-close"
            onClick={() => setBanner(null)}
            aria-label="Dismiss message"
          >
            ×
          </button>
        </div>
      )}

      {isWalletProvisioning && (
        <div className="billing-banner billing-banner--info" role="status">
          <span>
            Setting up your wallet... Your starter credits are being
            provisioned.
          </span>
          <button
            type="button"
            className="btn-billing-inline"
            onClick={fetchBalance}
          >
            Refresh Balance
          </button>
        </div>
      )}

      {balanceError && (
        <div className="api-error-box" role="alert">
          <p className="api-error-item">{balanceError}</p>
        </div>
      )}

      {isWalletInactive && (
        <div className="billing-banner billing-banner--warn" role="alert">
          <span>
            Wallet status is <strong>{balance.status}</strong>. Credit
            purchases are currently disabled.
          </span>
        </div>
      )}

      {/* Wallet Balance Card */}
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

        {Number(balance?.reservedCredits) > 0 && (
          <div className="wallet-reserved-bar">
            <span>Credits currently in use:</span>
            <strong>{balance.reservedCredits} credits</strong>
          </div>
        )}
      </div>

      {/* Available Plans */}
      <section className="pricing-section">
        <h3 className="resume-section-title">Available Plans</h3>

        {packagesLoading ? (
          <div className="dash-empty">
            <div
              className="status-spinner status-spinner--sm"
              aria-hidden="true"
            />
            <p className="dash-empty-sub">Loading available plans...</p>
          </div>
        ) : packagesError ? (
          <div className="api-error-box billing-error-row" role="alert">
            <p className="api-error-item">{packagesError}</p>
            <button
              type="button"
              className="btn-billing-inline"
              onClick={fetchPackages}
            >
              Retry
            </button>
          </div>
        ) : (
          <div className="plans-grid">
            {displayPlans.map((pkg) => {
              const isStarterOrFree =
                pkg.tier === PACKAGE_TIER.STARTER || Number(pkg.price) <= 0;
              const isBuyingThis = purchasingPackageCode === pkg.code;
              const isButtonDisabled =
                isStarterOrFree ||
                !canPurchase ||
                Boolean(purchasingPackageCode);

              return (
                <article
                  key={pkg.id || pkg.code}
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
                    {pkg.tier === PACKAGE_TIER.STARTER ? "/mo" : ""}
                  </div>
                  {Number(pkg.bonusCredits) > 0 && (
                    <div className="plan-bonus">
                      +{Number(pkg.bonusCredits).toLocaleString()} bonus credits
                    </div>
                  )}
                  <p className="plan-desc">{pkg.description}</p>
                  <button
                    type="button"
                    className={
                      isStarterOrFree
                        ? "btn-plan-free"
                        : pkg.popular
                        ? "btn-signup-gradient plan-btn"
                        : "btn-view-details plan-btn"
                    }
                    disabled={isButtonDisabled}
                    onClick={() => handleBuyPlan(pkg)}
                  >
                    {isStarterOrFree
                      ? "Included Free"
                      : isBuyingThis
                      ? "Creating Order..."
                      : "Buy Now"}
                  </button>
                </article>
              );
            })}
          </div>
        )}
      </section>

      {/* Order History Table */}
      <section className="pricing-section">
        <div className="billing-section-head">
          <h3 className="resume-section-title">Order History</h3>
          {ordersLoading && (
            <span className="billing-inline-loading">Loading...</span>
          )}
        </div>

        {ordersError ? (
          <div className="api-error-box billing-error-row" role="alert">
            <p className="api-error-item">{ordersError}</p>
            <button
              type="button"
              className="btn-billing-inline"
              onClick={() => fetchOrders(ordersPage)}
            >
              Retry
            </button>
          </div>
        ) : orders.length === 0 ? (
          <p className="analytics-empty">No payment orders yet.</p>
        ) : (
          <div className="tx-table-wrap">
            <table className="tx-table">
              <thead>
                <tr>
                  <th>Date</th>
                  <th>Package</th>
                  <th>Amount</th>
                  <th>Credits</th>
                  <th>Status</th>
                  <th className="tx-col-right">Actions</th>
                </tr>
              </thead>
              <tbody>
                {orders.map((order) => {
                  const isPending = isOrderPendingStatus(order.status);
                  const isBusy = actionOrderId === order.id;
                  const cleanFailureReason = order.failureReason
                    ? sanitizeUserError(
                        order.failureReason,
                        "Payment could not be completed.",
                        "billing"
                      )
                    : "";

                  return (
                    <tr key={order.id}>
                      <td className="tx-date">
                        {formatDate(order.createdAt)}
                      </td>
                      <td className="tx-desc">{order.packageName}</td>
                      <td className="tx-date">
                        {formatPrice(order.amount, order.currency)}
                      </td>
                      <td className="tx-amount tx-amount--pos">
                        +{Number(order.creditsToGrant).toLocaleString()}
                      </td>
                      <td>
                        <span
                          className={`order-status-pill order-status-pill--${String(
                            order.status || ""
                          ).toLowerCase()}`}
                        >
                          {formatOrderStatus(order.status)}
                        </span>
                      </td>
                      <td className="tx-col-right">
                        {isPending ? (
                          <div className="order-actions-col">
                            <div className="order-actions">
                              <button
                                type="button"
                                className="btn-table-action"
                                disabled={isBusy}
                                onClick={() => handleSyncOrder(order)}
                              >
                                {isBusy ? "..." : "Check Status"}
                              </button>
                              <button
                                type="button"
                                className="btn-table-action btn-table-action--danger"
                                disabled={isBusy}
                                onClick={() => handleCancelOrder(order)}
                              >
                                Cancel
                              </button>
                            </div>
                            {cleanFailureReason && (
                              <div className="order-failure-reason order-failure-reason--actions">
                                {cleanFailureReason}
                              </div>
                            )}
                          </div>
                        ) : cleanFailureReason ? (
                          <div className="order-failure-reason order-failure-reason--actions">
                            {cleanFailureReason}
                          </div>
                        ) : (
                          <span className="tx-muted-dash">—</span>
                        )}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>

            {ordersPageData.totalPages > 1 && (
              <div className="table-pagination">
                <button
                  type="button"
                  className="btn-table-action"
                  disabled={ordersPage <= 0 || ordersLoading}
                  onClick={() => setOrdersPage((p) => Math.max(0, p - 1))}
                >
                  Previous
                </button>
                <span className="pagination-label">
                  Page {ordersPageData.page + 1} of {ordersPageData.totalPages}
                </span>
                <button
                  type="button"
                  className="btn-table-action"
                  disabled={ordersPageData.last || ordersLoading}
                  onClick={() => setOrdersPage((p) => p + 1)}
                >
                  Next
                </button>
              </div>
            )}
          </div>
        )}
      </section>
    </div>
  );
}
