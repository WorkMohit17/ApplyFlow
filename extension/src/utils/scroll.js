/**
 * Smoothly scrolls the dashboard content area and window to the top.
 */
export function scrollDashboardToTop() {
  if (typeof document !== "undefined") {
    const container = document.querySelector(".dashboard-content");
    if (container) {
      container.scrollTo({ top: 0, behavior: "smooth" });
    }
  }
  if (typeof window !== "undefined") {
    window.scrollTo({ top: 0, behavior: "smooth" });
  }
}
