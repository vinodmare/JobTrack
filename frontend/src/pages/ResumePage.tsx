import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { getErrorMessage } from '../api/client';
import { resumeService } from '../api/resumes';
import type { ResumeDetail } from '../api/types';
import { ConfirmButton } from '../components/ConfirmButton';
import { EmptyState, ErrorState, Loading } from '../components/StateViews';
import { useToast } from '../components/Toast';
import { useDocumentTitle } from '../lib';

export function ResumePage() {
  const toast = useToast();
  const queryClient = useQueryClient();
  const [selectedId, setSelectedId] = useState<number | null>(null);
  const [dragging, setDragging] = useState(false);
  const [uploadPercent, setUploadPercent] = useState<number | null>(null);
  const resumes = useQuery({ queryKey: ['resumes'], queryFn: resumeService.list });
  const selected = useQuery({
    queryKey: ['resumes', 'detail', selectedId],
    queryFn: () => resumeService.get(selectedId!),
    enabled: selectedId !== null,
  });
  useDocumentTitle('Resumes');

  useEffect(() => {
    if (resumes.isFetching) return;
    if (selectedId === null && resumes.data?.length) setSelectedId(resumes.data[0].id);
    if (selectedId !== null && resumes.data && !resumes.data.some((resume) => resume.id === selectedId)) {
      setSelectedId(resumes.data[0]?.id ?? null);
    }
  }, [resumes.data, resumes.isFetching, selectedId]);

  const upload = useMutation({
    mutationFn: (file: File) => resumeService.upload(file, setUploadPercent),
    onSuccess: async (resume) => {
      setUploadPercent(null);
      setSelectedId(resume.id);
      await queryClient.invalidateQueries({ queryKey: ['resumes'] });
      toast.success('Resume uploaded and parsed');
    },
    onError: (error) => { setUploadPercent(null); toast.error(getErrorMessage(error, 'Could not upload the resume')); },
  });
  const setPrimary = useMutation({
    mutationFn: (id: number) => resumeService.setPrimary(id),
    onSuccess: async (resume) => {
      await queryClient.invalidateQueries({ queryKey: ['resumes'] });
      await queryClient.invalidateQueries({ queryKey: ['resumes', 'detail', resume.id] });
      toast.success('Primary resume updated');
    },
    onError: (error) => toast.error(getErrorMessage(error, 'Could not update the primary resume')),
  });
  const remove = useMutation({
    mutationFn: (id: number) => resumeService.delete(id),
    onSuccess: async (_result, id) => {
      if (selectedId === id) setSelectedId(null);
      await queryClient.invalidateQueries({ queryKey: ['resumes'] });
      queryClient.removeQueries({ queryKey: ['resumes', 'detail', id] });
      toast.success('Resume deleted');
    },
    onError: (error) => toast.error(getErrorMessage(error, 'Could not delete the resume')),
  });

  function chooseFile(file?: File) {
    if (!file) return;
    if (!/\.(pdf|docx)$/i.test(file.name)) {
      toast.error('Choose a PDF or DOCX file');
      return;
    }
    upload.mutate(file);
  }

  function renderPreview(resume: ResumeDetail) {
    const parsed = resume.parsed;
    return (
      <section className="card resume-preview" aria-label="Parsed resume preview">
        <div className="page-head">
          <div>
            <h2>{resume.originalFilename}</h2>
            <p className="subtitle">{resume.primary ? 'Primary resume' : 'Parsed preview'}</p>
          </div>
          <div className="row-actions">
            <Link className="btn btn-primary" to={`/resumes/${resume.id}/analysis`}>Analyze resume</Link>
            {!resume.primary && <button type="button" className="btn" onClick={() => setPrimary.mutate(resume.id)} disabled={setPrimary.isPending}>Make primary</button>}
            <ConfirmButton label="Delete resume" confirmLabel="Yes, delete resume" onConfirm={() => remove.mutate(resume.id)} disabled={remove.isPending} />
          </div>
        </div>
        <dl className="resume-metadata">
          <dt>File size</dt><dd>{(resume.sizeBytes / 1024).toFixed(1)} KB</dd>
          <dt>Estimated experience</dt><dd>{parsed.estimatedYearsExperience === null ? 'Not detected' : `${parsed.estimatedYearsExperience} years`}</dd>
        </dl>
        <section aria-label="Detected skills">
          <h3>Detected skills</h3>
          {parsed.skills.length ? <ul className="resume-chips">{parsed.skills.map((skill) => <li key={skill}>{skill}</li>)}</ul> : <p>No taxonomy skills detected.</p>}
        </section>
        <section aria-label="Education">
          <h3>Education</h3>
          {parsed.education.length ? <ul>{parsed.education.map((line, index) => <li key={`${line}-${index}`}>{line}</li>)}</ul> : <p>No education section detected.</p>}
        </section>
        <section aria-label="Extracted sections">
          <h3>Extracted sections</h3>
          {Object.entries(parsed.sections).map(([name, lines]) => (
            <div className="resume-section" key={name}>
              <h4>{name}</h4>
              <p>{lines.join(' ') || 'No text detected in this section.'}</p>
            </div>
          ))}
        </section>
        <details>
          <summary>View contact-stripped text preview</summary>
          <pre className="resume-text-preview">{parsed.contactStrippedPreview}</pre>
        </details>
      </section>
    );
  }

  if (resumes.isPending) return <Loading label="Loading resumes…" />;
  if (resumes.isError) return <ErrorState message={getErrorMessage(resumes.error, 'Could not load resumes')} onRetry={() => void resumes.refetch()} />;

  return (
    <>
      <div className="page-head">
        <div><h1>Resume library</h1><p className="subtitle">Upload a PDF or DOCX, review the extracted text, and open its analysis.</p></div>
      </div>
      <section className={`card resume-dropzone${dragging ? ' is-dragging' : ''}`} aria-label="Resume upload area"
        onDragOver={(event) => { event.preventDefault(); setDragging(true); }}
        onDragLeave={() => setDragging(false)}
        onDrop={(event) => { event.preventDefault(); setDragging(false); chooseFile(event.dataTransfer.files[0]); }}>
        <h2>Upload a resume</h2>
        <p>PDF or DOCX, up to 5 MB. Scanned or encrypted PDFs are not supported.</p>
        <label className="btn" htmlFor="resume-file">Choose file</label>
        <input id="resume-file" aria-label="Choose a PDF or DOCX resume" className="resume-file-input" type="file" accept="application/pdf,.pdf,application/vnd.openxmlformats-officedocument.wordprocessingml.document,.docx"
          onChange={(event) => chooseFile(event.target.files?.[0])} disabled={upload.isPending} />
        {upload.isPending && <div className="resume-upload-progress" role="status"><span>Uploading and parsing… {uploadPercent ?? 0}%</span><progress max="100" value={uploadPercent ?? 0} /></div>}
      </section>

      <div className="resume-layout">
        <section className="card" aria-label="Your resumes">
          <h2>Your resumes</h2>
          {resumes.data.length === 0 ? <EmptyState title="No resumes yet">Upload a PDF to see the parsed preview here.</EmptyState> : (
            <ul className="resume-list">
              {resumes.data.map((resume) => (
                <li key={resume.id} className={resume.id === selectedId ? 'is-selected' : ''}>
                  <button type="button" className="resume-select" onClick={() => setSelectedId(resume.id)} aria-current={resume.id === selectedId ? 'true' : undefined}>
                    <span>{resume.originalFilename}</span>
                    {resume.primary && <span className="badge">Primary</span>}
                    <small>{resume.skills.slice(0, 5).join(' · ') || 'No skills detected'}</small>
                  </button>
                </li>
              ))}
            </ul>
          )}
        </section>
        <div>
          {selectedId !== null && selected.isPending ? <Loading label="Loading parsed preview…" /> : null}
          {selectedId !== null && selected.isError ? <ErrorState message={getErrorMessage(selected.error, 'Could not load the resume')} onRetry={() => void selected.refetch()} /> : null}
          {selected.data ? renderPreview(selected.data) : null}
        </div>
      </div>
    </>
  );
}
