import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import tailwindcss from '@tailwindcss/vite';

// Em desenvolvimento (npm run dev), o Vite faz o papel do gateway: encaminha cada prefixo
// /api/... para o microsserviço dono dele (mesma tabela do nginx.conf usado no Docker).
// Assim o navegador fala com uma única origem e o cookie de refresh funciona sem CORS.
const auth = 'http://localhost:8081';
const account = 'http://localhost:8082';
const payment = 'http://localhost:8083';
const transaction = 'http://localhost:8084';
const notification = 'http://localhost:8085';

export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    port: 5173,
    proxy: {
      '/api/auth': auth,
      '/api/users': auth,
      '/api/admin/users': auth,
      '/api/admin/accounts': account,
      '/api/accounts': account,
      '/api/transfers': account,
      '/api/payments': payment,
      '/api/transactions': transaction,
      '/api/dashboard': transaction,
      '/api/notifications': notification,
    },
  },
});
