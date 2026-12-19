import { useEffect, useState } from 'react';
import '../shared/ui.css';
import { HomePage } from './pages/HomePage';
import { BookingsPage } from './pages/BookingsPage';
import { MaintenancePage } from './pages/MaintenancePage';
import { ComplaintsPage } from './pages/ComplaintsPage';
import { MissedCallsPage } from './pages/MissedCallsPage';
import { PaymentsPage } from './pages/PaymentsPage';
import { HistoryPage } from './pages/HistoryPage';

const tabs = [
  { path: '/staff', label: 'Home', page: HomePage },
  { path: '/staff/bookings', label: 'Bookings', page: BookingsPage },
  { path: '/staff/maintenance', label: 'Maintenance', page: MaintenancePage },
  { path: '/staff/complaints', label: 'Complaints', page: ComplaintsPage },
  { path: '/staff/missed-calls', label: 'Missed calls', page: MissedCallsPage },
  { path: '/staff/history', label: 'History', page: HistoryPage },
];
const hidden = [{ path: '/staff/payments', page: PaymentsPage }];

export function StaffApp({ account, onSignOut, busy }) {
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

  const route = [...tabs, ...hidden].find(t => t.path === path.replace(/\/$/, '')) || tabs[0];
  const Page = route.page;

  return <div className="app-app">
    <header className="app-top">
      <a href="/staff" className="workspace-brand" onClick={event => { event.preventDefault(); navigate('/staff'); }}>Dharti<span>360</span></a>
      <span className="app-who">{account.name} · Staff</span>
      <button type="button" className="workspace-signout" onClick={onSignOut} disabled={busy}>Sign out</button>
    </header>
    <nav className="app-tabs" aria-label="Staff sections">
      {tabs.map(t => <a key={t.path} href={t.path} aria-current={route.path === t.path ? 'page' : undefined}
        onClick={event => { event.preventDefault(); navigate(t.path); }}>{t.label}</a>)}
    </nav>
    <main className="app-main"><Page key={route.path} navigate={navigate}/></main>
  </div>;
}
