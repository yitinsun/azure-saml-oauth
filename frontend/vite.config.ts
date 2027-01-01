import { defineConfig } from 'vitest/config';
import react from '@vitejs/plugin-react';

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      '/api': { target: 'http://localhost:8081', changeOrigin: true, xfwd: true },
      '/saml2': { target: 'http://localhost:8081', changeOrigin: true, xfwd: true },
      '/login/saml2': { target: 'http://localhost:8081', changeOrigin: true, xfwd: true },
      '/logout': { target: 'http://localhost:8081', changeOrigin: true, xfwd: true },
    },
  },
  test: {
    environment: 'jsdom',
    setupFiles: './src/setupTests.ts',
  },
});
