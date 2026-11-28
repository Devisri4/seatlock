// Shared design system: cards, badges, headers, notices, empty and loading states.
// Every page builds on these so the whole app looks consistent.
import { Link } from 'react-router-dom';
import { AlertCircle, CheckCircle2, Info } from 'lucide-react';

export function Card({ className = '', children, ...rest }) {
  return (
    <div className={`card ${className}`} {...rest}>
      {children}
    </div>
  );
}

const BADGE_TONES = {
  neutral: 'bg-ink-700 text-gray-300 ring-ink-500',
  brand: 'bg-brand-500/15 text-brand-200 ring-brand-400/30',
  accent: 'bg-accent-500/15 text-accent-200 ring-accent-400/30',
  green: 'bg-emerald-500/15 text-emerald-300 ring-emerald-400/30',
  amber: 'bg-amber-500/15 text-amber-200 ring-amber-400/30',
  red: 'bg-red-500/15 text-red-300 ring-red-400/30',
};

export function Badge({ tone = 'neutral', className = '', children, ...rest }) {
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-md px-2 py-0.5 text-xs font-medium ring-1 ring-inset ${BADGE_TONES[tone]} ${className}`}
      {...rest}
    >
      {children}
    </span>
  );
}

/** Page title block: eyebrow, big heading, one line of explanation. */
export function PageHeader({ eyebrow, title, description, actions }) {
  return (
    <div className="mb-8 flex flex-col gap-4 sm:flex-row sm:items-end sm:justify-between">
      <div className="max-w-2xl">
        {eyebrow && <p className="eyebrow mb-3">{eyebrow}</p>}
        <h1 className="text-3xl font-bold text-white sm:text-4xl">{title}</h1>
        {description && <p className="mt-3 text-base text-gray-400">{description}</p>}
      </div>
      {actions && <div className="flex shrink-0 gap-3">{actions}</div>}
    </div>
  );
}

/** Section header for long pages: eyebrow with a rule, heading, optional "view all" link. */
export function SectionHeader({ id, eyebrow, title, description, linkTo, linkLabel = 'View all' }) {
  return (
    <div className="mb-8 flex flex-col gap-4 md:flex-row md:items-end md:justify-between">
      <div className="max-w-2xl">
        <p className="eyebrow flex items-center gap-3">
          <span aria-hidden="true" className="h-px w-8 bg-accent-400/60" />
          {eyebrow}
        </p>
        <h2 id={id} className="mt-3 text-2xl font-bold text-white sm:text-3xl">
          {title}
        </h2>
        {description && <p className="mt-2 text-sm text-gray-400">{description}</p>}
      </div>
      {linkTo && (
        <Link to={linkTo} className="group inline-flex items-center gap-3 text-xs font-semibold uppercase tracking-[0.18em] text-gray-300 hover:text-white">
          {linkLabel}
          <span aria-hidden="true" className="h-px w-8 bg-gray-400 transition-all duration-300 group-hover:w-12" />
        </Link>
      )}
    </div>
  );
}

const NOTICE_STYLES = {
  error: { box: 'border-red-500/30 bg-red-500/10 text-red-200', icon: AlertCircle },
  success: { box: 'border-emerald-500/30 bg-emerald-500/10 text-emerald-200', icon: CheckCircle2 },
  info: { box: 'border-accent-400/30 bg-accent-500/10 text-accent-100', icon: Info },
};

export function Notice({ type = 'info', children }) {
  if (!children) return null;
  const { box, icon: Icon } = NOTICE_STYLES[type];
  return (
    <p role={type === 'error' ? 'alert' : 'status'} className={`flex items-start gap-2 rounded-xl border px-4 py-3 text-sm ${box}`}>
      <Icon className="mt-0.5 h-4 w-4 shrink-0" aria-hidden="true" />
      <span>{children}</span>
    </p>
  );
}

export function EmptyState({ icon: Icon, title, text, action }) {
  return (
    <div className="rounded-2xl border border-dashed border-ink-500 bg-ink-900/60 px-6 py-16 text-center">
      {Icon && (
        <div className="relative mx-auto flex h-16 w-16 items-center justify-center">
          <span className="absolute inset-0 rounded-full bg-brand-500/10" aria-hidden="true" />
          <span className="absolute inset-2 rounded-full bg-brand-500/15" aria-hidden="true" />
          <Icon className="relative h-7 w-7 text-brand-300" aria-hidden="true" />
        </div>
      )}
      <h2 className="mt-5 text-base font-semibold text-white">{title}</h2>
      {text && <p className="mx-auto mt-1.5 max-w-sm text-sm text-gray-400">{text}</p>}
      {action && <div className="mt-6 flex justify-center">{action}</div>}
    </div>
  );
}

export function Skeleton({ className = '' }) {
  return <div className={`animate-pulse rounded-md bg-ink-700 ${className}`} aria-hidden="true" />;
}

/** Labelled form field with an error message under it. */
export function Field({ label, id, error, hint, ...inputProps }) {
  return (
    <div>
      <label htmlFor={id} className="mb-1.5 block text-sm font-medium text-gray-300">
        {label}
      </label>
      <input id={id} className={`input ${error ? 'border-red-500/60' : ''}`} aria-invalid={Boolean(error)}
        aria-describedby={error ? `${id}-error` : hint ? `${id}-hint` : undefined} {...inputProps} />
      {error ? (
        <p id={`${id}-error`} className="mt-1.5 text-xs text-red-300">{error}</p>
      ) : (
        hint && <p id={`${id}-hint`} className="mt-1.5 text-xs text-gray-500">{hint}</p>
      )}
    </div>
  );
}
