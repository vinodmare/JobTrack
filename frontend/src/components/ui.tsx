import { useEffect, useId, useRef, type ButtonHTMLAttributes, type HTMLAttributes, type InputHTMLAttributes, type ReactNode, type SelectHTMLAttributes } from 'react';
import { EmptyState, ErrorState, Loading } from './StateViews';
import { Pagination } from './Pagination';
import { ToastProvider, useToast } from './Toast';

type ButtonVariant = 'primary' | 'secondary' | 'danger' | 'ghost';
type ButtonProps = ButtonHTMLAttributes<HTMLButtonElement> & { variant?: ButtonVariant; size?: 'regular' | 'large' };

export function Button({ variant = 'secondary', size = 'regular', className = '', ...props }: ButtonProps) {
  return <button {...props} className={`btn${variant === 'primary' ? ' btn-primary' : variant === 'danger' ? ' btn-danger' : variant === 'ghost' ? ' btn-ghost' : ''}${size === 'large' ? ' btn-large' : ''}${className ? ` ${className}` : ''}`} />;
}

type InputProps = InputHTMLAttributes<HTMLInputElement> & { label: string; error?: string; hint?: string };

export function TextInput({ label, error, hint, id: suppliedId, ...props }: InputProps) {
  const generatedId = useId();
  const id = suppliedId ?? generatedId;
  const hintId = `${id}-hint`;
  const errorId = `${id}-error`;
  const describedBy = [hint ? hintId : null, error ? errorId : null].filter(Boolean).join(' ') || undefined;
  return <div className={`field${error ? ' field-invalid' : ''}`}>
    <label htmlFor={id}>{label}{props.required && <span className="required" aria-hidden="true"> *</span>}</label>
    <input {...props} id={id} aria-invalid={Boolean(error)} aria-describedby={describedBy} />
    {hint && <p id={hintId} className="hint">{hint}</p>}{error && <p id={errorId} className="field-error">{error}</p>}
  </div>;
}

interface SelectInputProps extends SelectHTMLAttributes<HTMLSelectElement> {
  label: string;
  options: Array<{ value: string; label: string }>;
  error?: string;
}

export function SelectInput({ label, options, error, id: suppliedId, ...props }: SelectInputProps) {
  const generatedId = useId();
  const id = suppliedId ?? generatedId;
  const errorId = `${id}-error`;
  return <div className={`field${error ? ' field-invalid' : ''}`}>
    <label htmlFor={id}>{label}{props.required && <span className="required" aria-hidden="true"> *</span>}</label>
    <select {...props} id={id} aria-invalid={Boolean(error)} aria-describedby={error ? errorId : undefined}>
      {options.map((option) => <option key={option.value} value={option.value}>{option.label}</option>)}
    </select>
    {error && <p id={errorId} className="field-error">{error}</p>}
  </div>;
}

export function Card({ children, className = '', ...props }: HTMLAttributes<HTMLElement>) {
  return <section {...props} className={`card${className ? ` ${className}` : ''}`}>{children}</section>;
}

export function Badge({ children, tone = 'neutral', className = '' }: { children: ReactNode; tone?: 'neutral' | 'blue' | 'teal' | 'green' | 'amber' | 'red' | 'purple'; className?: string }) {
  return <span className={`ui-badge tone-${tone}${className ? ` ${className}` : ''}`}>{children}</span>;
}

interface OverlayProps {
  open: boolean;
  title: string;
  onClose: () => void;
  children: ReactNode;
  className?: string;
}

function Overlay({ open, title, onClose, children, className = '' }: OverlayProps) {
  const titleId = useId();
  const surfaceRef = useRef<HTMLDivElement>(null);
  useEffect(() => {
    if (!open) return;
    const oldOverflow = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    const onKey = (event: KeyboardEvent) => { if (event.key === 'Escape') onClose(); };
    document.addEventListener('keydown', onKey);
    surfaceRef.current?.focus();
    return () => { document.body.style.overflow = oldOverflow; document.removeEventListener('keydown', onKey); };
  }, [open, onClose]);
  if (!open) return null;
  return <div className={`ui-overlay ${className}`} onMouseDown={(event) => { if (event.target === event.currentTarget) onClose(); }}>
    <section ref={surfaceRef} role="dialog" aria-modal="true" aria-labelledby={titleId} tabIndex={-1} className="ui-overlay-panel">
      <header><h2 id={titleId}>{title}</h2><button type="button" className="icon-button" onClick={onClose} aria-label="Close">×</button></header>
      <div className="ui-overlay-content">{children}</div>
    </section>
  </div>;
}

export function Modal(props: OverlayProps) { return <Overlay {...props} className={`ui-modal ${props.className ?? ''}`} />; }
export function Drawer(props: OverlayProps) { return <Overlay {...props} className={`ui-drawer ${props.className ?? ''}`} />; }

export function Tabs({ tabs, value, onChange, label = 'Page sections' }: { tabs: Array<{ value: string; label: string }>; value: string; onChange: (value: string) => void; label?: string }) {
  return <div className="ui-tabs" role="tablist" aria-label={label}>
    {tabs.map((tab) => <button type="button" role="tab" aria-selected={tab.value === value} tabIndex={tab.value === value ? 0 : -1} key={tab.value} onClick={() => onChange(tab.value)}>{tab.label}</button>)}
  </div>;
}

export function DataTable<T>({ rows, columns, rowKey, caption }: { rows: T[]; columns: Array<{ key: string; label: string; render: (row: T) => ReactNode }>; rowKey: (row: T) => string | number; caption: string }) {
  return <div className="table-wrap"><table><caption className="visually-hidden">{caption}</caption><thead><tr>{columns.map((column) => <th scope="col" key={column.key}>{column.label}</th>)}</tr></thead>
    <tbody>{rows.map((row) => <tr key={rowKey(row)}>{columns.map((column, index) => <td key={column.key}>{index === 0 ? <strong>{column.render(row)}</strong> : column.render(row)}</td>)}</tr>)}</tbody>
  </table></div>;
}

export function Skeleton({ width, height = 16, className = '' }: { width?: number | string; height?: number | string; className?: string }) {
  return <span aria-hidden="true" className={`skeleton${className ? ` ${className}` : ''}`} style={{ width, height }} />;
}

export { EmptyState, ErrorState, Loading, Pagination, ToastProvider, useToast };
