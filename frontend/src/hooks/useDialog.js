import { useEffect, useRef } from 'react';

const FOCUSABLE_SELECTOR = 'button, a[href], input, select, textarea, [tabindex]';

export function useDialog(onClose, enabled = true) {
  const dialogRef = useRef(null);
  const closeRef = useRef(onClose);
  closeRef.current = onClose;

  useEffect(() => {
    const previousActive = document.activeElement;
    const dialog = dialogRef.current;
    if (!enabled || !dialog) {
      return undefined;
    }

    const getFocusable = () =>
      [...dialog.querySelectorAll(FOCUSABLE_SELECTOR)].filter(
        (el) => !el.disabled && el.tabIndex >= 0 && el.getClientRects().length > 0
      );

    (getFocusable()[0] || dialog).focus();

    const handleKeyDown = (event) => {
      const modals = document.querySelectorAll('[aria-modal="true"]');
      if (modals[modals.length - 1] !== dialog) {
        return;
      }

      if (event.key === 'Escape') {
        event.preventDefault();
        closeRef.current?.();
        return;
      }

      if (event.key === 'Tab') {
        const elements = getFocusable();
        if (elements.length === 0) {
          event.preventDefault();
          return;
        }
        const first = elements[0];
        const last = elements[elements.length - 1];
        if (event.shiftKey && document.activeElement === first) {
          event.preventDefault();
          last.focus();
        } else if (!event.shiftKey && document.activeElement === last) {
          event.preventDefault();
          first.focus();
        }
      }
    };

    dialog.addEventListener('keydown', handleKeyDown);
    return () => {
      dialog.removeEventListener('keydown', handleKeyDown);
      if (previousActive?.isConnected) {
        previousActive.focus();
      }
    };
  }, [enabled]);

  return dialogRef;
}
