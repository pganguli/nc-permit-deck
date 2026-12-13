import type { ComponentChildren, HTMLAttributes } from 'preact';
import { useEffect, useRef } from 'preact/hooks';

export const plural = (n: number, one: string, other: string) => (n === 1 ? one : other).replaceAll('%d', String(n));

const dateFmt = new Intl.DateTimeFormat(undefined, { dateStyle: 'medium' });
const dateTimeFmt = new Intl.DateTimeFormat(undefined, { dateStyle: 'medium', timeStyle: 'short' });
export const formatDate = (ms: number) => dateFmt.format(ms);
export const formatDateTime = (ms: number) => dateTimeFmt.format(ms);

export function formatSeconds(total: number): string {
  const m = Math.floor(total / 60);
  const s = total % 60;
  return `${String(m).padStart(2, '0')}:${String(s).padStart(2, '0')}`;
}

/**
 * A modal built on <dialog>, which gives focus trapping, Escape to close, and an inert page for
 * free. `variant="sheet"` docks it to the bottom on small screens.
 */
export function Dialog({
  open,
  onClose,
  title,
  children,
  actions,
  variant = 'alert',
  labelledBy,
}: {
  open: boolean;
  onClose: () => void;
  title: ComponentChildren;
  children?: ComponentChildren;
  actions?: ComponentChildren;
  variant?: 'alert' | 'sheet';
  labelledBy?: string;
}) {
  const ref = useRef<HTMLDialogElement>(null);
  const titleId = labelledBy ?? 'dialog-title';
  useEffect(() => {
    const el = ref.current;
    if (!el) return;
    if (open && !el.open) el.showModal?.();
    if (!open && el.open) el.close();
  }, [open]);
  if (!open) return null;
  return (
    <dialog
      ref={ref}
      class={`dialog dialog-${variant}`}
      aria-labelledby={titleId}
      onCancel={(e) => {
        e.preventDefault();
        onClose();
      }}
      onClick={(e) => {
        // A click on the backdrop lands on the <dialog> element itself.
        if (e.target === ref.current) onClose();
      }}
    >
      <div class="dialog-body">
        <h2 id={titleId} class="dialog-title">
          {title}
        </h2>
        {children}
        {actions && <div class="dialog-actions">{actions}</div>}
      </div>
    </dialog>
  );
}

export function ProgressBar({ value, color, label, thick }: { value: number; color?: string; label: string; thick?: boolean }) {
  const pct = Math.max(0, Math.min(1, value)) * 100;
  return (
    <div
      class={`progress${thick ? ' progress-thick' : ''}`}
      role="progressbar"
      aria-label={label}
      aria-valuemin={0}
      aria-valuemax={100}
      aria-valuenow={Math.round(pct)}
    >
      <div class="progress-fill" style={{ width: `${pct}%`, background: color }} />
    </div>
  );
}

export function Card({ children, class: cls = '', ...rest }: HTMLAttributes<HTMLDivElement>) {
  return (
    <div class={`card ${cls}`} {...rest}>
      {children}
    </div>
  );
}

export function Spinner() {
  return <div class="spinner" role="status" aria-label="Loading" />;
}
