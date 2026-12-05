import { createRouter, createWebHistory } from 'vue-router';
import TagsView from './views/TagsView.vue';
import { afterPageLeave } from '@beedywool/kit/lib/pageLeave';
import { pageKey } from '@beedywool/kit/lib/settingsTabs';

// meta.title: the page's title; meta.tabs: one page whatever its tab (/settings/general)
export const router = createRouter({
    history: createWebHistory(),
    routes: [
        { path: '/', name: 'tags', component: TagsView },
        {
            path: '/tag/:uid',
            name: 'tag',
            component: () => import('./views/TagView.vue'),
            meta: { title: 'Tag' },
        },
        { path: '/write', name: 'write', component: () => import('./views/WriteView.vue'), meta: { title: 'Write' } },
        {
            path: '/automations',
            name: 'automations',
            component: () => import('./views/AutomationsView.vue'),
            meta: { title: 'Automations' },
        },
        {
            path: '/chores',
            name: 'chores',
            component: () => import('./views/ChoresView.vue'),
            meta: { title: 'Chores' },
        },
        {
            path: '/alarms',
            name: 'alarms',
            component: () => import('./views/AlarmsView.vue'),
            meta: { title: 'Alarms' },
        },
        {
            path: '/settings/:tab?',
            name: 'settings',
            component: () => import('./views/SettingsView.vue'),
            meta: { title: 'Settings', tabs: true },
        },
        { path: '/:rest(.*)*', redirect: '/' },
    ],
    scrollBehavior: (to, from, saved) =>
        pageKey(to) === pageKey(from) ? undefined : afterPageLeave().then(() => saved ?? { top: 0 }),
});
