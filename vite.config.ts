import preact from '@preact/preset-vite';
import { VitePWA } from 'vite-plugin-pwa';
import { defineConfig } from 'vitest/config';

export default defineConfig({
  // Relative paths so the build works from any folder, e.g. GitHub Pages' /nc-permit-deck/.
  base: './',
  plugins: [
    preact(),
    VitePWA({
      // Ask before updating, so a new version never reloads the page mid-session.
      registerType: 'prompt',
      injectRegister: false,
      includeAssets: ['favicon.svg', 'icons/apple-touch-icon.png'],
      manifest: {
        id: './',
        name: 'NC Permit Deck',
        short_name: 'Permit Deck',
        description:
          'Flashcards and practice tests for the North Carolina learner permit knowledge test. Free, offline, no account.',
        lang: 'en-US',
        start_url: './',
        scope: './',
        display: 'standalone',
        orientation: 'any',
        theme_color: '#13294B',
        background_color: '#F8FAFC',
        categories: ['education'],
        icons: [
          { src: 'icons/icon-192.png', sizes: '192x192', type: 'image/png', purpose: 'any' },
          { src: 'icons/icon-512.png', sizes: '512x512', type: 'image/png', purpose: 'any' },
          { src: 'icons/maskable-512.png', sizes: '512x512', type: 'image/png', purpose: 'maskable' },
        ],
      },
      workbox: {
        // Everything the app needs, including the Anki exporter's SQLite engine, works offline.
        globPatterns: ['**/*.{js,css,html,svg,png,woff2,wasm}'],
        // The content is English; other scripts' font subsets load on demand if ever needed.
        globIgnores: ['**/*-{cyrillic,cyrillic-ext,greek,greek-ext,vietnamese}-wght-*.woff2'],
        maximumFileSizeToCacheInBytes: 4 * 1024 * 1024,
        cleanupOutdatedCaches: true,
      },
    }),
  ],
  test: {
    environment: 'node',
    include: ['test/**/*.test.{ts,tsx}'],
  },
});
