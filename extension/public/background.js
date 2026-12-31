const DEFAULT_API_HOST = "https://api.payingforapplyjobscredits.store";
const API_HOST_STORAGE_KEY = "applyflow_api_host";
const ACCESS_TOKEN_STORAGE_KEY = "applyflow_access_token";
const REFRESH_TOKEN_STORAGE_KEY = "applyflow_refresh_token";
const POPUP_STATE_KEY = "applyflow_popup_state";
const CAPTURE_STATUS_KEY = "applyflow_capture_status";
const CAPTURED_JOBS_KEY = "applyflow_captured_jobs";
const CAPTURE_MINI_POPUP_KEY = "applyflow_capture_mini_popup";
const SESSION_EXPIRED_KEY = "applyflow_session_expired";

async function getApiHost() {
  try {
    const stored = await chrome.storage.local.get([API_HOST_STORAGE_KEY]);
    const host = stored?.[API_HOST_STORAGE_KEY];
    return typeof host === "string" && host
      ? host.replace(/\/+$/, "")
      : DEFAULT_API_HOST;
  } catch {
    return DEFAULT_API_HOST;
  }
}

async function getStoredAccessToken() {
  try {
    const stored = await chrome.storage.local.get([ACCESS_TOKEN_STORAGE_KEY]);
    return stored?.[ACCESS_TOKEN_STORAGE_KEY] || null;
  } catch {
    return null;
  }
}

async function getStoredRefreshToken() {
  try {
    const stored = await chrome.storage.local.get([REFRESH_TOKEN_STORAGE_KEY]);
    return stored?.[REFRESH_TOKEN_STORAGE_KEY] || null;
  } catch {
    return null;
  }
}

async function clearStoredTokens() {
  try {
    await chrome.storage.local.remove([
      ACCESS_TOKEN_STORAGE_KEY,
      REFRESH_TOKEN_STORAGE_KEY,
    ]);
  } catch {
    // Ignore storage cleanup errors.
  }
}

function isNgrokHost(host) {
  return String(host || "").toLowerCase().includes("ngrok");
}

chrome.runtime.onInstalled.addListener(() => {
  chrome.contextMenus.removeAll(() => {
    chrome.contextMenus.create({
      id: "save-to-applyflow",
      title: "Save to ApplyJobs",
      contexts: ["page", "link", "selection"],
    });
  });
});

let activeRefreshPromise = null;

async function refreshAccessToken() {
  if (!activeRefreshPromise) {
    activeRefreshPromise = (async () => {
      const apiHost = await getApiHost();
      const refreshToken = await getStoredRefreshToken();
      if (!refreshToken) {
        await clearStoredTokens();
        return { ok: false, invalid: true };
      }

      const res = await fetch(`${apiHost}/api/v1/auth/refresh`, {
        method: "POST",
        credentials: "include",
        headers: {
          "Content-Type": "application/json",
          ...(isNgrokHost(apiHost) ? { "ngrok-skip-browser-warning": "true" } : {}),
        },
        body: JSON.stringify({ refreshToken }),
      });
      if (res.status === 204) return { ok: true, invalid: false };
      if (!res.ok) {
        const invalid = res.status === 401 || res.status === 403;
        if (invalid) {
          await clearStoredTokens();
        }
        return { ok: false, invalid };
      }
      const body = await res.clone().json().catch(() => null);
      const nextAccess =
        body?.data?.accessToken ||
        body?.accessToken ||
        res.headers?.get("Authorization")?.replace(/^Bearer\s+/i, "")?.trim();
      const nextRefresh =
        body?.data?.refreshToken || body?.refreshToken || null;
      const updates = {};
      if (nextAccess) updates[ACCESS_TOKEN_STORAGE_KEY] = nextAccess;
      if (nextRefresh) updates[REFRESH_TOKEN_STORAGE_KEY] = nextRefresh;
      if (Object.keys(updates).length > 0) {
        await chrome.storage.local.set(updates);
      }
      return { ok: Boolean(nextAccess), invalid: false };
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
      message.includes("authentication token is invalid or missing")
    );
  } catch {
    return false;
  }
}

async function fetchWithRefresh(url, options = {}) {
  const apiHost = await getApiHost();
  const buildBgHeaders = async () => {
    const token = await getStoredAccessToken();
    return {
      "Content-Type": "application/json",
      ...(isNgrokHost(apiHost) ? { "ngrok-skip-browser-warning": "true" } : {}),
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...(options.headers || {}),
    };
  };

  const response = await fetch(url, {
    ...options,
    credentials: "include",
    headers: await buildBgHeaders(),
  });

  if (await isTokenErrorResponse(response)) {
    const refreshResult = await refreshAccessToken();
    if (refreshResult.ok) {
      const retryResponse = await fetch(url, {
        ...options,
        credentials: "include",
        headers: await buildBgHeaders(),
      });
      if (await isTokenErrorResponse(retryResponse)) {
        chrome.storage.local.set({ [SESSION_EXPIRED_KEY]: true });
      }
      return retryResponse;
    }

    if (refreshResult.invalid) {
      chrome.storage.local.set({ [SESSION_EXPIRED_KEY]: true });
    }
  }

  return response;
}

function setBadge(text, color) {
  chrome.action.setBadgeText({ text });
  if (color) {
    chrome.action.setBadgeBackgroundColor({ color });
  }
}

function formatCaptureErrorMessage(rawMessage) {
  const raw = String(rawMessage || "").trim();
  if (!raw) return "Unable to save this job. Please try again.";
  if (/not_a_job_posting|not appear to be a job posting/i.test(raw)) {
    return "Not a Job Description";
  }
  if (/insufficient credits|waiting_for_credits/i.test(raw)) {
    return "You are out of credits to save this job.";
  }
  if (
    /(\[[A-Z0-9_]{3,}\]|service|gateway|kafka|redis|postgres|exception|confidence:|detected:)/i.test(
      raw
    )
  ) {
    return "Unable to save this job. Please try again.";
  }
  return raw;
}

function saveCaptureState(state) {
  chrome.storage.local.set({ [CAPTURE_STATUS_KEY]: state });
}

async function upsertCapturedJob(entry) {
  if (!entry?.captureId) return;
  try {
    const stored = await chrome.storage.local.get([CAPTURED_JOBS_KEY]);
    const list = Array.isArray(stored?.[CAPTURED_JOBS_KEY])
      ? stored[CAPTURED_JOBS_KEY]
      : [];
    const idx = list.findIndex(
      (item) => String(item.captureId) === String(entry.captureId)
    );
    const updated =
      idx >= 0
        ? list.map((item, i) => (i === idx ? { ...item, ...entry } : item))
        : [entry, ...list].slice(0, 50);
    await chrome.storage.local.set({ [CAPTURED_JOBS_KEY]: updated });
  } catch {
    // Ignore storage errors.
  }
}

async function removeCapturedJob(captureId) {
  if (!captureId) return;
  try {
    const stored = await chrome.storage.local.get([CAPTURED_JOBS_KEY]);
    const list = Array.isArray(stored?.[CAPTURED_JOBS_KEY])
      ? stored[CAPTURED_JOBS_KEY]
      : [];
    const filtered = list.filter(
      (item) => String(item.captureId) !== String(captureId)
    );
    await chrome.storage.local.set({ [CAPTURED_JOBS_KEY]: filtered });
  } catch {
    // Ignore storage errors.
  }
}

async function pollCaptureStatus(captureId, pageTitle, userId, pageUrl) {
  const apiHost = await getApiHost();
  const terminalStatuses = new Set([
    "COMPLETED",
    "FAILED",
    "WAITING_FOR_CREDITS",
  ]);

  for (let attempt = 0; attempt < 30; attempt += 1) {
    try {
      const res = await fetchWithRefresh(
        `${apiHost}/api/v1/captures/${captureId}/status`,
        { method: "GET" }
      );
      const body = await res.json().catch(() => null);

      if (!res.ok || !body?.data) {
        await removeCapturedJob(captureId);
        saveCaptureState({
          captureId,
          pageTitle,
          pageUrl,
          extractionStatus: "FAILED",
          message: formatCaptureErrorMessage(body?.error?.message),
          updatedAt: new Date().toISOString(),
        });
        setBadge("ERR", "#DC2626");
        return;
      }

      const data = body.data;
      const status = data.extractionStatus || "PENDING";
      const isOutOfCredits = status === "WAITING_FOR_CREDITS";

      if (status === "FAILED" || isOutOfCredits) {
        await removeCapturedJob(captureId);
      } else {
        await upsertCapturedJob({
          captureId,
          userId,
          jobPostingId: data.jobPostingId ?? null,
          pageTitle,
          pageUrl,
          extractionStatus: status,
          updatedAt: data.updatedAt || new Date().toISOString(),
        });
      }

      saveCaptureState({
        captureId,
        jobPostingId: data.jobPostingId ?? null,
        pageTitle,
        pageUrl,
        extractionStatus: status,
        outOfCredits: isOutOfCredits,
        message: isOutOfCredits
          ? "You are out of credits to save this job."
          : status === "FAILED"
          ? formatCaptureErrorMessage(data.extractionErrorMessage)
          : null,
        updatedAt: data.updatedAt || new Date().toISOString(),
      });

      if (status === "COMPLETED") {
        setBadge("OK", "#059669");
        return;
      }

      if (isOutOfCredits) {
        setBadge("!", "#EA580C");
        return;
      }

      if (status === "FAILED") {
        chrome.storage.local.set({
          [CAPTURE_MINI_POPUP_KEY]: {
            triggeredAt: Date.now(),
            pageTitle,
            pageUrl,
          },
        });
        if (chrome.action?.openPopup) {
          try {
            Promise.resolve(chrome.action.openPopup()).catch(() => {});
          } catch {
            // Ignore if browser blocks programmatic popup open without gesture.
          }
        }
        setBadge("ERR", "#DC2626");
        return;
      }

      if (terminalStatuses.has(status)) return;
    } catch {
      await removeCapturedJob(captureId);
      saveCaptureState({
        captureId,
        pageTitle,
        pageUrl,
        extractionStatus: "FAILED",
        message: "Unable to connect while checking captured job status.",
        updatedAt: new Date().toISOString(),
      });
      setBadge("ERR", "#DC2626");
      return;
    }

    await new Promise((resolve) => setTimeout(resolve, 2000));
  }
}

chrome.contextMenus.onClicked.addListener(async (info, tab) => {
  if (info.menuItemId !== "save-to-applyflow" || !tab?.id) return;

  const initialTitle = tab.title || "Saved Job";
  const initialUrl = info.pageUrl || tab.url || "";
  chrome.storage.local.set({
    [CAPTURE_MINI_POPUP_KEY]: {
      triggeredAt: Date.now(),
      pageTitle: initialTitle,
      pageUrl: initialUrl,
    },
  });
  saveCaptureState({
    pageTitle: initialTitle,
    pageUrl: initialUrl,
    extractionStatus: "RECEIVED",
    message: "Capturing job to ApplyJobs...",
    updatedAt: new Date().toISOString(),
  });

  if (chrome.action?.openPopup) {
    try {
      Promise.resolve(
        tab.windowId != null
          ? chrome.action.openPopup({ windowId: tab.windowId })
          : chrome.action.openPopup()
      ).catch(() => {});
    } catch {
      // Ignore if programmatic popup open is unavailable.
    }
  }

  const stored = await chrome.storage.local.get([POPUP_STATE_KEY]);
  const userId = stored?.[POPUP_STATE_KEY]?.userProfile?.id;

  if (!userId) {
    saveCaptureState({
      extractionStatus: "FAILED",
      message: "Please sign in to ApplyJobs before saving jobs.",
      updatedAt: new Date().toISOString(),
    });
    setBadge("!", "#EA580C");
    return;
  }

  setBadge("...", "#2563EB");

  let extracted = {
    pageUrl: info.pageUrl || tab.url || "",
    pageTitle: tab.title || "Saved Job",
    rawText: "",
  };

  try {
    const results = await chrome.scripting.executeScript({
      target: { tabId: tab.id },
      func: async () => {
        const EXPAND_RE =
          /^(?:\.\.\.|…)?\s*(?:show|see|read|view)\s+(?:more|all|full(?:\s+job)?\s+description)|^(?:more\s+details|show\s+full\s+description)$/i;
        const BLOCK_RE =
          /\b(?:apply|login|sign\s*in|sign\s*up|register|share|save|jobs?|similar|related|reviews?|salaries|company|cookie|privacy|terms)\b/i;

        const clicked = new WeakSet();
        const isVisible = (el) => {
          if (!el || !el.isConnected) return false;
          const style = window.getComputedStyle(el);
          if (
            style.display === "none" ||
            style.visibility === "hidden" ||
            Number(style.opacity) === 0
          ) {
            return false;
          }
          const rect = el.getBoundingClientRect();
          return rect.width > 0 && rect.height > 0;
        };

        const clickSafeExpandButtons = () => {
          let count = 0;
          const candidates = document.querySelectorAll(
            'button, [role="button"], a'
          );
          for (const el of candidates) {
            if (clicked.has(el)) continue;
            if (el.closest("header, nav, footer")) continue;
            if (el.tagName === "A") {
              const href = (el.getAttribute("href") || "").trim();
              if (href && href !== "#" && !href.startsWith("javascript:")) {
                continue;
              }
            }
            const expanded = el.getAttribute("aria-expanded");
            if (expanded === "true") continue;

            const text = (el.innerText || el.textContent || "")
              .replace(/\s+/g, " ")
              .trim();
            if (!text || text.length > 40) continue;
            if (BLOCK_RE.test(text) || !EXPAND_RE.test(text)) continue;
            if (!isVisible(el)) continue;

            clicked.add(el);
            try {
              el.click();
              count += 1;
            } catch {
              // Ignore click errors on transient nodes.
            }
            if (count >= 10) break;
          }
          return count;
        };

        for (let pass = 0; pass < 2; pass += 1) {
          const clickedCount = clickSafeExpandButtons();
          if (clickedCount === 0) break;
          await new Promise((resolve) => setTimeout(resolve, 320));
        }

        return {
          pageUrl: window.location.href,
          pageTitle: document.title,
          rawText: document.body ? document.body.innerText : "",
        };
      },
    });
    if (results?.[0]?.result) {
      extracted = results[0].result;
    }
  } catch {
    // Fallback to tab metadata if script injection is restricted on this page.
  }

  const idempotencyKey = crypto.randomUUID();

  saveCaptureState({
    pageTitle: extracted.pageTitle,
    pageUrl: extracted.pageUrl,
    extractionStatus: "RECEIVED",
    message: "Saving job to ApplyJobs...",
    updatedAt: new Date().toISOString(),
  });

  try {
    const apiHost = await getApiHost();
    const response = await fetchWithRefresh(
      `${apiHost}/api/v1/captures?userId=${encodeURIComponent(userId)}`,
      {
        method: "POST",
        body: JSON.stringify({
          pageUrl: extracted.pageUrl,
          pageTitle: extracted.pageTitle,
          rawText: extracted.rawText,
          idempotencyKey,
          saveJob: false,
        }),
      }
    );

    const body = await response.json().catch(() => null);
    if (!response.ok || !body?.data) {
      saveCaptureState({
        pageTitle: extracted.pageTitle,
        pageUrl: extracted.pageUrl,
        extractionStatus: "FAILED",
        message: formatCaptureErrorMessage(body?.error?.message),
        updatedAt: new Date().toISOString(),
      });
      setBadge("ERR", "#DC2626");
      return;
    }

    const captureId = body.data.id ?? body.data.captureId ?? body.data.jobPostingId;
    if (!captureId) {
      saveCaptureState({
        pageTitle: extracted.pageTitle,
        extractionStatus: body.data.extractionStatus || "COMPLETED",
        updatedAt: new Date().toISOString(),
      });
      setBadge("OK", "#059669");
      return;
    }

    await upsertCapturedJob({
      captureId,
      userId,
      jobPostingId: body.data.jobPostingId ?? null,
      pageTitle: extracted.pageTitle,
      pageUrl: extracted.pageUrl,
      extractionStatus: body.data.extractionStatus || "RECEIVED",
      createdAt: new Date().toISOString(),
      updatedAt: new Date().toISOString(),
    });

    await pollCaptureStatus(
      captureId,
      extracted.pageTitle,
      userId,
      extracted.pageUrl
    );
  } catch {
    saveCaptureState({
      pageTitle: extracted.pageTitle,
      extractionStatus: "FAILED",
      message: "Unable to connect right now. Please try again.",
      updatedAt: new Date().toISOString(),
    });
    setBadge("ERR", "#DC2626");
  }
});

chrome.runtime.onMessage?.addListener((message, sender, sendResponse) => {
  if (message?.type === "CLOSE_CURRENT_TAB" && sender?.tab?.id) {
    chrome.tabs.remove(sender.tab.id).catch(() => {});
    sendResponse({ ok: true });
    return false;
  }

  if (message?.type !== "OPEN_HOSTED_CHECKOUT" || !message?.url || !message?.payload) {
    return undefined;
  }

  (async () => {
    try {
      const tab = await chrome.tabs.create({ url: message.url });
      if (!tab?.id) {
        sendResponse({ ok: false });
        return;
      }

      const targetTabId = tab.id;
      let injected = false;

      const injectPayload = async () => {
        if (injected) return;
        injected = true;
        try {
          await chrome.scripting.executeScript({
            target: { tabId: targetTabId },
            func: (data) => {
              window.sessionStorage.setItem(
                "applyflow_checkout_payload",
                JSON.stringify(data)
              );
              if (!window.__applyflowCloseBridgeInstalled) {
                window.__applyflowCloseBridgeInstalled = true;
                window.addEventListener("message", (event) => {
                  if (
                    event.source === window &&
                    event.data?.type === "APPLYFLOW_CLOSE_TAB"
                  ) {
                    chrome.runtime.sendMessage({ type: "CLOSE_CURRENT_TAB" });
                  }
                });
              }
              window.dispatchEvent(new CustomEvent("applyflow:checkout-ready"));
            },
            args: [message.payload],
          });
        } catch {
          // Ignore if tab was closed before load completed.
        }
      };

      const handleUpdated = (tabId, changeInfo) => {
        if (tabId === targetTabId && changeInfo.status === "complete") {
          chrome.tabs.onUpdated.removeListener(handleUpdated);
          injectPayload();
        }
      };

      chrome.tabs.onUpdated.addListener(handleUpdated);
      // Fallback in case the tab completed before listener attached
      setTimeout(() => {
        chrome.tabs.get(targetTabId, (currentTab) => {
          if (chrome.runtime.lastError || !currentTab) return;
          if (currentTab.status === "complete") {
            chrome.tabs.onUpdated.removeListener(handleUpdated);
            injectPayload();
          }
        });
      }, 600);

      sendResponse({ ok: true, tabId: targetTabId });
    } catch {
      sendResponse({ ok: false });
    }
  })();

  return true;
});
