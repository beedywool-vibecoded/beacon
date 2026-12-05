import { fileURLToPath, URL } from 'node:url';
import { defineConfig } from 'vite';
import vue from '@vitejs/plugin-vue';
import { kitPlugin } from '@beedywool/kit/vite';

// The kit's plugin serves and emits /sw-kit.js and keeps the kit out of dependency pre-bundling.
// In development, Vite forwards /api and /auth to the Express server (npm run dev in server/).
export default defineConfig({
    plugins: [vue(), kitPlugin()],
    resolve: { alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) } },
    build: { target: 'es2022' },
    server: {
        proxy: {
            '/api': { target: process.env.API ?? 'http://127.0.0.1:8080', changeOrigin: true },
            '/auth': { target: process.env.API ?? 'http://127.0.0.1:8080', changeOrigin: true },
        },
    },
});
