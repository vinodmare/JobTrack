import { Link, Navigate } from 'react-router-dom';
import { useAuth } from '../auth/AuthContext';
import { Loading } from '../components/StateViews';
import { useDocumentTitle } from '../lib';

const features = [
  { number: '01', title: 'A calmer application pipeline', text: 'Keep roles, next steps, interviews, and follow-ups in one focused workspace.' },
  { number: '02', title: 'Find roles worth your time', text: 'Search discovered jobs, save promising roles, and compare them with your experience.' },
  { number: '03', title: 'Make progress visible', text: 'Understand where opportunities come from and what is moving your search forward.' },
];

export function HomeRoute() {
  const { user, loading } = useAuth();
  if (loading) return <Loading label="Restoring your workspace…" />;
  if (user) return <Navigate to="/dashboard" replace />;
  return <LandingPage />;
}

export function LandingPage() {
  useDocumentTitle('A clearer job search');
  return <div className="landing-page">
    <header className="landing-header">
      <Link className="landing-brand" to="/" aria-label="JobTrack home"><span className="brand-mark"><span /></span>JobTrack</Link>
      <nav aria-label="Guest navigation"><a href="#features">Why JobTrack</a><a href="#how-it-works">How it works</a><Link to="/login" className="landing-sign-in">Sign in</Link><Link to="/register" className="btn btn-primary landing-nav-cta">Get started <span aria-hidden="true">→</span></Link></nav>
    </header>

    <main>
      <section className="landing-hero" aria-labelledby="hero-heading">
        <div className="hero-copy">
          <span className="eyebrow"><span className="eyebrow-dot" /> YOUR NEXT CHAPTER, WELL ORGANISED</span>
          <h1 id="hero-heading">Make your job search <span>move forward.</span></h1>
          <p>Bring every application, conversation, and next step into one calm, clear workspace.</p>
          <div className="hero-actions"><Link to="/register" className="btn btn-primary btn-large">Build your workspace <span aria-hidden="true">→</span></Link><Link to="/login" className="hero-secondary">I already have an account</Link></div>
          <div className="hero-proof"><span className="proof-avatars" aria-hidden="true"><i>J</i><i>A</i><i>M</i></span><span>A more thoughtful way to manage every opportunity</span></div>
        </div>
        <div className="hero-preview" aria-label="Preview of the JobTrack application pipeline">
          <div className="preview-orbit orbit-one" /><div className="preview-orbit orbit-two" />
          <div className="preview-window">
            <div className="preview-window-top"><span className="preview-dots"><i /><i /><i /></span><span>YOUR APPLICATION PIPELINE</span><span className="preview-window-icon">↗</span></div>
            <div className="preview-window-title"><div><small>MONDAY, YOUR SEARCH AT A GLANCE</small><strong>Keep the momentum.</strong></div><span className="preview-add">+</span></div>
            <div className="preview-metrics"><div><small>Active roles</small><strong>12</strong><span>Across 5 stages</span></div><div><small>Interviews</small><strong>03</strong><span>Next one in 2 days</span></div></div>
            <div className="preview-activity"><div className="preview-activity-head"><strong>Recent activity</strong><span>THIS WEEK</span></div>
              <div className="preview-row"><span className="company-mark mark-blue">N</span><span><strong>Northstar</strong><small>Product Designer</small></span><span className="preview-status status-interview">Interview</span></div>
              <div className="preview-row"><span className="company-mark mark-teal">A</span><span><strong>Atlas Labs</strong><small>Senior UX Designer</small></span><span className="preview-status status-applied">Applied</span></div>
            </div>
            <div className="preview-footer"><span><i /> Your week is taking shape</span><span>↗</span></div>
          </div>
          <div className="floating-note"><span className="floating-note-icon">✓</span><span><strong>Next step, ready</strong><small>Follow up with Northstar</small></span></div>
        </div>
      </section>

      <section className="landing-value-strip" aria-label="What you can do with JobTrack">
        <div><strong>Every opportunity</strong><span>in one pipeline</span></div><span className="value-divider" aria-hidden="true" />
        <div><strong>Every next step</strong><span>kept in view</span></div><span className="value-divider" aria-hidden="true" />
        <div><strong>Every decision</strong><span>backed by insight</span></div><span className="value-divider" aria-hidden="true" />
        <div className="value-accent">Built for a more intentional search <span aria-hidden="true">↗</span></div>
      </section>

      <section className="landing-section" id="features" aria-labelledby="features-heading">
        <div className="landing-section-heading"><div><span className="eyebrow">ONE WORKSPACE. MORE CLARITY.</span><h2 id="features-heading">Everything your search needs.<br /><span>Nothing in the way.</span></h2></div><p>From the first saved role to the final conversation, JobTrack helps you keep the details connected and your next move clear.</p></div>
        <div className="feature-grid">{features.map((feature) => <article className="feature-card" key={feature.number}><span className="feature-number">{feature.number}</span><span className="feature-arrow" aria-hidden="true">↗</span><h3>{feature.title}</h3><p>{feature.text}</p></article>)}</div>
      </section>

      <section className="how-section" id="how-it-works" aria-labelledby="how-heading">
        <div className="how-intro"><span className="eyebrow">A SIMPLE WAY TO START</span><h2 id="how-heading">From scattered tabs<br />to a <span>clear next move.</span></h2><p>Your search deserves a system that stays out of your way.</p><Link to="/register" className="text-link">Create your free workspace <span aria-hidden="true">→</span></Link></div>
        <ol className="how-steps"><li><span>01</span><div><h3>Bring your search together</h3><p>Add the roles you’ve applied for and the ones you’re considering.</p></div></li><li><span>02</span><div><h3>Stay ready for what’s next</h3><p>Keep interviews, follow-ups, and reminders close to each opportunity.</p></div></li><li><span>03</span><div><h3>Learn as you go</h3><p>Use your activity and insights to make the next week more intentional.</p></div></li></ol>
      </section>
    </main>
    <footer className="landing-footer"><Link className="landing-brand" to="/" aria-label="JobTrack home"><span className="brand-mark"><span /></span>JobTrack</Link><span>Make your next move with clarity.</span><nav aria-label="Footer"><Link to="/login">Sign in</Link><Link to="/register">Create one</Link></nav><small>© {new Date().getFullYear()} JobTrack</small></footer>
  </div>;
}
