import { createApp } from 'vue';
import { kit, appVersion, githubReleaseUpdater } from '@beedywool/kit';
import '@beedywool/kit/styles.css';
import './styles.css';
import App from './App.vue';
import { router } from './router';
import { APP, MARK, REPO, THEME } from './app';
import { ICONS } from './icons';
import { BeaconNfc } from './lib/nfc';

// The kit's install. Beacon is a Capacitor app on the phone: no service worker or install prompt
// (`pwa: false`, no App card), no sign-in, and its updates are the GitHub releases' APK, checked from
// Settings → About. The repository is private, so the check usually ends on "Open releases" (GitHub's
// sign-in in the browser); a public one would download and install the APK directly.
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
        updates: githubReleaseUpdater({
            repo: REPO,
            current: appVersion(),
            install: (url) => BeaconNfc.installApk({ url }),
            open: (url) => BeaconNfc.openUrl({ url }),
        }),
    })
    .mount('#app');
