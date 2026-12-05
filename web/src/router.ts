import { createRouter, createWebHistory } from 'vue-router';
import HomeView from './views/HomeView.vue';
import { afterPageLeave } from '@beedywool/kit/lib/pageLeave';
import { pageKey } from '@beedywool/kit/lib/settingsTabs';

// meta.title: the tab's title ("Settings · Template"); meta.public: shown without sign-in;
// meta.tabs: one page whatever its tab (/settings/account), see pageKey
export const router = createRouter({
    history: createWebHistory(),
    routes: [
        { path: '/', name: 'home', component: HomeView },
        {
            path: '/components',
            name: 'components',
            component: () => import('./views/ComponentsView.vue'),
            meta: { title: 'Components' },
        },
        {
            path: '/settings/:tab?',
            name: 'settings',
            component: () => import('./views/SettingsView.vue'),
            meta: { title: 'Settings', tabs: true },
        },
        { path: '/:rest(.*)*', redirect: '/' },
    ],
    // A new page: scroll once the old one has faded out, so it never jumps while leaving. Another tab
    // of the same page keeps the scroll (TabPanels glides it).
    scrollBehavior: (to, from, saved) =>
        pageKey(to) === pageKey(from) ? undefined : afterPageLeave().then(() => saved ?? { top: 0 }),
});
