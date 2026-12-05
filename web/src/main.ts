import { createApp } from 'vue';
import { kit, appVersion, githubReleaseUpdater } from '@beedywool/kit';
import '@beedywool/kit/styles.css';
import './styles.css';
import App from './App.vue';
import { router } from './router';
import { APP, MARK, REPO, THEME } from './app';
import { ICONS } from './icons';
import { BeaconNfc } from './lib/nfc';
import { syncTheme } from './lib/themeSync';

// The kit's install. Beacon is a Capacitor app on the phone: no service worker or install prompt
// (`pwa: false`, no App card), no sign-in, and its updates are the GitHub releases' APK, checked from
// Settings → About. The repository is public: the check downloads the newer APK and opens Android's
// installer.
createApp(App)
    .use(router)
    .use(kit, {
        app: APP,
        mark: MARK,
        icons: ICONS,
        router,
        theme: THEME,
        pwa: false,
        settings: { auth: false, appCard: false },
        // A phone app, not a browser: the theme line says what System does
        text: { themeSaved: 'System follows the phone' },
        updates: githubReleaseUpdater({
            repo: REPO,
            current: appVersion(),
            install: (url) => BeaconNfc.installApk({ url }),
            open: (url) => BeaconNfc.openUrl({ url }),
        }),
    })
    .mount('#app');

syncTheme();

// A notification opened Beacon at a page (a chore due → Chores): once loaded, or while open
const openAt = (path: unknown) => {
    if (typeof path === 'string' && path.startsWith('/')) void router.push(path);
};
void BeaconNfc.pendingPath()
    .then((r) => openAt(r.path))
    .catch(() => {});
window.addEventListener('beacon:open', (e) => openAt((e as unknown as { path?: string }).path));
