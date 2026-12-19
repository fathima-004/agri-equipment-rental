import { StrictMode, useEffect, useState } from 'react';
import { createRoot } from 'react-dom/client';
import './styles.css';

function App() {
  const [status, setStatus] = useState('Checking backend…');

  useEffect(() => {
    const controller = new AbortController();
    fetch('/api/health', { signal: controller.signal })
      .then(response => {
        if (!response.ok) throw new Error('Backend unavailable');
        return response.json();
      })
      .then(data => setStatus(data.status === 'UP' ? 'Backend connected' : 'Backend unavailable'))
      .catch(error => {
        if (error.name !== 'AbortError') setStatus('Backend unavailable');
      });
    return () => controller.abort();
  }, []);

  return (
    <main>
      <h1>Dharti360</h1>
      <p role="status">{status}</p>
    </main>
  );
}

createRoot(document.getElementById('root')).render(
  <StrictMode><App /></StrictMode>,
);
