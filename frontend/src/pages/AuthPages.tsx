import { useState, type FormEvent } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { getErrorMessage, getFieldErrors } from '../api/client';
import { authService } from '../api/auth';
import { useAuth } from '../auth/AuthContext';
import { Field } from '../components/Field';
import { useToast } from '../components/Toast';
import { useDocumentTitle } from '../lib';

const EMAIL_RE = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

function AuthBrandPanel({ register = false }: { register?: boolean }) {
  return <aside className="auth-story">
    <Link to="/" className="landing-brand" aria-label="JobTrack home"><span className="brand-mark"><span /></span>JobTrack</Link>
    <div className="auth-story-copy"><span className="eyebrow">YOUR SEARCH, IN FOCUS</span><p className="auth-quote">A clear next step can change the whole <span>search.</span></p><p>Keep every opportunity, conversation, and follow-up connected in one workspace.</p></div>
    <div className="auth-story-bottom"><div className="auth-story-line" /><span>{register ? 'A thoughtful start to your next chapter.' : 'Welcome back to your workspace.'}</span><span className="auth-story-mark">JT</span></div>
  </aside>;
}

export function LoginPage() {
  useDocumentTitle('Sign in');
  const { login } = useAuth();
  const toast = useToast();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    const found: Record<string, string> = {};
    if (!email.trim()) found.email = 'Email is required';
    else if (!EMAIL_RE.test(email.trim())) found.email = 'Enter a valid email address';
    if (!password) found.password = 'Password is required';
    setErrors(found);
    setFormError(null);
    if (Object.keys(found).length > 0) return;

    setSubmitting(true);
    try {
      await login(email.trim(), password);
      toast.success('Welcome back!');
      // PublicOnlyRoute now redirects to the page the user originally wanted.
    } catch (err) {
      setFormError(getErrorMessage(err, 'Could not sign in'));
      setSubmitting(false);
    }
  }

  return <div className="auth-shell">
    <AuthBrandPanel />
    <main className="auth-content"><div className="auth-panel">
      <Link to="/" className="auth-mobile-brand landing-brand"><span className="brand-mark"><span /></span>JobTrack</Link>
      <span className="eyebrow">WELCOME BACK</span><h1>Sign in to JobTrack</h1><p className="auth-intro">Pick up where your search left off.</p>
      {formError && <div className="alert alert-error" role="alert">{formError}</div>}
      <form onSubmit={onSubmit} noValidate className="auth-form form-grid" aria-label="Sign in">
        <Field id="email" label="Email address" required error={errors.email}>
          {(aria) => <input {...aria} type="email" autoComplete="email" placeholder="you@example.com" value={email} onChange={(e) => setEmail(e.target.value)} />}
        </Field>
        <Field id="password" label="Password" required error={errors.password}>
          {(aria) => <input {...aria} type="password" autoComplete="current-password" placeholder="Enter your password" value={password} onChange={(e) => setPassword(e.target.value)} />}
        </Field>
        <button type="submit" className="btn btn-primary btn-large auth-submit" disabled={submitting}>{submitting ? <><span className="button-spinner" aria-hidden="true" />Signing in…</> : <>Sign in <span aria-hidden="true">→</span></>}</button>
      </form>
      <p className="auth-switch"><Link to="/password-reset">Forgot your password?</Link></p>
      <p className="auth-switch">New to JobTrack? <Link to="/register">Create one</Link></p>
      <p className="auth-privacy">Your application data stays private to your account.</p>
    </div></main>
  </div>;
}

export function PasswordResetRequestPage() {
  useDocumentTitle('Reset password');
  const [email, setEmail] = useState('');
  const [sent, setSent] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  async function onSubmit(event: FormEvent) {
    event.preventDefault(); setError(null); setSubmitting(true);
    try { await authService.requestPasswordReset(email.trim()); setSent(true); }
    catch (cause) { setError(getErrorMessage(cause, 'Could not request a reset link')); }
    finally { setSubmitting(false); }
  }
  return <div className="auth-shell"><AuthBrandPanel /><main className="auth-content"><div className="auth-panel">
    <Link to="/" className="auth-mobile-brand landing-brand"><span className="brand-mark"><span /></span>JobTrack</Link>
    <span className="eyebrow">ACCOUNT RECOVERY</span><h1>Reset your password</h1>
    <p className="auth-intro">Enter your account email. If it matches an account, we’ll send a one-time reset link.</p>
    {error && <div className="alert alert-error" role="alert">{error}</div>}
    {sent ? <div className="alert" role="status">If an account uses that email, a reset link will arrive shortly. The link expires in 30 minutes.</div> : <form onSubmit={onSubmit} className="auth-form form-grid">
      <Field id="reset-email" label="Email address" required>{(aria) => <input {...aria} type="email" autoComplete="email" value={email} onChange={(e) => setEmail(e.target.value)} />}</Field>
      <button className="btn btn-primary btn-large auth-submit" disabled={submitting || !email.trim()}>{submitting ? 'Sending…' : 'Send reset link'}</button>
    </form>}
    <p className="auth-switch"><Link to="/login">Back to sign in</Link></p>
  </div></main></div>;
}

export function PasswordResetConfirmPage() {
  useDocumentTitle('Choose a new password');
  const [params] = useSearchParams();
  const { confirmPasswordReset } = useAuth();
  const toast = useToast();
  const token = params.get('token') ?? '';
  const [password, setPassword] = useState('');
  const [confirm, setConfirm] = useState('');
  const [error, setError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  async function onSubmit(event: FormEvent) {
    event.preventDefault(); setError(null);
    if (password.length < 12 || new TextEncoder().encode(password).length > 72) { setError('Use a password between 12 characters and 72 UTF-8 bytes.'); return; }
    if (password !== confirm) { setError('The passwords do not match.'); return; }
    setSubmitting(true);
    try { await confirmPasswordReset(token, password); toast.success('Password updated. You are signed in.'); }
    catch (cause) { setError(getErrorMessage(cause, 'This reset link is invalid or expired. Request another one.')); setSubmitting(false); }
  }
  return <div className="auth-shell"><AuthBrandPanel /><main className="auth-content"><div className="auth-panel">
    <Link to="/" className="auth-mobile-brand landing-brand"><span className="brand-mark"><span /></span>JobTrack</Link>
    <span className="eyebrow">ACCOUNT RECOVERY</span><h1>Choose a new password</h1><p className="auth-intro">Reset links expire after 30 minutes and can be used once.</p>
    {error && <div className="alert alert-error" role="alert">{error}</div>}
    {!token ? <div className="alert alert-error" role="alert">The reset link is missing its token. <Link to="/password-reset">Request another link</Link>.</div> : <form onSubmit={onSubmit} className="auth-form form-grid">
      <Field id="new-password" label="New password" required hint="At least 12 characters; maximum 72 UTF-8 bytes">{(aria) => <input {...aria} type="password" autoComplete="new-password" value={password} onChange={(e) => setPassword(e.target.value)} />}</Field>
      <Field id="confirm-password" label="Confirm password" required>{(aria) => <input {...aria} type="password" autoComplete="new-password" value={confirm} onChange={(e) => setConfirm(e.target.value)} />}</Field>
      <button className="btn btn-primary btn-large auth-submit" disabled={submitting}>{submitting ? 'Updating…' : 'Set new password'}</button>
    </form>}
    <p className="auth-switch"><Link to="/login">Back to sign in</Link></p>
  </div></main></div>;
}

export function RegisterPage() {
  useDocumentTitle('Create account');
  const { register } = useAuth();
  const toast = useToast();
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [formError, setFormError] = useState<string | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const strengthRules = [password.length >= 12, /[a-z]/.test(password) && /[A-Z]/.test(password), /\d/.test(password), /[^\p{L}\p{N}]/u.test(password)];
  const strength = strengthRules.filter(Boolean).length;
  const strengthLabel = ['', 'Getting started', 'Fair', 'Good', 'Strong'][strength];

  async function onSubmit(e: FormEvent) {
    e.preventDefault();
    const found: Record<string, string> = {};
    if (!name.trim()) found.name = 'Name is required';
    if (!email.trim()) found.email = 'Email is required';
    else if (!EMAIL_RE.test(email.trim())) found.email = 'Enter a valid email address';
    if (password.length < 12) found.password = 'Password must be at least 12 characters';
    else if (new TextEncoder().encode(password).length > 72) found.password = 'Password must be at most 72 UTF-8 bytes';
    setErrors(found);
    setFormError(null);
    if (Object.keys(found).length > 0) return;

    setSubmitting(true);
    try {
      await register(name.trim(), email.trim(), password);
      toast.success('Account created. Welcome to JobTrack!');
    } catch (err) {
      const serverFieldErrors = getFieldErrors(err);
      setErrors(serverFieldErrors);
      // 409 (email taken) has no field errors, so attach it to the email field
      if (Object.keys(serverFieldErrors).length === 0) {
        const message = getErrorMessage(err, 'Could not create the account');
        if (/email/i.test(message)) setErrors({ email: message });
        else setFormError(message);
      }
      setSubmitting(false);
    }
  }

  return <div className="auth-shell">
    <AuthBrandPanel register />
    <main className="auth-content"><div className="auth-panel">
      <Link to="/" className="auth-mobile-brand landing-brand"><span className="brand-mark"><span /></span>JobTrack</Link>
      <span className="eyebrow">START WITH CLARITY</span><h1>Create your account</h1><p className="auth-intro">Set up your private workspace in a moment.</p>
      {formError && <div className="alert alert-error" role="alert">{formError}</div>}
      <form onSubmit={onSubmit} noValidate className="auth-form form-grid" aria-label="Create account">
        <Field id="name" label="Name" required error={errors.name}>
          {(aria) => <input {...aria} type="text" autoComplete="name" placeholder="Your name" value={name} onChange={(e) => setName(e.target.value)} />}
        </Field>
        <Field id="email" label="Email address" required error={errors.email}>
          {(aria) => <input {...aria} type="email" autoComplete="email" placeholder="you@example.com" value={email} onChange={(e) => setEmail(e.target.value)} />}
        </Field>
        <Field id="password" label="Password" required error={errors.password} hint="At least 12 characters; maximum 72 UTF-8 bytes">
          {(aria) => <input {...aria} aria-describedby={[aria['aria-describedby'], password ? 'password-strength' : null].filter(Boolean).join(' ') || undefined} type="password" autoComplete="new-password" placeholder="Create a strong password" value={password} onChange={(e) => setPassword(e.target.value)} />}
        </Field>
        {password && <div className="password-strength" id="password-strength" aria-live="polite"><div className="strength-meter" aria-label={`Password strength: ${strengthLabel}`}><span data-level={strength} style={{ width: `${strength * 25}%` }} /></div><div className="strength-caption"><span>Password strength</span><strong data-level={strength}>{strengthLabel}</strong></div><ul>{['12+ characters', 'Upper and lower case', 'A number', 'A symbol'].map((rule, index) => <li className={strengthRules[index] ? 'rule-met' : ''} key={rule}><span aria-hidden="true">{strengthRules[index] ? '✓' : '○'}</span>{rule}</li>)}</ul></div>}
        <button type="submit" className="btn btn-primary btn-large auth-submit" disabled={submitting}>{submitting ? <><span className="button-spinner" aria-hidden="true" />Creating account…</> : <>Create account <span aria-hidden="true">→</span></>}</button>
      </form>
      <p className="auth-switch">Already have an account? <Link to="/login">Sign in</Link></p>
      <p className="auth-privacy">By creating an account, your search data remains private to you.</p>
    </div></main>
  </div>;
}
