import { useEffect, useState } from 'react';
import '../shared/ui.css';
import './operator-portal.css';
import { TodayPage } from './pages/TodayPage';
import { LeavePage } from './pages/LeavePage';
import { EarningsPage } from './pages/EarningsPage';
import { ReportPage } from './pages/ReportPage';
import { ProfilePage } from './pages/ProfilePage';

const tabs = [
  { path: '/operator', label: 'Today', page: TodayPage },
  { path: '/operator/leave', label: 'Leave', page: LeavePage },
  { path: '/operator/earnings', label: 'Earnings', page: EarningsPage },
  { path: '/operator/report', label: 'Report a problem', page: ReportPage },
  { path: '/operator/profile', label: 'Profile', page: ProfilePage },
];

export function OperatorApp({ account, onSignOut, busy }) {
  const [path, setPath] = useState(location.pathname);
  useEffect(() => {
    const onPop = () => setPath(location.pathname);
    window.addEventListener('popstate', onPop);
    return () => window.removeEventListener('popstate', onPop);
  }, []);

  function navigate(to) {
    history.pushState({}, '', to);
    setPath(location.pathname);
    window.scrollTo(0, 0);
  }

  const route = tabs.find(t => t.path === path.replace(/\/$/, '')) || tabs[0];
  const Page = route.page;

  return <div className="app-app operator-app">
    <header className="app-top">
      <a href="/operator" className="workspace-brand" onClick={event => { event.preventDefault(); navigate('/operator'); }}>Dharti<span>360</span></a>
      <span className="app-who">{account.name} · Operator</span>
      <button type="button" className="workspace-signout" onClick={onSignOut} disabled={busy}>Sign out</button>
    </header>
    <nav className="app-tabs" aria-label="Operator sections">
      {tabs.map(t => <a key={t.path} href={t.path} aria-current={route.path === t.path ? 'page' : undefined}
        onClick={event => { event.preventDefault(); navigate(t.path); }}>{t.label}</a>)}
    </nav>
    <main className="app-main"><Page key={route.path + location.search} navigate={navigate} account={account}/></main>
  </div>;
}
