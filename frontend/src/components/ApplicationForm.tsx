import { useRef, useState, type FormEvent } from 'react';
import { APPLICATION_SOURCES, STATUSES, type Application, type ApplicationInput, type ApplicationSource, type ApplicationStatus } from '../api/types';
import { statusLabel } from '../lib';
import { Field } from './Field';

export interface ApplicationFormValues {
  company: string;
  roleTitle: string;
  status: ApplicationStatus;
  jobUrl: string;
  location: string;
  salaryMin: string;
  salaryMax: string;
  appliedDate: string;
  nextFollowUpDate: string;
  notes: string;
  tags: string;
  source: ApplicationSource;
}

export const emptyApplicationValues: ApplicationFormValues = {
  company: '',
  roleTitle: '',
  status: 'WISHLIST',
  jobUrl: '',
  location: '',
  salaryMin: '',
  salaryMax: '',
  appliedDate: '',
  nextFollowUpDate: '',
  notes: '',
  tags: '',
  source: 'MANUAL',
};

export function toFormValues(a: Application): ApplicationFormValues {
  return {
    company: a.company,
    roleTitle: a.roleTitle,
    status: a.status,
    jobUrl: a.jobUrl ?? '',
    location: a.location ?? '',
    salaryMin: a.salaryMin?.toString() ?? '',
    salaryMax: a.salaryMax?.toString() ?? '',
    appliedDate: a.appliedDate ?? '',
    nextFollowUpDate: a.nextFollowUpDate ?? '',
    notes: a.notes ?? '',
    tags: a.tags.join(', '),
    source: a.source,
  };
}

const MAX_INT = 2_147_483_647;

/** Returns a map of field name -> message. Empty map means valid. Mirrors the backend's rules. */
export function validateApplication(v: ApplicationFormValues): Record<string, string> {
  const errors: Record<string, string> = {};
  if (!v.company.trim()) errors.company = 'Company is required';
  else if (v.company.trim().length > 150) errors.company = 'Company must be 150 characters or fewer';

  if (!v.roleTitle.trim()) errors.roleTitle = 'Role title is required';
  else if (v.roleTitle.trim().length > 150) errors.roleTitle = 'Role title must be 150 characters or fewer';

  if (v.jobUrl.trim() && !/^https?:\/\/\S+$/i.test(v.jobUrl.trim())) {
    errors.jobUrl = 'Enter a full URL starting with http:// or https://';
  } else if (v.jobUrl.trim().length > 500) {
    errors.jobUrl = 'URL must be 500 characters or fewer';
  }

  if (v.location.trim().length > 150) errors.location = 'Location must be 150 characters or fewer';

  for (const key of ['salaryMin', 'salaryMax'] as const) {
    const raw = v[key].trim();
    if (raw && (!/^\d+$/.test(raw) || Number(raw) > MAX_INT)) {
      errors[key] = 'Enter a whole number, 0 or greater';
    }
  }
  if (!errors.salaryMin && !errors.salaryMax && v.salaryMin.trim() && v.salaryMax.trim()
      && Number(v.salaryMin) > Number(v.salaryMax)) {
    errors.salaryMax = 'Maximum must be at least the minimum';
  }

  if (v.appliedDate && v.nextFollowUpDate && v.nextFollowUpDate < v.appliedDate) {
    errors.nextFollowUpDate = 'Follow-up must be on or after the applied date';
  }
  const tags = v.tags.split(',').map((tag) => tag.trim()).filter(Boolean);
  if (tags.length > 20) errors.tags = 'Use 20 tags or fewer';
  else if (tags.some((tag) => tag.length > 40)) errors.tags = 'Each tag must be 40 characters or fewer';

  if (v.notes.length > 2000) errors.notes = 'Notes must be 2000 characters or fewer';
  return errors;
}

export function toInput(v: ApplicationFormValues): ApplicationInput {
  const text = (s: string) => (s.trim() === '' ? null : s.trim());
  const num = (s: string) => (s.trim() === '' ? null : Number(s));
  return {
    company: v.company.trim(),
    roleTitle: v.roleTitle.trim(),
    status: v.status,
    jobUrl: text(v.jobUrl),
    location: text(v.location),
    salaryMin: num(v.salaryMin),
    salaryMax: num(v.salaryMax),
    appliedDate: text(v.appliedDate),
    nextFollowUpDate: text(v.nextFollowUpDate),
    notes: text(v.notes),
    tags: [...new Set(v.tags.split(',').map((tag) => tag.trim()).filter(Boolean))],
    source: v.source,
  };
}

interface Props {
  initial?: ApplicationFormValues;
  submitLabel: string;
  submitting?: boolean;
  /** field errors returned by the server (400), shown next to the matching fields */
  serverErrors?: Record<string, string>;
  onSubmit: (input: ApplicationInput) => void;
  onCancel?: () => void;
}

export function ApplicationForm({ initial = emptyApplicationValues, submitLabel, submitting, serverErrors, onSubmit, onCancel }: Props) {
  const [values, setValues] = useState<ApplicationFormValues>(initial);
  const [clientErrors, setClientErrors] = useState<Record<string, string>>({});
  const [submitted, setSubmitted] = useState(false);
  const formRef = useRef<HTMLFormElement>(null);

  const errors = { ...serverErrors, ...clientErrors };

  function set<K extends keyof ApplicationFormValues>(key: K, value: ApplicationFormValues[K]) {
    const next = { ...values, [key]: value };
    setValues(next);
    if (submitted) setClientErrors(validateApplication(next)); // live feedback once the user has tried to submit
  }

  function handleSubmit(e: FormEvent) {
    e.preventDefault();
    const found = validateApplication(values);
    setSubmitted(true);
    setClientErrors(found);
    if (Object.keys(found).length > 0) {
      requestAnimationFrame(() => formRef.current?.querySelector<HTMLElement>('[aria-invalid="true"]')?.focus());
      return;
    }
    onSubmit(toInput(values));
  }

  return (
    <form ref={formRef} onSubmit={handleSubmit} noValidate className="form-grid" aria-label="Application form">
      <Field id="company" label="Company" required error={errors.company}>
        {(aria) => (
          <input {...aria} type="text" value={values.company} onChange={(e) => set('company', e.target.value)} autoComplete="organization" />
        )}
      </Field>
      <Field id="roleTitle" label="Role title" required error={errors.roleTitle}>
        {(aria) => (
          <input {...aria} type="text" value={values.roleTitle} onChange={(e) => set('roleTitle', e.target.value)} autoComplete="organization-title" />
        )}
      </Field>
      <Field id="status" label="Status" required error={errors.status}>
        {(aria) => (
          <select {...aria} value={values.status} onChange={(e) => set('status', e.target.value as ApplicationStatus)}>
            {STATUSES.map((s) => (
              <option key={s} value={s}>
                {statusLabel(s)}
              </option>
            ))}
          </select>
        )}
      </Field>
      <Field id="source" label="Application source" required error={errors.source}>
        {(aria) => (
          <select {...aria} value={values.source} onChange={(e) => set('source', e.target.value as ApplicationSource)}>
            {APPLICATION_SOURCES.map((source) => <option key={source} value={source}>{source[0] + source.slice(1).toLowerCase()}</option>)}
          </select>
        )}
      </Field>
      <Field id="tags" label="Tags" error={errors.tags} hint="Separate up to 20 tags with commas">
        {(aria) => <input {...aria} value={values.tags} onChange={(e) => set('tags', e.target.value)} placeholder="Java, referral, remote" />}
      </Field>
      <Field id="location" label="Location" error={errors.location}>
        {(aria) => <input {...aria} type="text" value={values.location} onChange={(e) => set('location', e.target.value)} />}
      </Field>
      <Field id="jobUrl" label="Job posting URL" error={errors.jobUrl} hint="Optional. Must start with http:// or https://">
        {(aria) => <input {...aria} type="url" inputMode="url" value={values.jobUrl} onChange={(e) => set('jobUrl', e.target.value)} />}
      </Field>
      <div className="form-row">
        <Field id="salaryMin" label="Salary minimum" error={errors.salaryMin}>
          {(aria) => <input {...aria} type="text" inputMode="numeric" value={values.salaryMin} onChange={(e) => set('salaryMin', e.target.value)} />}
        </Field>
        <Field id="salaryMax" label="Salary maximum" error={errors.salaryMax}>
          {(aria) => <input {...aria} type="text" inputMode="numeric" value={values.salaryMax} onChange={(e) => set('salaryMax', e.target.value)} />}
        </Field>
      </div>
      <div className="form-row">
        <Field id="appliedDate" label="Applied date" error={errors.appliedDate}>
          {(aria) => <input {...aria} type="date" value={values.appliedDate} onChange={(e) => set('appliedDate', e.target.value)} />}
        </Field>
        <Field id="nextFollowUpDate" label="Next follow-up date" error={errors.nextFollowUpDate}>
          {(aria) => <input {...aria} type="date" value={values.nextFollowUpDate} onChange={(e) => set('nextFollowUpDate', e.target.value)} />}
        </Field>
      </div>
      <Field id="notes" label="Notes" error={errors.notes}>
        {(aria) => <textarea {...aria} rows={5} value={values.notes} onChange={(e) => set('notes', e.target.value)} />}
      </Field>
      <div className="form-actions">
        <button type="submit" className="btn btn-primary" disabled={submitting}>
          {submitting ? 'Saving…' : submitLabel}
        </button>
        {onCancel && (
          <button type="button" className="btn" onClick={onCancel}>
            Cancel
          </button>
        )}
      </div>
    </form>
  );
}
