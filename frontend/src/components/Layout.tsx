import { useEffect, useRef, useState, type FormEvent, type ReactNode } from 'react';
import { Link, NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import { useAuth } from '../auth/AuthContext';
import { notificationService } from '../api/notifications';

type Theme = 'light' | 'dark' | 'system';
type IconName = 'grid' | 'briefcase' | 'search' | 'sparkles' | 'bell' | 'chart' | 'file' | 'user' | 'plus' | 'menu' | 'sun' | 'moon' | 'chevron' | 'collapse' | 'logout';

const sections = [
  { title: 'Main', items: [{ to: '/dashboard', label: 'Dashboard', icon: 'grid' as const }, { to: '/applications', label: 'Applications', icon: 'briefcase' as const }] },
  { title: 'Jobs', items: [{ to: '/discover', label: 'Discover jobs', icon: 'search' as const }, { to: '/matches', label: 'Job matches', icon: 'sparkles' as const }] },
  { title: 'Insights', items: [{ to: '/career-guidance', label: 'Career guidance', icon: 'sparkles' as const }, { to: '/notifications', label: 'Notifications', icon: 'bell' as const }, { to: '/analytics', label: 'Analytics', icon: 'chart' as const }] },
  { title: 'Account', items: [{ to: '/resumes', label: 'Resumes', icon: 'file' as const }] },
];

function Icon({ name }: { name: IconName }) {
  const common = { fill: 'none', stroke: 'currentColor', strokeWidth: 1.8, strokeLinecap: 'round' as const, strokeLinejoin: 'round' as const };
  const paths: Record<IconName, ReactNode> = {
    grid: <><rect x="3.5" y="3.5" width="7" height="7" rx="1.5" /><rect x="13.5" y="3.5" width="7" height="7" rx="1.5" /><rect x="3.5" y="13.5" width="7" height="7" rx="1.5" /><rect x="13.5" y="13.5" width="7" height="7" rx="1.5" /></>,
    briefcase: <><rect x="3" y="7" width="18" height="13" rx="2" /><path d="M8 7V5a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2M3 12h18M10 12v2h4v-2" /></>,
    search: <><circle cx="10.8" cy="10.8" r="6.8" /><path d="m16 16 4.2 4.2" /></>,
    sparkles: <><path d="m12 3 1.4 5.6L19 10l-5.6 1.4L12 17l-1.4-5.6L5 10l5.6-1.4L12 3Z" /><path d="m19 15 .7 2.3L22 18l-2.3.7L19 21l-.7-2.3L16 18l2.3-.7L19 15ZM5 3l.6 1.8L7.5 5.5l-1.9.6L5 8l-.6-1.9-1.9-.6 1.9-.7L5 3Z" /></>,
    bell: <><path d="M18 9a6 6 0 0 0-12 0c0 7-3 7-3 9h18c0-2-3-2-3-9M10 21h4" /></>,
    chart: <><path d="M4 19V5M4 19h17" /><path d="m7 15 4-4 3 2 6-7" /></>,
    file: <><path d="M13 3H6a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V10Z" /><path d="M13 3v7h7M8 14h8M8 17h6" /></>,
    user: <><circle cx="12" cy="8" r="3.5" /><path d="M4.5 21a7.5 7.5 0 0 1 15 0" /></>,
    plus: <><path d="M12 5v14M5 12h14" /></>,
    menu: <><path d="M4 6h16M4 12h16M4 18h16" /></>,
    sun: <><circle cx="12" cy="12" r="4" /><path d="M12 2v2m0 16v2M4.93 4.93l1.42 1.42m11.3 11.3 1.42 1.42M2 12h2m16 0h2M4.93 19.07l1.42-1.42m11.3-11.3 1.42-1.42" /></>,
    moon: <path d="M20.5 15.5A8.5 8.5 0 0 1 8.5 3.5 8.5 8.5 0 1 0 20.5 15.5Z" />,
    chevron: <path d="m8 10 4 4 4-4" />,
    collapse: <><rect x="3" y="4" width="18" height="16" rx="2" /><path d="M9 4v16m4-10 2 2-2 2" /></>,
    logout: <><path d="M10 17l5-5-5-5M15 12H3" /><path d="M12 3h6a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2h-6" /></>,
  };
  return <svg aria-hidden="true" focusable="false" viewBox="0 0 24 24" width="20" height="20" {...common}>{paths[name]}</svg>;
}

function readTheme(userId?: number): Theme {
  try {
    const saved = userId ? window.localStorage.getItem(`jobtrack.theme.${userId}`) : null;
    const legacy = window.localStorage.getItem('jobtrack.theme');
    const value = saved ?? legacy;
    return value === 'light' || value === 'dark' || value === 'system' ? value : 'system';
  } catch { return 'system'; }
}

function initials(name: string) {
  return name.split(/\s+/).filter(Boolean).slice(0, 2).map((part) => part[0]?.toUpperCase()).join('') || 'JT';
}

export function Layout() {
  const { user, logout, logoutAll } = useAuth();
  const navigate = useNavigate();
  const menuRef = useRef<HTMLDivElement>(null);
  const [theme, setTheme] = useState<Theme>(() => readTheme(user?.id));
  const [collapsed, setCollapsed] = useState(false);
  const [mobileOpen, setMobileOpen] = useState(false);
  const [profileOpen, setProfileOpen] = useState(false);
  const [search, setSearch] = useState('');
  const suggestions = useQuery({ queryKey: ['email-suggestions'], queryFn: notificationService.suggestions, enabled: Boolean(user), staleTime: 30_000 });
  const themeKey = user ? `jobtrack.theme.${user.id}` : 'jobtrack.theme';
  const darkBySystem = window.matchMedia?.('(prefers-color-scheme: dark)').matches ?? false;
  const isDark = theme === 'dark' || (theme === 'system' && darkBySystem);

  useEffect(() => setTheme(readTheme(user?.id)), [user?.id]);
  useEffect(() => {
    if (theme === 'system') document.documentElement.removeAttribute('data-theme');
    else document.documentElement.dataset.theme = theme;
    try { window.localStorage.setItem(themeKey, theme); } catch { /* Theme still applies in this session. */ }
  }, [theme, themeKey]);

  useEffect(() => {
    if (!profileOpen) return;
    const closeOutside = (event: PointerEvent) => { if (!menuRef.current?.contains(event.target as Node)) setProfileOpen(false); };
    const closeEscape = (event: KeyboardEvent) => { if (event.key === 'Escape') setProfileOpen(false); };
    document.addEventListener('pointerdown', closeOutside);
    document.addEventListener('keydown', closeEscape);
    return () => { document.removeEventListener('pointerdown', closeOutside); document.removeEventListener('keydown', closeEscape); };
  }, [profileOpen]);

  useEffect(() => {
    if (!mobileOpen) return;
    const closeEscape = (event: KeyboardEvent) => { if (event.key === 'Escape') setMobileOpen(false); };
    document.addEventListener('keydown', closeEscape);
    return () => document.removeEventListener('keydown', closeEscape);
  }, [mobileOpen]);

  function onSearch(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const query = search.trim();
    navigate(query ? `/applications?q=${encodeURIComponent(query)}` : '/applications');
    setMobileOpen(false);
  }

  function toggleTheme() {
    setTheme(isDark ? 'light' : 'dark');
  }

  return (
    <div className={`app-frame${collapsed ? ' sidebar-collapsed' : ''}`}>
      {mobileOpen && <button className="sidebar-scrim" type="button" aria-label="Close navigation" onClick={() => setMobileOpen(false)} />}
      <aside className={`app-sidebar${mobileOpen ? ' is-open' : ''}`} aria-label="JobTrack workspace">
        <div className="sidebar-brand-row">
          <Link to="/dashboard" className="sidebar-brand" aria-label="JobTrack dashboard">
            <span className="brand-mark"><span /></span><span className="brand-word">JobTrack</span>
          </Link>
          <button type="button" className="sidebar-collapse" aria-label={collapsed ? 'Expand sidebar' : 'Collapse sidebar'} title={collapsed ? 'Expand sidebar' : 'Collapse sidebar'} onClick={() => setCollapsed((value) => !value)}>
            <Icon name="collapse" />
          </button>
        </div>
        <Link to="/applications/new" className="sidebar-add" onClick={() => setMobileOpen(false)}><Icon name="plus" /><span>Add application</span></Link>
          <nav className="sidebar-nav" id="main-navigation" aria-label="Main navigation">
          {sections.map((section) => <div className="sidebar-section" key={section.title}>
            <h2>{section.title}</h2>
            {section.items.map((item) => <NavLink key={item.to} to={item.to} className={({ isActive }) => `sidebar-link${isActive ? ' is-active' : ''}`} title={collapsed ? item.label : undefined} onClick={() => setMobileOpen(false)}>
              <Icon name={item.icon} /><span>{item.label}</span>
            </NavLink>)}
          </div>)}
        </nav>
        <div className="sidebar-bottom">
          <div className="sidebar-tip"><span className="tip-icon"><Icon name="sparkles" /></span><strong>Make your next move count</strong><span>Turn every application into a clear next step.</span><Link to="/analytics" onClick={() => setMobileOpen(false)}>View your insights <span aria-hidden="true">→</span></Link></div>
          <button className="sidebar-user" type="button" onClick={() => { navigate('/profile'); setMobileOpen(false); }} aria-label={`Open profile for ${user?.name ?? 'user'}`}>
            <span className="avatar">{initials(user?.name ?? '')}</span><span className="sidebar-user-copy"><strong>{user?.name}</strong><small>Personal workspace</small></span><Icon name="chevron" />
          </button>
        </div>
      </aside>

      <div className="app-content">
        <header className="app-topbar">
          <button className="mobile-nav-toggle" type="button" aria-label="Open navigation" aria-controls="main-navigation" aria-expanded={mobileOpen} onClick={() => setMobileOpen(true)}><Icon name="menu" /></button>
          <form className="global-search" role="search" onSubmit={onSearch}>
            <Icon name="search" />
            <label className="visually-hidden" htmlFor="global-search">Search applications</label>
            <input id="global-search" type="search" placeholder="Search companies, roles, applications…" value={search} onChange={(event) => setSearch(event.target.value)} />
            <kbd>⌘ K</kbd>
          </form>
          <div className="topbar-actions">
            <Link to="/notifications" className="icon-button notification-button" aria-label={suggestions.data?.length ? `Open notifications, ${suggestions.data.length} pending email suggestions` : 'Open notifications'} title="Notifications">
              <Icon name="bell" />{Boolean(suggestions.data?.length) && <span className="notification-count">{suggestions.data!.length > 9 ? '9+' : suggestions.data!.length}</span>}
            </Link>
            <button className="topbar-logout" type="button" onClick={() => { void logout(); }}>Log out</button>
            <button className="icon-button theme-toggle" type="button" onClick={toggleTheme} aria-label={`Use ${isDark ? 'light' : 'dark'} theme`} title={`Use ${isDark ? 'light' : 'dark'} theme`}><Icon name={isDark ? 'sun' : 'moon'} /></button>
            <div className="profile-menu" ref={menuRef}>
              <button className="profile-trigger" type="button" aria-haspopup="menu" aria-expanded={profileOpen} onClick={() => setProfileOpen((value) => !value)}>
                <span className="avatar">{initials(user?.name ?? '')}</span><span className="profile-trigger-name">{user?.name}</span><Icon name="chevron" />
              </button>
              {profileOpen && <div className="profile-dropdown" role="menu" aria-label="Account menu">
                <div className="dropdown-identity"><strong>{user?.name}</strong><span>{user?.email}</span></div>
                <Link role="menuitem" to="/profile" onClick={() => setProfileOpen(false)}><Icon name="user" />Profile</Link>
                <button role="menuitem" type="button" onClick={() => { setProfileOpen(false); void logout(); }}><Icon name="logout" />Log out</button>
                <button role="menuitem" type="button" onClick={() => { setProfileOpen(false); void logoutAll(); }}><Icon name="logout" />Log out all devices</button>
              </div>}
            </div>
          </div>
        </header>
        <main id="main" className="main-content container" tabIndex={-1}>
          <Outlet />
        </main>
        <footer className="app-footer"><span>JobTrack</span><span>Keep moving forward, one application at a time.</span></footer>
      </div>
    </div>
  );
}
