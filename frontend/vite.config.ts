import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': {
        target: 'http://127.0.0.1:8080',
        changeOrigin: true,
        configure: (proxy) => {
          proxy.on('error', (_err, req, res) => {
            if ('writeHead' in res && !res.headersSent) {
              res.writeHead(503, { 'Content-Type': 'application/problem+json' });
              res.end(
                JSON.stringify({
                  status: 503,
                  title: 'Backend Unavailable',
                  detail: 'Spring Boot backend (127.0.0.1:8080) is not running or unreachable.',
                  instance: req.url ?? '/api',
                }),
              );
            }
          });
        },
      },
    },
  },
});
