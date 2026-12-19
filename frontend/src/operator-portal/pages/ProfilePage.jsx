import '../../views/role-home.css';
import { RoleProfileCard } from '../../profile/RoleProfileCard';

export function ProfilePage({ account }) {
  return <>
    <div className="section-title"><h1>Profile</h1><p className="app-muted">{account.email}</p></div>
    <RoleProfileCard role="OPERATOR"/>
  </>;
}
