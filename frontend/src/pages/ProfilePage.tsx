import { useState, type FormEvent } from 'react';
import { Link } from 'react-router-dom';
import { getErrorMessage } from '../api/client';
import { useAuth } from '../auth/AuthContext';
import { useToast } from '../components/Toast';
import { useDocumentTitle } from '../lib';

function initials(name: string) {
  return name.split(/\s+/).filter(Boolean).slice(0, 2).map((part) => part[0]?.toUpperCase()).join('') || 'JT';
}

export function ProfilePage() {
  useDocumentTitle('Profile');
  const { user, changePassword } = useAuth();
  const toast = useToast();
  const [currentPassword, setCurrentPassword] = useState('');
  const [newPassword, setNewPassword] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  async function submitPassword(event: FormEvent) {
    event.preventDefault(); setError(null);
    if (newPassword.length < 12 || new TextEncoder().encode(newPassword).length > 72) { setError('Use a password between 12 characters and 72 UTF-8 bytes.'); return; }
    setSaving(true);
    try { await changePassword(currentPassword, newPassword); setCurrentPassword(''); setNewPassword(''); toast.success('Password changed. Other sessions were signed out.'); }
    catch (cause) { setError(getErrorMessage(cause, 'Could not change password')); }
    finally { setSaving(false); }
  }
  return <>
    <div className="page-head"><div><span className="eyebrow">YOUR ACCOUNT</span><h1>Profile</h1><p className="subtitle">Your JobTrack workspace identity.</p></div></div>
    <section className="profile-card card" aria-labelledby="profile-name">
      <span className="avatar avatar-large" aria-hidden="true">{initials(user?.name ?? '')}</span>
      <div><h2 id="profile-name">{user?.name}</h2><p className="muted">{user?.email}</p><p className="small muted">Member since {user?.createdAt ? new Date(user.createdAt).toLocaleDateString(undefined, { month: 'long', year: 'numeric' }) : '—'}</p></div>
    </section>
    <section className="card profile-preferences"><div><h2>Preferences</h2><p className="muted">Manage your email digests, Gmail connection, and notification settings.</p></div><Link to="/notifications" className="btn">Notification settings <span aria-hidden="true">→</span></Link></section>
    <section className="card" aria-labelledby="change-password-heading"><h2 id="change-password-heading">Change password</h2><p className="small muted">Changing your password signs out other devices and alerts you by email if enabled.</p>
      {error && <div className="alert alert-error" role="alert">{error}</div>}
      <form className="form-grid" onSubmit={submitPassword}>
        <label htmlFor="current-password">Current password</label><input id="current-password" type="password" autoComplete="current-password" value={currentPassword} onChange={(e) => setCurrentPassword(e.target.value)} required />
        <label htmlFor="profile-new-password">New password</label><input id="profile-new-password" type="password" autoComplete="new-password" minLength={12} value={newPassword} onChange={(e) => setNewPassword(e.target.value)} required />
        <button className="btn btn-primary" disabled={saving || !currentPassword || !newPassword}>{saving ? 'Updating…' : 'Change password'}</button>
      </form>
    </section>
  </>;
}
