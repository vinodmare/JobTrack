import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { getErrorMessage } from '../api/client';
import { notificationService } from '../api/notifications';
import type { NotificationPreferences } from '../api/types';
import { ErrorState, Loading } from '../components/StateViews';
import { useToast } from '../components/Toast';
import { useDocumentTitle } from '../lib';

export function NotificationsPage() {
  useDocumentTitle('Notifications and email tracking');
  const client = useQueryClient();
  const toast = useToast();
  const prefs = useQuery({ queryKey: ['notification-preferences'], queryFn: notificationService.preferences });
  const gmail = useQuery({ queryKey: ['gmail'], queryFn: notificationService.gmailStatus });
  const suggestions = useQuery({ queryKey: ['email-suggestions'], queryFn: notificationService.suggestions });
  const [form, setForm] = useState<Omit<NotificationPreferences, 'updatedAt'> | null>(null);
  const [subject, setSubject] = useState('');
  const [sender, setSender] = useState('');
  const [body, setBody] = useState('');
  const value = form ?? (prefs.data ? { digestEnabled: prefs.data.digestEnabled, welcomeEmail: prefs.data.welcomeEmail,
    applicationActivity: prefs.data.applicationActivity, resumeActivity: prefs.data.resumeActivity,
    followUpReminders: prefs.data.followUpReminders, interviewReminders: prefs.data.interviewReminders,
    weeklySummary: prefs.data.weeklySummary, strongMatches: prefs.data.strongMatches,
    newLoginAlerts: prefs.data.newLoginAlerts, passwordChangeAlerts: prefs.data.passwordChangeAlerts } : null);
  const refresh = async () => { await Promise.all([client.invalidateQueries({ queryKey: ['notification-preferences'] }), client.invalidateQueries({ queryKey: ['email-suggestions'] }), client.invalidateQueries({ queryKey: ['gmail'] })]); };
  const save = useMutation({ mutationFn: notificationService.updatePreferences, onSuccess: async () => { setForm(null); await refresh(); toast.success('Notification preferences saved'); }, onError: (e) => toast.error(getErrorMessage(e, 'Could not save preferences')) });
  const connect = useMutation({ mutationFn: notificationService.connectGmail, onSuccess: (result) => { window.location.assign(result.authorizationUrl); }, onError: (e) => toast.error(getErrorMessage(e, 'Could not start Gmail consent')) });
  const disconnect = useMutation({ mutationFn: notificationService.disconnectGmail, onSuccess: async () => { await refresh(); toast.success('Gmail disconnected'); }, onError: (e) => toast.error(getErrorMessage(e, 'Could not disconnect Gmail')) });
  const scan = useMutation({ mutationFn: () => notificationService.scanEmail(subject, sender, body), onSuccess: async () => { setSubject(''); setSender(''); setBody(''); await refresh(); toast.success('Status suggestion created for your review'); }, onError: (e) => toast.error(getErrorMessage(e, 'Could not classify this email')) });
  const resolve = useMutation({ mutationFn: ({ id, accept }: { id: number; accept: boolean }) => accept ? notificationService.acceptSuggestion(id) : notificationService.dismissSuggestion(id), onSuccess: async () => { await refresh(); toast.success('Suggestion updated'); }, onError: (e) => toast.error(getErrorMessage(e, 'Could not update suggestion')) });

  if (prefs.isPending || gmail.isPending || suggestions.isPending) return <Loading label="Loading notification settings…" />;
  if (prefs.isError || gmail.isError || suggestions.isError || !value) return <ErrorState message={getErrorMessage(prefs.error ?? gmail.error ?? suggestions.error, 'Could not load notification settings')} onRetry={() => { void prefs.refetch(); void gmail.refetch(); void suggestions.refetch(); }} />;
  const patch = (key: keyof typeof value, checked: boolean) => setForm({ ...value, [key]: checked });
  return <>
    <div className="page-head"><div><h1>Notifications and email tracking</h1><p className="subtitle">Choose which updates JobTrack sends. Delivery uses a retryable queue when SMTP is configured.</p></div></div>
    <section className="card" aria-labelledby="digest-heading"><h2 id="digest-heading">Email preferences</h2>
      <label className="checkbox-row"><input type="checkbox" checked={value.digestEnabled} onChange={(e) => patch('digestEnabled', e.target.checked)} />Enable email digests</label>
      <p className="small muted">The server also needs SMTP settings. Delivery runs in the background and retries temporary failures.</p>
      <label className="checkbox-row"><input type="checkbox" checked={value.welcomeEmail} onChange={(e) => patch('welcomeEmail', e.target.checked)} />Welcome email after registration</label>
      <label className="checkbox-row"><input type="checkbox" checked={value.applicationActivity} onChange={(e) => patch('applicationActivity', e.target.checked)} />Application created and stage changed</label>
      <label className="checkbox-row"><input type="checkbox" checked={value.resumeActivity} onChange={(e) => patch('resumeActivity', e.target.checked)} />Resume uploaded or analyzed</label>
      <label className="checkbox-row"><input type="checkbox" checked={value.followUpReminders} onChange={(e) => patch('followUpReminders', e.target.checked)} />Follow-ups due today or overdue</label>
      <label className="checkbox-row"><input type="checkbox" checked={value.interviewReminders} onChange={(e) => patch('interviewReminders', e.target.checked)} />Upcoming interview reminders</label>
      <label className="checkbox-row"><input type="checkbox" checked={value.weeklySummary} onChange={(e) => patch('weeklySummary', e.target.checked)} />Weekly application summary</label>
      <label className="checkbox-row"><input type="checkbox" checked={value.strongMatches} onChange={(e) => patch('strongMatches', e.target.checked)} />Strong matches and 100% resume-match alerts</label>
      <label className="checkbox-row"><input type="checkbox" checked={value.newLoginAlerts} onChange={(e) => patch('newLoginAlerts', e.target.checked)} />Alert me when a new browser or device signs in</label>
      <label className="checkbox-row"><input type="checkbox" checked={value.passwordChangeAlerts} onChange={(e) => patch('passwordChangeAlerts', e.target.checked)} />Alert me when my password changes</label>
      <button className="btn btn-primary" type="button" onClick={() => save.mutate(value)} disabled={save.isPending}>{save.isPending ? 'Saving…' : 'Save preferences'}</button>
    </section>
    <section className="card" aria-labelledby="gmail-heading"><h2 id="gmail-heading">Gmail read-only connection</h2>
      <p>{gmail.data.connected ? `Connected${gmail.data.lastSyncAt ? ` · last checked ${new Date(gmail.data.lastSyncAt).toLocaleString()}` : ''}` : 'Not connected'}</p>
      <p className="small muted">Gmail requests read-only access. Disconnecting deletes stored OAuth tokens. Unrelated messages are ignored; matching messages only create suggestions.</p>
      {gmail.data.connected ? <button className="btn" type="button" onClick={() => disconnect.mutate()} disabled={disconnect.isPending}>Disconnect Gmail</button> : <button className="btn btn-primary" type="button" onClick={() => connect.mutate()} disabled={connect.isPending}>{connect.isPending ? 'Opening consent…' : 'Connect Gmail'}</button>}
    </section>
    <section className="card" aria-labelledby="paste-email-heading"><h2 id="paste-email-heading">Paste an email for review</h2>
      <p className="small muted">Email text is processed in memory and not saved. Match one active application. Supported signals include interview, offer, screening, and rejection.</p>
      <label htmlFor="email-subject">Subject</label><input id="email-subject" value={subject} maxLength={250} onChange={(e) => setSubject(e.target.value)} />
      <label htmlFor="email-sender">Sender (optional)</label><input id="email-sender" value={sender} maxLength={255} onChange={(e) => setSender(e.target.value)} />
      <label htmlFor="email-body">Email body</label><textarea id="email-body" value={body} maxLength={20000} rows={5} onChange={(e) => setBody(e.target.value)} />
      <button className="btn btn-primary" type="button" onClick={() => scan.mutate()} disabled={scan.isPending || !subject.trim() || !body.trim()}>{scan.isPending ? 'Checking…' : 'Create suggestion'}</button>
    </section>
    <section aria-labelledby="suggestions-heading"><div className="section-head"><h2 id="suggestions-heading">Pending status suggestions</h2></div>
      {suggestions.data.length === 0 ? <p className="muted">No pending suggestions.</p> : <div className="job-list">{suggestions.data.map((item) => <article className="card" key={item.id}>
        <h3>{item.company}: suggest {item.suggestedStatus.toLowerCase()}</h3><p>{item.ruleReason}</p><p className="small muted">Application: <Link to={`/applications/${item.applicationId}`}>review tracker entry</Link></p>
        <div className="row-actions"><button className="btn btn-primary" type="button" onClick={() => resolve.mutate({ id: item.id, accept: true })} disabled={resolve.isPending}>Confirm status</button><button className="btn" type="button" onClick={() => resolve.mutate({ id: item.id, accept: false })} disabled={resolve.isPending}>Dismiss suggestion</button></div>
      </article>)}</div>}
    </section>
  </>;
}
