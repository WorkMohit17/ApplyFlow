const POPUP_STATE_KEY = "applyflow_popup_state";

export async function loadPopupState() {
  if (typeof chrome !== "undefined" && chrome.storage?.local) {
    return new Promise((resolve) => {
      chrome.storage.local.get([POPUP_STATE_KEY], (result) => {
        resolve(result[POPUP_STATE_KEY] || null);
      });
    });
  }

  try {
    const raw = window.localStorage.getItem(POPUP_STATE_KEY);
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

export function savePopupState(state) {
  if (typeof chrome !== "undefined" && chrome.storage?.local) {
    chrome.storage.local.set({ [POPUP_STATE_KEY]: state });
    return;
  }

  try {
    window.localStorage.setItem(POPUP_STATE_KEY, JSON.stringify(state));
  } catch {
    // Ignore storage quota errors in fallback mode.
  }
}
