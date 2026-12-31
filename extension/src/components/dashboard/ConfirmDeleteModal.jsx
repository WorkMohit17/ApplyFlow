import { useEffect } from "react";
import { createPortal } from "react-dom";
import { scrollDashboardToTop } from "../../utils/scroll.js";

export default function ConfirmDeleteModal({
  isOpen,
  title = "Are you sure?",
  message = "This action cannot be undone.",
  isDeleting = false,
  onCancel,
  onConfirm,
}) {
  useEffect(() => {
    if (isOpen) {
      scrollDashboardToTop();
    }
  }, [isOpen]);

  if (!isOpen || typeof document === "undefined") return null;

  return createPortal(
    <div
      className="modal-backdrop"
      role="dialog"
      aria-modal="true"
      aria-labelledby="confirm-delete-title"
    >
      <div className="modal-card">
        <div className="modal-icon" aria-hidden="true">
          <svg viewBox="0 0 24 24" fill="none">
            <path
              d="M12 9V13M12 17H12.01M10.29 3.86L1.82 18A2 2 0 0 0 3.53 21H20.47A2 2 0 0 0 22.18 18L13.71 3.86A2 2 0 0 0 10.29 3.86Z"
              stroke="#DC2626"
              strokeWidth="2"
              strokeLinecap="round"
              strokeLinejoin="round"
            />
          </svg>
        </div>

        <h3 id="confirm-delete-title" className="modal-title">
          {title}
        </h3>
        <p className="modal-message">{message}</p>

        <div className="modal-actions">
          <button
            type="button"
            className="btn-modal-cancel"
            onClick={onCancel}
            disabled={isDeleting}
          >
            No, Keep it
          </button>
          <button
            type="button"
            className="btn-modal-confirm"
            onClick={onConfirm}
            disabled={isDeleting}
          >
            {isDeleting ? "Deleting..." : "Yes, Delete"}
          </button>
        </div>
      </div>
    </div>,
    document.body
  );
}
