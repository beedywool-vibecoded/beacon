import { createApp } from 'vue';
import { kit } from '@beedywool/kit';
import '@beedywool/kit/styles.css';
import './styles.css';
import App from './App.vue';
import { router } from './router';
import { APP, MARK, THEME } from './app';
import { ICONS } from './icons';

// The kit's install: theme first (the first paint has the right colors, the Launcher's in its frame),
// then the PWA, tooltips, tab titles, the app lock and the Launcher's links. Every optional feature
// the template shows is on here; a new app turns off what its owner didn't ask for (docs/new-app.md).
createApp(App)
    .use(router)
    .use(kit, {
        app: APP,
        mark: MARK,
        icons: ICONS,
        router,
        theme: THEME,
        lock: true,
        launcherLink: true,
        // Settings: notifications under Account (PushControl on /api/push)
        settings: { push: '/push' },
    })
    .mount('#app');
