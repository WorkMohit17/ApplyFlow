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
    SAVE: (userId) => `/api/v1/jobs/saved?userId=${encodeURIComponent(userId)}`,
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
    UPDATE_STATUS: (applicationId, userId) =>
      `/api/v1/applications/${applicationId}/status?userId=${encodeURIComponent(
        userId
      )}`,
    UPDATE_RESUME: (applicationId, userId) =>
      `/api/v1/applications/${applicationId}/resume?userId=${encodeURIComponent(
        userId
      )}`,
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
const REFRESH_TOKEN_STORAGE_KEY = "applyflow_refresh_token";
let cachedAccessToken = null;
let cachedRefreshToken = null;

function isNgrokHost(urlString = API_HOST) {
  return String(urlString).toLowerCase().includes("ngrok");
}

function readLocalFallback(key) {
  try {
    return typeof window !== "undefined" && window.localStorage
      ? window.localStorage.getItem(key) || null
      : null;
  } catch {
    return null;
  }
}

function writeLocalFallback(key, value) {
  try {
    if (typeof window === "undefined" || !window.localStorage) return;
    if (value) {
      window.localStorage.setItem(key, value);
    } else {
      window.localStorage.removeItem(key);
    }
  } catch {
    // Ignore storage errors.
  }
}

async function loadTokensFromStorage() {
  if (typeof chrome !== "undefined" && chrome.storage?.local) {
    return new Promise((resolve) => {
      chrome.storage.local.get(
        [ACCESS_TOKEN_STORAGE_KEY, REFRESH_TOKEN_STORAGE_KEY],
        (res) => {
          cachedAccessToken = res?.[ACCESS_TOKEN_STORAGE_KEY] || null;
          cachedRefreshToken = res?.[REFRESH_TOKEN_STORAGE_KEY] || null;
          resolve({
            accessToken: cachedAccessToken,
            refreshToken: cachedRefreshToken,
          });
        }
      );
    });
  }

  cachedAccessToken =
    cachedAccessToken || readLocalFallback(ACCESS_TOKEN_STORAGE_KEY);
  cachedRefreshToken =
    cachedRefreshToken || readLocalFallback(REFRESH_TOKEN_STORAGE_KEY);
  return {
    accessToken: cachedAccessToken,
    refreshToken: cachedRefreshToken,
  };
}

export async function getAuthTokens() {
  return loadTokensFromStorage();
}

export async function setAuthTokens({ accessToken, refreshToken } = {}) {
  const updates = {};
  const removals = [];

  if (accessToken !== undefined) {
    cachedAccessToken = accessToken || null;
    writeLocalFallback(ACCESS_TOKEN_STORAGE_KEY, cachedAccessToken);
    if (cachedAccessToken) {
      updates[ACCESS_TOKEN_STORAGE_KEY] = cachedAccessToken;
    } else {
      removals.push(ACCESS_TOKEN_STORAGE_KEY);
    }
  }

  if (refreshToken !== undefined) {
    cachedRefreshToken = refreshToken || null;
    writeLocalFallback(REFRESH_TOKEN_STORAGE_KEY, cachedRefreshToken);
    if (cachedRefreshToken) {
      updates[REFRESH_TOKEN_STORAGE_KEY] = cachedRefreshToken;
    } else {
      removals.push(REFRESH_TOKEN_STORAGE_KEY);
    }
  }

  if (typeof chrome !== "undefined" && chrome.storage?.local) {
    await new Promise((resolve) => {
      const done = () => resolve();
      if (Object.keys(updates).length > 0 && removals.length > 0) {
        chrome.storage.local.set(updates, () => {
          chrome.storage.local.remove(removals, done);
        });
      } else if (Object.keys(updates).length > 0) {
        chrome.storage.local.set(updates, done);
      } else if (removals.length > 0) {
        chrome.storage.local.remove(removals, done);
      } else {
        done();
      }
    });
  }
}

export function setAuthAccessToken(token) {
  return setAuthTokens({ accessToken: token });
}

export async function extractAndStoreTokens(response, body = null) {
  const headerToken = response?.headers
    ?.get("Authorization")
    ?.replace(/^Bearer\s+/i, "")
    ?.trim();
  const accessToken =
    body?.data?.accessToken ||
    body?.accessToken ||
    body?.data?.token ||
    headerToken ||
    undefined;
  const refreshToken =
    body?.data?.refreshToken || body?.refreshToken || undefined;

  if (accessToken !== undefined || refreshToken !== undefined) {
    await setAuthTokens({ accessToken, refreshToken });
  }
  return {
    accessToken: accessToken || cachedAccessToken,
    refreshToken: refreshToken || cachedRefreshToken,
  };
}

export function extractAndStoreAccessToken(response, body = null) {
  return extractAndStoreTokens(response, body);
}

export async function clearAuthTokens() {
  await setAuthTokens({ accessToken: null, refreshToken: null });
}

export function clearAuthAccessToken() {
  return clearAuthTokens();
}

function shouldSendAuthHeader(urlString = "") {
  return (
    !urlString.includes(API_ENDPOINTS.AUTH.LOGIN) &&
    !urlString.includes(API_ENDPOINTS.AUTH.REGISTER_REQUEST_OTP) &&
    !urlString.includes(API_ENDPOINTS.AUTH.REGISTER_VERIFY_OTP) &&
    !urlString.includes(API_ENDPOINTS.AUTH.FORGOT_PASSWORD_REQUEST_OTP) &&
    !urlString.includes(API_ENDPOINTS.AUTH.FORGOT_PASSWORD_VERIFY_OTP) &&
    !urlString.includes(API_ENDPOINTS.AUTH.RESET_PASSWORD) &&
    !urlString.includes(API_ENDPOINTS.AUTH.REFRESH)
  );
}

function buildHeaders(options = {}, urlString = "") {
  const isFormData =
    typeof FormData !== "undefined" && options.body instanceof FormData;
  const includeBearer = cachedAccessToken && shouldSendAuthHeader(urlString);

  return {
    ...(isFormData ? {} : { "Content-Type": "application/json" }),
    ...(isNgrokHost() ? { "ngrok-skip-browser-warning": "true" } : {}),
    ...(includeBearer ? { Authorization: `Bearer ${cachedAccessToken}` } : {}),
    ...(options.headers || {}),
  };
}

function stripAuthorizationHeader(headersInit) {
  if (!headersInit) return {};
  if (typeof Headers !== "undefined" && headersInit instanceof Headers) {
    const out = {};
    headersInit.forEach((value, key) => {
      if (key.toLowerCase() !== "authorization") {
        out[key] = value;
      }
    });
    return out;
  }
  if (Array.isArray(headersInit)) {
    const out = {};
    headersInit.forEach(([key, value]) => {
      if (String(key).toLowerCase() !== "authorization") {
        out[key] = value;
      }
    });
    return out;
  }
  const out = {};
  Object.entries(headersInit).forEach(([key, value]) => {
    if (key.toLowerCase() !== "authorization") {
      out[key] = value;
    }
  });
  return out;
}

let activeRefreshPromise = null;
let interceptorInstalled = false;
const nativeFetch =
  typeof window !== "undefined" ? window.fetch.bind(window) : fetch;

async function refreshAccessToken() {
  if (!activeRefreshPromise) {
    activeRefreshPromise = (async () => {
      const { refreshToken } = await loadTokensFromStorage();
      if (!refreshToken) {
        return { ok: false, invalid: true };
      }

      const res = await nativeFetch(getApiUrl(API_ENDPOINTS.AUTH.REFRESH), {
        method: "POST",
        credentials: "include",
        headers: {
          "Content-Type": "application/json",
          ...(isNgrokHost() ? { "ngrok-skip-browser-warning": "true" } : {}),
        },
        body: JSON.stringify({ refreshToken }),
      });

      if (res.status === 204) return { ok: true, invalid: false };
      if (!res.ok) {
        return {
          ok: false,
          invalid: res.status === 401 || res.status === 403,
        };
      }

      const body = await res.clone().json().catch(() => null);
      const stored = await extractAndStoreTokens(res, body);
      if (!stored?.accessToken) {
        return { ok: false, invalid: false };
      }
      return { ok: true, invalid: false };
    })()
      .catch(() => ({ ok: false, invalid: false }))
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
      message.includes("missing or invalid accesstoken") ||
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
    urlString.includes(API_ENDPOINTS.AUTH.REGISTER_REQUEST_OTP) ||
    urlString.includes(API_ENDPOINTS.AUTH.REGISTER_VERIFY_OTP) ||
    urlString.includes(API_ENDPOINTS.AUTH.FORGOT_PASSWORD_REQUEST_OTP) ||
    urlString.includes(API_ENDPOINTS.AUTH.FORGOT_PASSWORD_VERIFY_OTP) ||
    urlString.includes(API_ENDPOINTS.AUTH.RESET_PASSWORD) ||
    urlString.includes(API_ENDPOINTS.AUTH.LOGOUT)
  );
}

function notifySessionExpired() {
  clearAuthTokens();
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
    chrome.storage.onChanged?.addListener((changes, area) => {
      if (area !== "local") return;
      if (changes[ACCESS_TOKEN_STORAGE_KEY]) {
        cachedAccessToken =
          changes[ACCESS_TOKEN_STORAGE_KEY].newValue || null;
      }
      if (changes[REFRESH_TOKEN_STORAGE_KEY]) {
        cachedRefreshToken =
          changes[REFRESH_TOKEN_STORAGE_KEY].newValue || null;
      }
    });
  }
  loadTokensFromStorage();

  window.fetch = async (input, init = {}) => {
    const urlString = typeof input === "string" ? input : input?.url || "";
    const isApiCall = urlString.startsWith(API_HOST);
    if (isApiCall) {
      await loadTokensFromStorage();
    }

    const sendAuth = isApiCall && shouldSendAuthHeader(urlString);
    const mergedHeaders = isApiCall
      ? {
          ...(isNgrokHost() ? { "ngrok-skip-browser-warning": "true" } : {}),
          ...stripAuthorizationHeader(init.headers),
          ...(sendAuth && cachedAccessToken
            ? { Authorization: `Bearer ${cachedAccessToken}` }
            : {}),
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
      const refreshResult = await refreshAccessToken();
      if (refreshResult.ok) {
        const retryHeaders = isApiCall
          ? {
              ...(isNgrokHost() ? { "ngrok-skip-browser-warning": "true" } : {}),
              ...stripAuthorizationHeader(init.headers),
              ...(sendAuth && cachedAccessToken
                ? { Authorization: `Bearer ${cachedAccessToken}` }
                : {}),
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

      if (refreshResult.invalid) {
        notifySessionExpired();
      }
    }

    return response;
  };
}

export async function apiFetch(
  endpoint,
  options = {},
  retryOnUnauthorized = true
) {
  await loadTokensFromStorage();
  const url = getApiUrl(endpoint);
  const headers = buildHeaders(options, url);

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
    const refreshResult = await refreshAccessToken();
    if (refreshResult.ok) {
      const retryResponse = await nativeFetch(url, {
        ...options,
        credentials: "include",
        headers: buildHeaders(options, url),
      });
      if (await isTokenErrorResponse(retryResponse)) {
        notifySessionExpired();
      }
      return retryResponse;
    }

    if (refreshResult.invalid) {
      notifySessionExpired();
    }
  }

  return response;
}
