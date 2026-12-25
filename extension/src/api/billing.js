import { API_ENDPOINTS, apiFetch } from "../config/api.js";
import { sanitizeUserError } from "../utils/errorMessages.js";

/**
 * Structured error returned from Billing API calls.
 */
export class BillingApiError extends Error {
  /**
   * @param {object} params
   * @param {number} params.status
   * @param {string} params.message
   * @param {string[]} [params.subErrors]
   * @param {unknown} [params.rawError]
   */
  constructor({ status, message, subErrors = [], rawError = null }) {
    super(message);
    this.name = "BillingApiError";
    this.status = status;
    this.subErrors = subErrors;
    this.rawError = rawError;
  }
}

/**
 * Extract human-readable error message from APIResponse<T>.error.
 * Branches on numeric HTTP response.status rather than error.status strings.
 * @param {unknown} body
 * @param {number} status
 * @param {string} fallback
 * @returns {{ message: string, subErrors: string[] }}
 */
export function parseBillingError(body, status, fallback) {
  const err = body?.error;
  const subErrors = Array.isArray(err?.subErrors)
    ? err.subErrors.filter(Boolean).map(String)
    : [];

  let defaultMsg = fallback;
  if (status === 400) {
    defaultMsg = "Invalid billing request. Please review your selection.";
  } else if (status === 401) {
    defaultMsg = "Your session has expired. Please sign in again.";
  } else if (status === 402) {
    defaultMsg = "Insufficient credits to complete this action.";
  } else if (status === 403) {
    defaultMsg = "Your wallet is currently not active for purchases.";
  } else if (status === 404) {
    defaultMsg = "Requested billing record was not found.";
  } else if (status === 409) {
    defaultMsg = "Plan or order state changed. Please refresh and try again.";
  } else if (status >= 500) {
    defaultMsg = "Server error while processing billing request.";
  }

  const rawMessage = err?.message ? String(err.message) : defaultMsg;
  const baseMessage = sanitizeUserError(rawMessage, defaultMsg, "billing");
  const message =
    subErrors.length > 0 && baseMessage === rawMessage
      ? sanitizeUserError(
          `${baseMessage} (${subErrors.join(", ")})`,
          defaultMsg,
          "billing"
        )
      : baseMessage;

  return { message, subErrors };
}

async function requestBilling(endpoint, options = {}, fallbackMessage) {
  const response = await apiFetch(endpoint, options);
  const body = await response.json().catch(() => null);

  if (!response.ok) {
    const { message, subErrors } = parseBillingError(
      body,
      response.status,
      fallbackMessage
    );
    throw new BillingApiError({
      status: response.status,
      message,
      subErrors,
      rawError: body?.error || null,
    });
  }

  return body?.data;
}

function assertValidOrderId(orderId) {
  const num = Number(orderId);
  if (!Number.isInteger(num) || num <= 0) {
    throw new BillingApiError({
      status: 400,
      message: "Order ID must be a positive integer.",
    });
  }
  return num;
}

/**
 * 1. List active recharge packages sorted by displayOrder.
 * @returns {Promise<import("../types/billing.d.ts").RechargePackage[]>}
 */
export async function getPackages() {
  const data = await requestBilling(
    API_ENDPOINTS.BILLING.PACKAGES,
    { method: "GET" },
    "Unable to load credit packages."
  );
  if (!Array.isArray(data)) return [];
  return [...data]
    .filter((pkg) => pkg && pkg.active !== false)
    .sort((a, b) => (a.displayOrder ?? 0) - (b.displayOrder ?? 0));
}

/**
 * 2. Get current authenticated user's wallet balance (no userId path param).
 * @returns {Promise<import("../types/billing.d.ts").WalletBalance>}
 */
export async function getWalletBalance() {
  return requestBilling(
    API_ENDPOINTS.BILLING.BALANCE,
    { method: "GET" },
    "Unable to load wallet balance."
  );
}

/**
 * 3. Get paginated wallet transaction history (newest first).
 * @param {{ page?: number, size?: number }} [params]
 * @returns {Promise<import("../types/billing.d.ts").PageResponse<import("../types/billing.d.ts").WalletTransaction>>}
 */
export async function getWalletTransactions({ page = 0, size = 20 } = {}) {
  return requestBilling(
    API_ENDPOINTS.BILLING.TRANSACTIONS({ page, size }),
    { method: "GET" },
    "Unable to load wallet transactions."
  );
}

/**
 * 4. Create payment order. Sends EXACTLY ONE of packageCode OR packageId.
 * @param {import("../types/billing.d.ts").CreatePaymentOrderRequest} payload
 * @returns {Promise<import("../types/billing.d.ts").CreatePaymentOrderResponse>}
 */
export async function createPaymentOrder(payload = {}) {
  const hasCode = Boolean(payload?.packageCode);
  const hasId =
    payload?.packageId !== undefined &&
    payload?.packageId !== null &&
    payload?.packageId !== "";

  if (hasCode === hasId) {
    throw new BillingApiError({
      status: 400,
      message: "Specify exactly one of packageCode or packageId.",
    });
  }

  const body = hasCode
    ? { packageCode: String(payload.packageCode) }
    : { packageId: Number(payload.packageId) };

  return requestBilling(
    API_ENDPOINTS.BILLING.CREATE_ORDER,
    {
      method: "POST",
      body: JSON.stringify(body),
    },
    "Unable to create payment order."
  );
}

/**
 * 5. Verify Razorpay payment signature and confirm order settlement.
 * @param {import("../types/billing.d.ts").VerifyPaymentRequest} payload
 * @returns {Promise<import("../types/billing.d.ts").PaymentOrder>}
 */
export async function verifyPayment(payload) {
  return requestBilling(
    API_ENDPOINTS.BILLING.VERIFY_PAYMENT,
    {
      method: "POST",
      body: JSON.stringify({
        razorpayOrderId: payload.razorpayOrderId,
        razorpayPaymentId: payload.razorpayPaymentId,
        razorpaySignature: payload.razorpaySignature,
      }),
    },
    "Unable to verify payment."
  );
}

/**
 * 6. List paginated payment order history (newest first).
 * @param {{ page?: number, size?: number }} [params]
 * @returns {Promise<import("../types/billing.d.ts").PageResponse<import("../types/billing.d.ts").PaymentOrder>>}
 */
export async function getPaymentOrders({ page = 0, size = 20 } = {}) {
  return requestBilling(
    API_ENDPOINTS.BILLING.ORDERS({ page, size }),
    { method: "GET" },
    "Unable to load payment orders."
  );
}

/**
 * 7. Get single payment order by internal orderId.
 * @param {number} orderId
 * @returns {Promise<import("../types/billing.d.ts").PaymentOrder>}
 */
export async function getPaymentOrder(orderId) {
  const validId = assertValidOrderId(orderId);
  return requestBilling(
    API_ENDPOINTS.BILLING.ORDER_DETAIL(validId),
    { method: "GET" },
    "Unable to fetch payment order status."
  );
}

/**
 * 8. Sync payment order status with Razorpay (recovery action for PENDING orders).
 * @param {number} orderId
 * @returns {Promise<import("../types/billing.d.ts").PaymentOrder>}
 */
export async function syncPaymentOrder(orderId) {
  const validId = assertValidOrderId(orderId);
  return requestBilling(
    API_ENDPOINTS.BILLING.SYNC_ORDER(validId),
    { method: "POST" },
    "Unable to sync payment order status."
  );
}

/**
 * 9. Cancel an unpaid INITIATED or PENDING payment order.
 * @param {number} orderId
 * @returns {Promise<import("../types/billing.d.ts").PaymentOrder>}
 */
export async function cancelPaymentOrder(orderId) {
  const validId = assertValidOrderId(orderId);
  return requestBilling(
    API_ENDPOINTS.BILLING.CANCEL_ORDER(validId),
    { method: "POST" },
    "Unable to cancel payment order."
  );
}

/**
 * Notify all dashboard views to refresh shared wallet balance state.
 */
export function emitWalletUpdated() {
  if (typeof window !== "undefined") {
    window.dispatchEvent(new CustomEvent("applyflow:wallet-updated"));
  }
}
