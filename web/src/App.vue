<script setup lang="ts">
// Root: the shell with the current page once the phone's data is loaded, the dialog that waits for a
// tag, confirmations and the snackbar. No sign-in, no app lock: everything stays on the phone.
import { computed, onMounted } from 'vue';
import { useRoute } from 'vue-router';
import { App as CapApp } from '@capacitor/app';
import { pageLeft } from '@beedywool/kit/lib/pageLeave';
import AppShell from '@beedywool/kit/components/AppShell.vue';
import AppSnackbar from '@beedywool/kit/components/AppSnackbar.vue';
import ShapeLoader from '@beedywool/kit/components/ShapeLoader.vue';
import ConfirmDialog from '@beedywool/kit/components/ConfirmDialog.vue';
import { pageKey as keyOf } from '@beedywool/kit/lib/settingsTabs';
import HoldTagDialog from './components/HoldTagDialog.vue';
import { NAV } from './app';
import { loadStore, refreshScans, store } from './lib/store';
import { loadLinks, loadWebApps } from './lib/appStore';

const route = useRoute();
const pageKey = computed(() => keyOf(route));

onMounted(() => {
    void loadStore();
    void loadLinks();
    void loadWebApps();
    // Tags scanned while Beacon was in the background (the automation activity notes when)
    void CapApp.addListener('resume', () => void refreshScans()).catch(() => {});
});
</script>

<template>
    <div v-if="!store.loaded" class="boot"><ShapeLoader /></div>
    <AppShell v-else :nav="NAV">
        <RouterView v-slot="{ Component }">
            <Transition name="page" mode="out-in" @after-leave="pageLeft">
                <component :is="Component" :key="pageKey" />
            </Transition>
        </RouterView>
    </AppShell>
    <HoldTagDialog />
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
