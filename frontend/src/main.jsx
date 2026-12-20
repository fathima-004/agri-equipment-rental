import { StrictMode, Suspense, lazy } from 'react';
import { createRoot } from 'react-dom/client';
import LoginPage from './login/LoginPage';
import './styles.css';
import './login/login.css';
import './shared/theme.css';

// /inspection-lab: guided capture and compare test page, no sign-in, nothing uploaded.
const InspectionLab = lazy(() => import('./inspection/InspectionLab'));
const page = location.pathname.startsWith('/inspection-lab') ? <Suspense><InspectionLab/></Suspense> : <LoginPage/>;

createRoot(document.getElementById('root')).render(<StrictMode>{page}</StrictMode>);
