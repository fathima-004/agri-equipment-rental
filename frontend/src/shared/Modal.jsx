import { useEffect, useRef } from 'react';

/** Accessible dialog built on <dialog>: Esc and the close button both call onClose. */
export function Modal({ title, onClose, children, footer, wide = false }) {
  const ref = useRef(null);
  useEffect(() => {
    const dialog = ref.current;
    if (dialog && !dialog.open) dialog.showModal();
    return () => { if (dialog?.open) dialog.close(); };
  }, []);
  return <dialog ref={ref} className={'app-modal' + (wide ? ' wide' : '')} aria-label={title}
    onCancel={event => { event.preventDefault(); onClose(); }}
    onClick={event => { if (event.target === ref.current) onClose(); }}>
    <div className="app-modal-inner">
      <header className="app-modal-head">
        <h2>{title}</h2>
        <button type="button" className="icon-button" onClick={onClose} aria-label="Close">✕</button>
      </header>
      <div className="app-modal-body">{children}</div>
      {footer && <footer className="app-modal-foot">{footer}</footer>}
    </div>
  </dialog>;
}
