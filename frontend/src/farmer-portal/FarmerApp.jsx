import { useEffect, useState } from 'react';
import '../shared/ui.css';
import './farmer-portal.css';
import { HomePage } from './pages/HomePage';
import { HistoryPage } from './pages/HistoryPage';
import { HelpPage } from './pages/HelpPage';
import { ProfilePage } from './pages/ProfilePage';
import { PaymentsPage } from './pages/PaymentsPage';
import { TransactionsPage } from './pages/TransactionsPage';

const tabs = [
  { path: '/farmer', label: 'Home', page: HomePage },
  { path: '/farmer/bookings', label: 'My bookings', page: HistoryPage },
  { path: '/farmer/transactions', label: 'Payments', page: TransactionsPage },
  { path: '/farmer/help', label: 'Help', page: HelpPage },
  { path: '/farmer/profile', label: 'Profile', page: ProfilePage },
];
const hidden = [{ path: '/farmer/payments', page: PaymentsPage }];

export function FarmerApp({ account, onSignOut, busy }) {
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

  return <div className="app-app farmer-app">
    <header className="app-top">
      <a href="/farmer" className="workspace-brand" onClick={event => { event.preventDefault(); navigate('/farmer'); }}>Dharti<span>360</span></a>
      <span className="app-who">{account.name}</span>
      <button type="button" className="workspace-signout" onClick={onSignOut} disabled={busy}>Sign out</button>
    </header>
    <nav className="app-tabs" aria-label="Farmer sections">
      {tabs.map(t => <a key={t.path} href={t.path} aria-current={route.path === t.path ? 'page' : undefined}
        onClick={event => { event.preventDefault(); navigate(t.path); }}>{t.label}</a>)}
    </nav>
    <main className="app-main"><Page key={route.path} navigate={navigate} account={account}/></main>
  </div>;
}
