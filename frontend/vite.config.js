import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

const backend = { target: 'http://127.0.0.1:8080', xfwd: true };
const proxy = {
  '/api': backend,
  '/oauth2': backend,
  '/login/oauth2': backend,
};

export default defineConfig({
  plugins: [react()],
  // allowedHosts: a cloudflared quick tunnel, so a phone can open the dev server over https (camera needs it).
  server: { proxy, allowedHosts: ['.trycloudflare.com'] },
  preview: { proxy },
});
