export const API_HOST = (
  import.meta.env.VITE_API_HOST || "https://api.payingforapplyjobscredits.store"
).replace(/\/+$/, "");

export const APP_URL = (
  import.meta.env.VITE_APP_URL || "https://checkout.payingforapplyjobscredits.store"
).replace(/\/+$/, "");

export const API_ENDPOINTS = {
  AUTH: {
    REGISTER_REQUEST_OTP: "/api/v1/auth/register/request-otp",
    REGISTER_VERIFY_OTP: "/api/v1/auth/register/verify-otp",
    LOGIN: "/api/v1/auth/login",
    REFRESH: "/api/v1/auth/refresh",
    FORGOT_PASSWORD_REQUEST_OTP: "/api/v1/auth/password/forgot/request-otp",
    FORGOT_PASSWORD_VERIFY_OTP: "/api/v1/auth/password/forgot/verify-otp",
    RESET_PASSWORD: "/api/v1/auth/password/reset",
    LOGOUT: "/api/v1/auth/logout",
  },
  USERS: {
    ME: "/api/v1/users/me",
  },
  RESUMES: {
    UPLOAD: "/api/v1/resumes/upload",
    LIST: (userId) => `/api/v1/resumes?userId=${encodeURIComponent(userId)}`,
    STATUS: (resumeId) => `/api/v1/resumes/${resumeId}/status`,
    DOWNLOAD: (resumeId) => `/api/v1/resumes/${resumeId}/download`,
  },
  PROFILES: {
    BY_RESUME: (resumeId) => `/api/v1/profiles/resumes/${resumeId}`,
  },
  CAPTURES: {
    CREATE: (userId) => `/api/v1/captures?userId=${encodeURIComponent(userId)}`,
    STATUS: (captureId) => `/api/v1/captures/${captureId}/status`,
  },
  JOBS: {
    SAVED: ({
      userId,
      status = "",
      workMode = "",
      page = 0,
      size = 20,
      sortBy = "createdAt",
      sortDir = "desc",
    }) => {
      const params = new URLSearchParams({
        userId: String(userId),
        page: String(page),
        size: String(size),
        sortBy,
        sortDir,
      });
      if (status) params.set("status", status);
      if (workMode) params.set("workMode", workMode);
      return `/api/v1/jobs/saved?${params.toString()}`;
    },
    DETAIL: (jobPostingId, userId) =>
      `/api/v1/jobs/${jobPostingId}?userId=${encodeURIComponent(userId)}`,
    DELETE_SAVED: (savedJobId, userId) =>
      `/api/v1/jobs/saved/${savedJobId}?userId=${encodeURIComponent(userId)}`,
  },
  COMPARISONS: {
    CREATE: (userId) =>
      `/api/v1/comparisons?userId=${encodeURIComponent(userId)}`,
    GET: (comparisonId, userId) =>
      `/api/v1/comparisons/${comparisonId}?userId=${encodeURIComponent(userId)}`,
  },
  APPLICATIONS: {
    CREATE: (userId) =>
      `/api/v1/applications?userId=${encodeURIComponent(userId)}`,
    LIST: ({
      userId,
      status = "",
      companyName = "",
      page = 0,
      size = 20,
      sortDir = "desc",
    }) => {
      const params = new URLSearchParams({
        userId: String(userId),
        page: String(page),
        size: String(size),
        sortDir,
      });
      if (status) params.set("status", status);
      if (companyName) params.set("companyName", companyName);
      return `/api/v1/applications?${params.toString()}`;
    },
    DETAIL: (applicationId, userId) =>
      `/api/v1/applications/${applicationId}?userId=${encodeURIComponent(userId)}`,
    DELETE: (applicationId, userId) =>
      `/api/v1/applications/${applicationId}?userId=${encodeURIComponent(userId)}`,
  },
  ANALYTICS: {
    DASHBOARD: (userId) =>
      `/api/v1/analytics/dashboard?userId=${encodeURIComponent(userId)}`,
    SUMMARY: (userId) =>
      `/api/v1/analytics/summary?userId=${encodeURIComponent(userId)}`,
    COMPANIES: ({ search = "", page = 0, size = 10 }) => {
      const params = new URLSearchParams({
        page: String(page),
        size: String(size),
      });
      if (search) params.set("search", search);
      return `/api/v1/analytics/companies?${params.toString()}`;
    },
    LOCATIONS: ({ search = "", page = 0, size = 10 }) => {
      const params = new URLSearchParams({
        page: String(page),
        size: String(size),
      });
      if (search) params.set("search", search);
      return `/api/v1/analytics/locations?${params.toString()}`;
    },
    ACTIVITIES: ({ userId, page = 0, size = 20 }) =>
      `/api/v1/analytics/activities?userId=${encodeURIComponent(
        userId
      )}&page=${page}&size=${size}`,
  },
  BILLING: {
    PACKAGES: "/api/v1/billing/packages",
    BALANCE: "/api/v1/billing/wallet/balance",
    TRANSACTIONS: ({ page = 0, size = 20 } = {}) => {
      const safePage = Math.max(0, Number(page) || 0);
      const safeSize = Math.min(100, Math.max(1, Number(size) || 20));
      return `/api/v1/billing/wallet/transactions?page=${safePage}&size=${safeSize}`;
    },
    CREATE_ORDER: "/api/v1/billing/payments/orders",
    VERIFY_PAYMENT: "/api/v1/billing/payments/verify",
    ORDERS: ({ page = 0, size = 20 } = {}) => {
      const safePage = Math.max(0, Number(page) || 0);
      const safeSize = Math.min(100, Math.max(1, Number(size) || 20));
      return `/api/v1/billing/payments/orders?page=${safePage}&size=${safeSize}`;
    },
    ORDER_DETAIL: (orderId) =>
      `/api/v1/billing/payments/orders/${encodeURIComponent(orderId)}`,
    SYNC_ORDER: (orderId) =>
      `/api/v1/billing/payments/orders/${encodeURIComponent(orderId)}/sync`,
    CANCEL_ORDER: (orderId) =>
      `/api/v1/billing/payments/orders/${encodeURIComponent(orderId)}/cancel`,
  },
};

export function isInputValidationError(body) {
  const msg = String(body?.error?.message || "").toLowerCase();
  return msg.includes("input validation failed");
}

export function getApiUrl(endpoint) {
  const normalizedEndpoint = endpoint.startsWith("/")
    ? endpoint
    : `/${endpoint}`;
  return `${API_HOST}${normalizedEndpoint}`;
}

export function getApiBaseUrl() {
  return `${API_HOST}/api/v1`;
}

const API_HOST_STORAGE_KEY = "applyflow_api_host";
const ACCESS_TOKEN_STORAGE_KEY = "applyflow_access_token";
let cachedAccessToken = null;

function isNgrokHost(urlString = API_HOST) {
  return String(urlString).toLowerCase().includes("ngrok");
}

function loadCachedTokenFromStorage() {
  if (cachedAccessToken) return Promise.resolve(cachedAccessToken);
  if (typeof chrome !== "undefined" && chrome.storage?.local) {
    return new Promise((resolve) => {
      chrome.storage.local.get([ACCESS_TOKEN_STORAGE_KEY], (res) => {
        cachedAccessToken = res?.[ACCESS_TOKEN_STORAGE_KEY] || null;
        resolve(cachedAccessToken);
      });
    });
  }
  return Promise.resolve(cachedAccessToken);
}

export function setAuthAccessToken(token) {
  cachedAccessToken = token || null;
  if (typeof chrome !== "undefined" && chrome.storage?.local) {
    if (cachedAccessToken) {
      chrome.storage.local.set({ [ACCESS_TOKEN_STORAGE_KEY]: cachedAccessToken });
    } else {
      chrome.storage.local.remove([ACCESS_TOKEN_STORAGE_KEY]);
    }
  }
}

export function extractAndStoreAccessToken(response, body = null) {
  const headerToken = response?.headers
    ?.get("Authorization")
    ?.replace(/^Bearer\s+/i, "")
    ?.trim();
  const bodyToken =
    body?.data?.accessToken || body?.accessToken || body?.data?.token || null;
  const token = bodyToken || headerToken;
  if (token) {
    setAuthAccessToken(token);
  }
  return token;
}

export function clearAuthAccessToken() {
  setAuthAccessToken(null);
}

function buildHeaders(options = {}) {
  const isFormData =
    typeof FormData !== "undefined" && options.body instanceof FormData;

  return {
    ...(isFormData ? {} : { "Content-Type": "application/json" }),
    ...(isNgrokHost() ? { "ngrok-skip-browser-warning": "true" } : {}),
    ...(cachedAccessToken ? { Authorization: `Bearer ${cachedAccessToken}` } : {}),
    ...(options.headers || {}),
  };
}

let activeRefreshPromise = null;
let interceptorInstalled = false;
const nativeFetch =
  typeof window !== "undefined" ? window.fetch.bind(window) : fetch;

async function refreshAccessToken() {
  if (!activeRefreshPromise) {
    activeRefreshPromise = nativeFetch(getApiUrl(API_ENDPOINTS.AUTH.REFRESH), {
      method: "POST",
      credentials: "include",
      headers: {
        ...(isNgrokHost() ? { "ngrok-skip-browser-warning": "true" } : {}),
      },
    })
      .then(async (res) => {
        if (res.status === 204) return true;
        if (!res.ok) return false;
        const body = await res.clone().json().catch(() => null);
        extractAndStoreAccessToken(res, body);
        return true;
      })
      .catch(() => false)
      .finally(() => {
        activeRefreshPromise = null;
      });
  }
  return activeRefreshPromise;
}

async function isTokenErrorResponse(response) {
  if (response.status === 401) return true;
  if (response.ok) return false;

  try {
    const cloned = response.clone();
    const body = await cloned.json();
    const message = String(body?.error?.message || "").toLowerCase();
    return (
      message.includes("missing or invalid access token") ||
      message.includes("authentication token is invalid or missing")
    );
  } catch {
    return false;
  }
}

function shouldSkipRefresh(urlString) {
  return (
    !urlString.startsWith(API_HOST) ||
    urlString.includes(API_ENDPOINTS.AUTH.REFRESH) ||
    urlString.includes(API_ENDPOINTS.AUTH.LOGIN) ||
    urlString.includes(API_ENDPOINTS.AUTH.LOGOUT)
  );
}

function notifySessionExpired() {
  clearAuthAccessToken();
  if (typeof window !== "undefined") {
    window.dispatchEvent(new CustomEvent("applyflow:session-expired"));
  }
}

export async function refreshSessionToken() {
  return refreshAccessToken();
}

export function installGlobalApiInterceptor() {
  if (interceptorInstalled || typeof window === "undefined") return;
  interceptorInstalled = true;

  if (typeof chrome !== "undefined" && chrome.storage?.local) {
    chrome.storage.local.set({ [API_HOST_STORAGE_KEY]: API_HOST });
    loadCachedTokenFromStorage();
  }

  window.fetch = async (input, init = {}) => {
    const urlString = typeof input === "string" ? input : input?.url || "";
    const isApiCall = urlString.startsWith(API_HOST);
    if (isApiCall && !cachedAccessToken) {
      await loadCachedTokenFromStorage();
    }

    const mergedHeaders = isApiCall
      ? {
          ...(isNgrokHost() ? { "ngrok-skip-browser-warning": "true" } : {}),
          ...(cachedAccessToken
            ? { Authorization: `Bearer ${cachedAccessToken}` }
            : {}),
          ...(init.headers || {}),
        }
      : init.headers;

    const requestInit = isApiCall
      ? { credentials: "include", ...init, headers: mergedHeaders }
      : init;

    const response = await nativeFetch(input, requestInit);

    if (
      !shouldSkipRefresh(urlString) &&
      (await isTokenErrorResponse(response))
    ) {
      const refreshed = await refreshAccessToken();
      if (refreshed) {
        const retryHeaders = isApiCall
          ? {
              ...(isNgrokHost() ? { "ngrok-skip-browser-warning": "true" } : {}),
              ...(cachedAccessToken
                ? { Authorization: `Bearer ${cachedAccessToken}` }
                : {}),
              ...(init.headers || {}),
            }
          : init.headers;
        const retryResponse = await nativeFetch(input, {
          ...requestInit,
          headers: retryHeaders,
        });
        if (await isTokenErrorResponse(retryResponse)) {
          notifySessionExpired();
        }
        return retryResponse;
      }

      notifySessionExpired();
    }

    return response;
  };
}

export async function apiFetch(
  endpoint,
  options = {},
  retryOnUnauthorized = true
) {
  await loadCachedTokenFromStorage();
  const headers = buildHeaders(options);
  const url = getApiUrl(endpoint);

  if (interceptorInstalled && retryOnUnauthorized) {
    return window.fetch(url, {
      ...options,
      credentials: "include",
      headers,
    });
  }

  const response = await nativeFetch(url, {
    ...options,
    credentials: "include",
    headers,
  });

  if (retryOnUnauthorized && (await isTokenErrorResponse(response))) {
    const refreshed = await refreshAccessToken();
    if (refreshed) {
      const retryResponse = await nativeFetch(url, {
        ...options,
        credentials: "include",
        headers: buildHeaders(options),
      });
      if (await isTokenErrorResponse(retryResponse)) {
        notifySessionExpired();
      }
      return retryResponse;
    }

    notifySessionExpired();
  }

  return response;
}
