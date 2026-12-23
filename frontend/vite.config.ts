import { defineConfig, loadEnv } from 'vite';
import react from '@vitejs/plugin-react';

// The frontend always calls the API on the same origin under /api.
// In development (and `vite preview`) Vite forwards /api to the Spring Boot server.
export default defineConfig(({ mode }) => {
  const env = loadEnv(mode, process.cwd(), '');
  const target = env.VITE_PROXY_TARGET || 'http://localhost:8080';
  const proxy = {
    '/api': {
      target,
      changeOrigin: true,
    },
  };

  return {
    plugins: [react()],
    server: {
      port: Number(env.VITE_PORT || 5173),
      host: '0.0.0.0',
      proxy,
    },
    preview: {
      port: Number(env.VITE_PREVIEW_PORT || 4173),
      host: '0.0.0.0',
      proxy,
    },
  };
});
