<script setup lang="ts">
// Root: the app lock screen first (nothing of the app is rendered behind the PIN), then pages
// marked `meta.public` (no sign-in), the sign-in screen, or the shell with the current page.
import { pageLeft } from '@beedywool/kit/lib/pageLeave';
import { computed, onMounted, watch } from 'vue';
import { useRoute } from 'vue-router';
import AppShell from '@beedywool/kit/components/AppShell.vue';
import AppSnackbar from '@beedywool/kit/components/AppSnackbar.vue';
import ShapeLoader from '@beedywool/kit/components/ShapeLoader.vue';
import ConfirmDialog from '@beedywool/kit/components/ConfirmDialog.vue';
import AppLockScreen from '@beedywool/kit/components/AppLockScreen.vue';
import LoginView from './views/LoginView.vue';
import { NAV } from './app';
import { checkSession, loggedIn } from '@beedywool/kit/lib/api';
import { appLocked } from '@beedywool/kit/lib/applock';
import { pageKey as keyOf } from '@beedywool/kit/lib/settingsTabs';

const route = useRoute();
// The settings tabs share one page (meta.tabs): switching a tab glides inside it
const pageKey = computed(() => keyOf(route));
const isPublic = computed(() => Boolean(route.meta.public));
onMounted(() => {
    if (!isPublic.value) void checkSession();
});
watch(isPublic, (pub) => !pub && loggedIn.value === null && void checkSession());
</script>

<template>
    <AppLockScreen v-if="appLocked && !isPublic" />
    <template v-else>
        <RouterView v-if="isPublic" />
        <div v-else-if="loggedIn === null" class="boot"><ShapeLoader /></div>
        <LoginView v-else-if="!loggedIn" />
        <AppShell v-else :nav="NAV">
            <RouterView v-slot="{ Component }">
                <Transition name="page" mode="out-in" @after-leave="pageLeft">
                    <component :is="Component" :key="pageKey" />
                </Transition>
            </RouterView>
        </AppShell>
    </template>
    <ConfirmDialog />
    <AppSnackbar />
</template>

<style scoped>
.boot {
    min-height: 100vh;
    display: grid;
    place-items: center;
}
</style>
