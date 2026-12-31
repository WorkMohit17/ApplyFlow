import { getPaymentOrder } from "../api/billing.js";
import { APP_URL, getApiBaseUrl, getAuthTokens } from "../config/api.js";
import { PAYMENT_ORDER_STATUS } from "../types/billing.js";

const PENDING_ORDER_STORAGE_KEY = "applyflow_pending_checkout_order";
const PENDING_ORDER_TTL_MS = 15 * 60 * 1000;

export function isOrderPendingStatus(status) {
  return (
    status === PAYMENT_ORDER_STATUS.INITIATED ||
    status === PAYMENT_ORDER_STATUS.PENDING
  );
}

/**
 * Open the hosted Razorpay checkout page with a clean URL (no sensitive details in query params).
 * Delivers order details securely via MV3 background script injection into sessionStorage
 * (or postMessage in fallback non-extension mode).
 * @param {object} params
 * @param {import("../types/billing.d.ts").CreatePaymentOrderResponse} params.order
 * @param {{ fullName?: string, email?: string } | null} [params.userProfile]
 * @param {string} [params.apiBaseUrl]
 * @param {string} [params.webAppBaseUrl]
 * @returns {string}
 */
export function openHostedRazorpayCheckout({
  order,
  userProfile = null,
  apiBaseUrl = getApiBaseUrl(),
  webAppBaseUrl = APP_URL,
}) {
  const cleanApiBase = String(apiBaseUrl || "").replace(/\/+$/, "");
  const cleanWebBase = String(webAppBaseUrl || "").replace(/\/+$/, "");
  const checkoutUrl = `${cleanWebBase}/billing/checkout.html`;

  const basePayload = {
    orderId: order.orderId,
    razorpayOrderId: order.razorpayOrderId,
    amountInSubunits: order.amountInSubunits,
    currency: order.currency,
    keyId: order.keyId,
    packageName: order.packageName,
    creditsToGrant: order.creditsToGrant,
    apiBase: cleanApiBase,
    ...(userProfile?.fullName ? { name: userProfile.fullName } : {}),
    ...(userProfile?.email ? { email: userProfile.email } : {}),
  };

  getAuthTokens()
    .then(({ accessToken, refreshToken }) => {
      const payload = {
        ...basePayload,
        ...(accessToken ? { accessToken } : {}),
        ...(refreshToken ? { refreshToken } : {}),
      };

      if (typeof chrome !== "undefined" && chrome.runtime?.sendMessage) {
        chrome.runtime.sendMessage({
          type: "OPEN_HOSTED_CHECKOUT",
          url: checkoutUrl,
          payload,
        });
      } else {
        const popupWin = window.open(checkoutUrl, "_blank");
        if (popupWin) {
          const targetOrigin = new URL(checkoutUrl).origin;
          const sendTimer = window.setInterval(() => {
            try {
              if (popupWin.closed) {
                window.clearInterval(sendTimer);
                return;
              }
              popupWin.postMessage(
                { type: "APPLYFLOW_CHECKOUT_PAYLOAD", payload },
                targetOrigin
              );
            } catch {
              // Ignore transient cross-origin readiness checks.
            }
          }, 250);
          window.setTimeout(() => window.clearInterval(sendTimer), 5000);
        }
      }
    })
    .catch(() => {
      if (typeof chrome !== "undefined" && chrome.runtime?.sendMessage) {
        chrome.runtime.sendMessage({
          type: "OPEN_HOSTED_CHECKOUT",
          url: checkoutUrl,
          payload: basePayload,
        });
      }
    });

  return checkoutUrl;
}

/**
 * Poll GET /api/v1/billing/payments/orders/{orderId} every intervalMs (default 3000ms)
 * for up to timeoutMs (default 60000ms), stopping as soon as status leaves INITIATED/PENDING.
 * @param {object} options
 * @param {number} options.orderId
 * @param {number} [options.intervalMs]
 * @param {number} [options.timeoutMs]
 * @param {(order: import("../types/billing.d.ts").PaymentOrder) => void} [options.onUpdate]
 * @param {(order: import("../types/billing.d.ts").PaymentOrder) => void} [options.onSettled]
 * @param {() => void} [options.onTimeout]
 * @param {(err: unknown) => void} [options.onError]
 * @returns {{ stop: () => void, checkNow: () => Promise<void> }}
 */
export function startOrderPolling({
  orderId,
  intervalMs = 3000,
  timeoutMs = 60000,
  onUpdate,
  onSettled,
  onTimeout,
  onError,
}) {
  let stopped = false;
  let intervalId = null;
  let timeoutId = null;
  let inFlight = false;

  const stop = () => {
    if (stopped) return;
    stopped = true;
    if (intervalId !== null) {
      window.clearInterval(intervalId);
      intervalId = null;
    }
    if (timeoutId !== null) {
      window.clearTimeout(timeoutId);
      timeoutId = null;
    }
  };

  const checkNow = async () => {
    if (stopped || inFlight) return;
    inFlight = true;
    try {
      const order = await getPaymentOrder(orderId);
      if (stopped || !order) return;

      onUpdate?.(order);
      if (!isOrderPendingStatus(order.status)) {
        stop();
        onSettled?.(order);
      }
    } catch (err) {
      if (!stopped) {
        onError?.(err);
      }
    } finally {
      inFlight = false;
    }
  };

  intervalId = window.setInterval(checkNow, intervalMs);
  timeoutId = window.setTimeout(() => {
    if (stopped) return;
    stop();
    onTimeout?.();
  }, timeoutMs);

  return { stop, checkNow };
}

export function savePendingCheckoutOrder(meta) {
  const payload = {
    ...meta,
    savedAt: Date.now(),
  };
  if (typeof chrome !== "undefined" && chrome.storage?.local) {
    chrome.storage.local.set({ [PENDING_ORDER_STORAGE_KEY]: payload });
    return;
  }
  try {
    window.localStorage.setItem(
      PENDING_ORDER_STORAGE_KEY,
      JSON.stringify(payload)
    );
  } catch {
    // Ignore storage quota errors.
  }
}

export async function loadPendingCheckoutOrder() {
  let data = null;
  if (typeof chrome !== "undefined" && chrome.storage?.local) {
    data = await new Promise((resolve) => {
      chrome.storage.local.get([PENDING_ORDER_STORAGE_KEY], (res) => {
        resolve(res?.[PENDING_ORDER_STORAGE_KEY] || null);
      });
    });
  } else {
    try {
      const raw = window.localStorage.getItem(PENDING_ORDER_STORAGE_KEY);
      data = raw ? JSON.parse(raw) : null;
    } catch {
      data = null;
    }
  }

  if (!data?.orderId || !data?.savedAt) return null;
  if (Date.now() - Number(data.savedAt) > PENDING_ORDER_TTL_MS) {
    clearPendingCheckoutOrder();
    return null;
  }
  return data;
}

export function clearPendingCheckoutOrder() {
  if (typeof chrome !== "undefined" && chrome.storage?.local) {
    chrome.storage.local.remove([PENDING_ORDER_STORAGE_KEY]);
    return;
  }
  try {
    window.localStorage.removeItem(PENDING_ORDER_STORAGE_KEY);
  } catch {
    // Ignore storage cleanup errors.
  }
}
