import { useEffect, useRef } from 'react';

/** Accessible dialog built on <dialog>: Esc and the close button both call onClose. */
export function Modal({ title, onClose, children, footer, wide = false }) {
  const ref = useRef(null);
  useEffect(() => {
    const dialog = ref.current;
    if (dialog && !dialog.open) dialog.showModal();
    return () => { if (dialog?.open) dialog.close(); };
  }, []);
  return <dialog ref={ref} className={'staff-modal' + (wide ? ' wide' : '')} aria-label={title}
    onCancel={event => { event.preventDefault(); onClose(); }}
    onClick={event => { if (event.target === ref.current) onClose(); }}>
    <div className="staff-modal-inner">
      <header className="staff-modal-head">
        <h2>{title}</h2>
        <button type="button" className="icon-button" onClick={onClose} aria-label="Close">✕</button>
      </header>
      <div className="staff-modal-body">{children}</div>
      {footer && <footer className="staff-modal-foot">{footer}</footer>}
    </div>
  </dialog>;
}
