import { useEffect, useState } from 'react';
import '../shared/ui.css';
import '../operator-portal/operator-portal.css';
import '../farmer-portal/farmer-portal.css';
import '../admin-workspace/admin.css';
import './sarpanch-portal.css';
import { sarpanchApi } from './api';
import { GroupPage } from './pages/GroupPage';
import { BookPage } from './pages/BookPage';
import { BookingsPage } from './pages/BookingsPage';
import { ProfilePage } from './pages/ProfilePage';
import { ErrorNote, Loading } from '../shared/Status';

const tabs = [
  { path: '/sarpanch', label: 'My group', page: GroupPage },
  { path: '/sarpanch/book', label: 'Book machines', page: BookPage },
  { path: '/sarpanch/bookings', label: 'Group bookings', page: BookingsPage },
  { path: '/sarpanch/profile', label: 'Profile', page: ProfilePage },
];

export function SarpanchApp({ account, onSignOut, busy }) {
  const [path, setPath] = useState(location.pathname);
  const [home, setHome] = useState(null);
  const [error, setError] = useState(null);
  useEffect(() => {
    const onPop = () => setPath(location.pathname);
    window.addEventListener('popstate', onPop);
    return () => window.removeEventListener('popstate', onPop);
  }, []);
  useEffect(() => { sarpanchApi.home().then(setHome, setError); }, [path]);

  function navigate(to) {
    history.pushState({}, '', to);
    setPath(location.pathname);
    window.scrollTo(0, 0);
  }
  const route = tabs.find(t => t.path === path.replace(/\/$/, '')) || tabs[0];
  const Page = route.page;
  const setMembers = members => setHome(h => ({ ...h, members }));

  return <div className="app-app sarpanch-app">
    <header className="app-top">
      <a href="/sarpanch" className="workspace-brand" onClick={e => { e.preventDefault(); navigate('/sarpanch'); }}>Dharti<span>360</span></a>
      <span className="app-who">{account.name} · Sarpanch{home?.panchayat ? ' · ' + home.panchayat : ''}</span>
      <button type="button" className="workspace-signout" onClick={onSignOut} disabled={busy}>Sign out</button>
    </header>
    <nav className="app-tabs" aria-label="Sarpanch sections">
      {tabs.map(t => <a key={t.path} href={t.path} aria-current={route.path === t.path ? 'page' : undefined}
        onClick={e => { e.preventDefault(); navigate(t.path); }}>{t.label}</a>)}
    </nav>
    <main className="app-main sp-main">
      {route.path === '/sarpanch/profile' ? <ProfilePage/>
        : !home ? (error ? <ErrorNote error={error}/> : <Loading/>)
        : <Page key={route.path} home={home} setMembers={setMembers} navigate={navigate} account={account}/>}
    </main>
  </div>;
}
