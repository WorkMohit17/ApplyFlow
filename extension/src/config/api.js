export const API_HOST =
  import.meta.env.VITE_API_HOST || "http://localhost:8080";

export const APP_URL =
  import.meta.env.VITE_APP_URL || "http://localhost:3000";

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
    BALANCE: (userId) =>
      `/api/v1/billing/wallet/balance/${encodeURIComponent(userId)}`,
    TRANSACTIONS: ({ userId, page = 0, size = 20 }) =>
      `/api/v1/billing/wallet/transactions/${encodeURIComponent(
        userId
      )}?page=${page}&size=${size}`,
    PACKAGES: "/api/v1/billing/packages",
  },
};

export function isInputValidationError(body) {
  const msg = String(body?.error?.message || "").toLowerCase();
  return msg.includes("input validation failed");
}

export function getApiUrl(endpoint) {
  return `${API_HOST}${endpoint}`;
}

function buildHeaders(options = {}) {
  const isFormData =
    typeof FormData !== "undefined" && options.body instanceof FormData;

  return {
    ...(isFormData ? {} : { "Content-Type": "application/json" }),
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
    })
      .then((res) => res.status === 204 || res.ok)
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

  window.fetch = async (input, init = {}) => {
    const urlString = typeof input === "string" ? input : input?.url || "";
    const requestInit = urlString.startsWith(API_HOST)
      ? { credentials: "include", ...init }
      : init;

    const response = await nativeFetch(input, requestInit);

    if (
      !shouldSkipRefresh(urlString) &&
      (await isTokenErrorResponse(response))
    ) {
      const refreshed = await refreshAccessToken();
      if (refreshed) {
        const retryResponse = await nativeFetch(input, requestInit);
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
        headers,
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
