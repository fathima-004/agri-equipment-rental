import { useEffect, useState } from 'react';
import '../shared/ui.css';
import '../operator-portal/operator-portal.css';
import './admin.css';
import { ReportsPage } from './pages/ReportsPage';
import { OrdersPage } from './pages/OrdersPage';
import { TransactionsPage } from './pages/TransactionsPage';
import { EquipmentPage } from './pages/EquipmentPage';
import { PeoplePage } from './pages/PeoplePage';
import { DataPage } from './pages/DataPage';
import { LogPage } from './pages/LogPage';

const tabs = [
  { path: '/admin', label: 'Reports', page: ReportsPage },
  { path: '/admin/orders', label: 'Orders', page: OrdersPage },
  { path: '/admin/transactions', label: 'Transactions', page: TransactionsPage },
  { path: '/admin/equipment', label: 'Equipment', page: EquipmentPage },
  { path: '/admin/people', label: 'People', page: PeoplePage },
  { path: '/admin/data', label: 'All data', page: DataPage },
  { path: '/admin/log', label: 'Admin log', page: LogPage },
];

export function AdminApp({ account, onSignOut, busy }) {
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
  return <div className="app-app admin-app">
    <header className="app-top">
      <a href="/admin" className="workspace-brand" onClick={e => { e.preventDefault(); navigate('/admin'); }}>Dharti<span>360</span></a>
      <span className="app-who">{account.name} · Admin</span>
      <button type="button" className="workspace-signout" onClick={onSignOut} disabled={busy}>Sign out</button>
    </header>
    <nav className="app-tabs" aria-label="Admin sections">
      {tabs.map(t => <a key={t.path} href={t.path} aria-current={route.path === t.path ? 'page' : undefined}
        onClick={e => { e.preventDefault(); navigate(t.path); }}>{t.label}</a>)}
    </nav>
    <main className="app-main admin-main"><Page key={route.path} navigate={navigate} account={account}/></main>
  </div>;
}
