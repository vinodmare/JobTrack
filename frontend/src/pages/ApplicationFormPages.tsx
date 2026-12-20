import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import axios from 'axios';
import { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { applicationService } from '../api/applications';
import { getErrorMessage, getFieldErrors } from '../api/client';
import type { ApplicationInput } from '../api/types';
import { ApplicationForm, toFormValues } from '../components/ApplicationForm';
import { ErrorState, Loading } from '../components/StateViews';
import { useToast } from '../components/Toast';
import { useDocumentTitle } from '../lib';

function useInvalidateAll() {
  const queryClient = useQueryClient();
  return () => {
    queryClient.invalidateQueries({ queryKey: ['applications'] });
    queryClient.invalidateQueries({ queryKey: ['stats'] });
  };
}

export function ApplicationNewPage() {
  useDocumentTitle('Add application');
  const navigate = useNavigate();
  const toast = useToast();
  const invalidate = useInvalidateAll();
  const [serverErrors, setServerErrors] = useState<Record<string, string>>({});

  const create = useMutation({
    mutationFn: (input: ApplicationInput) => applicationService.create(input),
    onSuccess: (a) => {
      toast.success(`Added ${a.company}`);
      invalidate();
      navigate(`/applications/${a.id}`);
    },
    onError: (e) => {
      setServerErrors(getFieldErrors(e));
      toast.error(getErrorMessage(e, 'Could not save the application'));
    },
  });

  return (
    <>
      <h1>Add application</h1>
      <div className="card">
        <ApplicationForm submitLabel="Add application" submitting={create.isPending} serverErrors={serverErrors} onSubmit={(input) => create.mutate(input)} onCancel={() => navigate(-1)} />
      </div>
    </>
  );
}

export function ApplicationEditPage() {
  const id = Number(useParams().id);
  const navigate = useNavigate();
  const toast = useToast();
  const invalidate = useInvalidateAll();
  const [serverErrors, setServerErrors] = useState<Record<string, string>>({});

  const query = useQuery({
    queryKey: ['applications', 'detail', id],
    queryFn: () => applicationService.get(id),
    enabled: Number.isInteger(id) && id > 0,
  });
  useDocumentTitle(query.data ? `Edit ${query.data.company}` : 'Edit application');

  const update = useMutation({
    mutationFn: (input: ApplicationInput) => applicationService.update(id, input),
    onSuccess: (a) => {
      toast.success(`Saved ${a.company}`);
      invalidate();
      navigate(`/applications/${a.id}`);
    },
    onError: (e) => {
      setServerErrors(getFieldErrors(e));
      toast.error(getErrorMessage(e, 'Could not save the application'));
    },
  });

  if (!Number.isInteger(id) || id <= 0) return <ErrorState message="Application not found" />;
  if (query.isPending) return <Loading label="Loading application…" />;
  if (query.isError) {
    const notFound = axios.isAxiosError(query.error) && query.error.response?.status === 404;
    return (
      <>
        <ErrorState message={notFound ? 'Application not found' : getErrorMessage(query.error, 'Could not load the application')} onRetry={notFound ? undefined : () => query.refetch()} />
        <p>
          <Link to="/applications">Back to applications</Link>
        </p>
      </>
    );
  }

  return (
    <>
      <h1>Edit {query.data.company}</h1>
      <div className="card">
        <ApplicationForm
          initial={toFormValues(query.data)}
          submitLabel="Save changes"
          submitting={update.isPending}
          serverErrors={serverErrors}
          onSubmit={(input) => update.mutate(input)}
          onCancel={() => navigate(`/applications/${id}`)}
        />
      </div>
    </>
  );
}
