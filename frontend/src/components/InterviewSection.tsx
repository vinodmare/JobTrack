import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import { useState, type FormEvent } from 'react';
import { interviewService } from '../api/applications';
import { getErrorMessage, getFieldErrors } from '../api/client';
import { INTERVIEW_TYPES, type Interview, type InterviewInput, type InterviewType } from '../api/types';
import { formatDateTime, fromLocalInput, statusLabel, toLocalInput } from '../lib';
import { ConfirmButton } from './ConfirmButton';
import { Field } from './Field';
import { EmptyState, ErrorState, Loading } from './StateViews';
import { useToast } from './Toast';

interface FormValues {
  type: InterviewType;
  scheduledAt: string; // datetime-local value
  notes: string;
  outcome: string;
}

const blank: FormValues = { type: 'PHONE', scheduledAt: '', notes: '', outcome: '' };

function validate(v: FormValues): Record<string, string> {
  const errors: Record<string, string> = {};
  if (!v.scheduledAt || Number.isNaN(new Date(v.scheduledAt).getTime())) errors.scheduledAt = 'Date and time are required';
  if (v.notes.length > 2000) errors.notes = 'Notes must be 2000 characters or fewer';
  if (v.outcome.length > 500) errors.outcome = 'Outcome must be 500 characters or fewer';
  return errors;
}

export function InterviewSection({ applicationId }: { applicationId: number }) {
  const queryClient = useQueryClient();
  const toast = useToast();
  const key = ['interviews', applicationId];

  const [editing, setEditing] = useState<Interview | null>(null);
  const [adding, setAdding] = useState(false);
  const [values, setValues] = useState<FormValues>(blank);
  const [errors, setErrors] = useState<Record<string, string>>({});

  const query = useQuery({ queryKey: key, queryFn: () => interviewService.list(applicationId) });

  const save = useMutation({
    mutationFn: (input: InterviewInput) =>
      editing ? interviewService.update(applicationId, editing.id, input) : interviewService.create(applicationId, input),
    onSuccess: () => {
      toast.success(editing ? 'Interview updated' : 'Interview added');
      queryClient.invalidateQueries({ queryKey: key });
      close();
    },
    onError: (e) => {
      setErrors(getFieldErrors(e));
      toast.error(getErrorMessage(e, 'Could not save the interview'));
    },
  });

  const remove = useMutation({
    mutationFn: (id: number) => interviewService.remove(applicationId, id),
    onSuccess: () => {
      toast.success('Interview deleted');
      queryClient.invalidateQueries({ queryKey: key });
    },
    onError: (e) => toast.error(getErrorMessage(e, 'Could not delete the interview')),
  });

  function openAdd() {
    setEditing(null);
    setValues(blank);
    setErrors({});
    setAdding(true);
  }

  function openEdit(i: Interview) {
    setEditing(i);
    setValues({ type: i.type, scheduledAt: toLocalInput(i.scheduledAt), notes: i.notes ?? '', outcome: i.outcome ?? '' });
    setErrors({});
    setAdding(true);
  }

  function close() {
    setAdding(false);
    setEditing(null);
    setErrors({});
  }

  function submit(e: FormEvent) {
    e.preventDefault();
    const found = validate(values);
    setErrors(found);
    if (Object.keys(found).length > 0) return;
    save.mutate({
      type: values.type,
      scheduledAt: fromLocalInput(values.scheduledAt),
      notes: values.notes.trim() || null,
      outcome: values.outcome.trim() || null,
    });
  }

  return (
    <section aria-labelledby="interviews-heading" className="card">
      <div className="section-head">
        <h2 id="interviews-heading">Interviews</h2>
        {!adding && (
          <button type="button" className="btn btn-primary" onClick={openAdd}>
            Add interview
          </button>
        )}
      </div>

      {adding && (
        <form onSubmit={submit} noValidate className="form-grid inline-form" aria-label={editing ? 'Edit interview' : 'Add interview'}>
          <div className="form-row">
            <Field id="interview-type" label="Type" required>
              {(aria) => (
                <select {...aria} value={values.type} onChange={(e) => setValues({ ...values, type: e.target.value as InterviewType })}>
                  {INTERVIEW_TYPES.map((t) => (
                    <option key={t} value={t}>
                      {statusLabel(t)}
                    </option>
                  ))}
                </select>
              )}
            </Field>
            <Field id="interview-scheduledAt" label="Date and time" required error={errors.scheduledAt}>
              {(aria) => (
                <input {...aria} type="datetime-local" value={values.scheduledAt} onChange={(e) => setValues({ ...values, scheduledAt: e.target.value })} />
              )}
            </Field>
          </div>
          <Field id="interview-notes" label="Notes" error={errors.notes}>
            {(aria) => <textarea {...aria} rows={3} value={values.notes} onChange={(e) => setValues({ ...values, notes: e.target.value })} />}
          </Field>
          <Field id="interview-outcome" label="Outcome" error={errors.outcome} hint="Optional, e.g. Passed, Waiting to hear back">
            {(aria) => <input {...aria} type="text" value={values.outcome} onChange={(e) => setValues({ ...values, outcome: e.target.value })} />}
          </Field>
          <div className="form-actions">
            <button type="submit" className="btn btn-primary" disabled={save.isPending}>
              {save.isPending ? 'Saving…' : editing ? 'Save interview' : 'Add interview'}
            </button>
            <button type="button" className="btn" onClick={close}>
              Cancel
            </button>
          </div>
        </form>
      )}

      {query.isPending && <Loading label="Loading interviews…" />}
      {query.isError && <ErrorState message={getErrorMessage(query.error, 'Could not load interviews')} onRetry={() => query.refetch()} />}
      {query.isSuccess && query.data.length === 0 && !adding && (
        <EmptyState title="No interviews yet">
          <p>Add one when you have an interview scheduled.</p>
        </EmptyState>
      )}
      {query.isSuccess && query.data.length > 0 && (
        <ul className="interview-list" aria-label="Scheduled interviews">
          {query.data.map((i) => (
            <li key={i.id} className="interview">
              <div>
                <strong>{statusLabel(i.type)}</strong> · <time dateTime={i.scheduledAt}>{formatDateTime(i.scheduledAt)}</time>
                {i.outcome && <span className="outcome"> — {i.outcome}</span>}
                {i.notes && <p className="muted">{i.notes}</p>}
              </div>
              <div className="row-actions">
                <Link to={`/applications/${applicationId}/interview-prep`} className="btn">Prepare</Link>
                <button type="button" className="btn" onClick={() => openEdit(i)} aria-label={`Edit ${statusLabel(i.type)} interview`}>
                  Edit
                </button>
                <ConfirmButton label="Delete" confirmLabel="Yes, delete interview" onConfirm={() => remove.mutate(i.id)} disabled={remove.isPending} />
              </div>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
