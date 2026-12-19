import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import LoginPage from './login/LoginPage';
import './styles.css';
import './login/login.css';

createRoot(document.getElementById('root')).render(<StrictMode><LoginPage /></StrictMode>);
