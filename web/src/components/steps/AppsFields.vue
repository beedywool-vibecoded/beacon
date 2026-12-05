<script setup lang="ts">
// App steps: open an app, one of its shortcuts, one of the owner's web apps at a page, a Tasker
// task, a MacroDroid macro, a Shield pause.
import { computed, onMounted, ref, watch } from 'vue';
import M3Select from '@beedywool/kit/components/M3Select.vue';
import NumField from '@beedywool/kit/components/NumField.vue';
import ShapeLoader from '@beedywool/kit/components/ShapeLoader.vue';
import { toast } from '@beedywool/kit/lib/ui';
import AppPicker from '../AppPicker.vue';
import TextField from '../TextField.vue';
import { OTHER, pwaLink } from '@/lib/pwas';
import { webAppById, webApps } from '@/lib/appStore';
import { BeaconNfc, type ShortcutApp } from '@/lib/nfc';
import type { Step } from '@/lib/steps';

const s = defineModel<Step>({ required: true });
defineProps<{ advanced?: boolean }>();

// Web apps (Settings → Apps), then a typed address. The step keeps the full link and the name too,
// so the native side needs no list and a removed web app's steps still work.
const pwaOptions = computed(() => [
    ...webApps.map((w) => ({ value: w.id, label: w.name, hint: w.url })),
    { value: OTHER, label: 'Another address', hint: 'Type it below' },
]);
watch(
    () => [s.value.app, s.value.path, s.value.type === 'pwa' && s.value.app === OTHER ? s.value.data : ''],
    () => {
        if (s.value.type !== 'pwa' || !s.value.app) return;
        const w = s.value.app === OTHER ? null : webAppById(s.value.app);
        // A web app removed since: the step keeps the link it had
        if (s.value.app !== OTHER && !w) return;
        s.value.url = pwaLink(w ? w.url : (s.value.data ?? ''), s.value.path);
        if (w) s.value.label = w.name;
    },
    { immediate: true }
);
// Switched to a typed address: the old web app's name no longer fits (a Cadence step keeps its own)
watch(
    () => s.value.app,
    (app) => {
        if (s.value.type === 'pwa' && app === OTHER) s.value.label = '';
    }
);

// Shortcuts: apps that make them, then the app's own chooser
const makers = ref<ShortcutApp[] | null>(null);
const maker = ref('');
const busy = ref(false);
onMounted(async () => {
    if (s.value.type !== 'shortcut') return;
    try {
        makers.value = (await BeaconNfc.shortcutApps()).apps;
    } catch {
        makers.value = [];
    }
});
const makerOptions = computed(() => (makers.value ?? []).map((a) => ({ value: a.component, label: a.label })));
async function make() {
    if (!maker.value) return;
    busy.value = true;
    try {
        const r = await BeaconNfc.makeShortcut({ component: maker.value });
        if (r.shortcut) {
            s.value.shortcut = r.shortcut;
            s.value.label = r.label;
        } else toast('No shortcut came back: this app keeps its shortcuts for the home screen.', true);
    } finally {
        busy.value = false;
    }
}
</script>

<template>
    <template v-if="!advanced">
        <AppPicker v-if="s.type === 'open_app'" v-model="s.package as string" @label="(l) => (s.label = l)" />
        <template v-else-if="s.type === 'shortcut'">
            <div v-if="s.shortcut" class="chosen">
                <span class="grow">{{ s.label || 'Shortcut chosen' }}</span>
            </div>
            <ShapeLoader v-if="makers === null" small />
            <M3Select v-else-if="makerOptions.length" v-model="maker" :options="makerOptions" label="App" searchable />
            <p v-else class="muted small note">No app here offers shortcuts.</p>
            <button type="button" class="btn btn-tonal st pick" :disabled="!maker || busy" @click="make">
                {{ s.shortcut ? 'Choose another' : 'Choose a shortcut' }}
            </button>
        </template>
        <template v-else-if="s.type === 'pwa'">
            <M3Select v-model="s.app as string" :options="pwaOptions" label="Web app" />
            <p v-if="!webApps.length" class="muted small note">Add your web apps in Settings, Apps.</p>
            <TextField
                v-if="s.app === OTHER"
                v-model="s.data"
                label="Address"
                type="url"
                inputmode="url"
                placeholder="https://"
            />
            <TextField v-model="s.path" label="Page (optional)" placeholder="/settings" />
            <p class="muted small note">Opens {{ s.url || '…' }}</p>
        </template>
        <template v-else-if="s.type === 'tasker'">
            <TextField v-model="s.name" label="Task name" placeholder="Night mode" />
            <p class="muted small note">In Tasker, allow external access (Preferences → Misc).</p>
        </template>
        <template v-else-if="s.type === 'macrodroid'">
            <TextField v-model="s.name" label="Macro name (sent as macro)" placeholder="Night" />
            <p class="muted small note">In MacroDroid, start the macro with the trigger Intent received.</p>
        </template>
        <NumField
            v-else-if="s.type === 'shield'"
            :model-value="s.minutes ?? 5"
            label="Minutes"
            integer
            :min="1"
            :max="240"
            @update:model-value="(v) => (s.minutes = v ?? 5)"
        />
    </template>
    <template v-else>
        <TextField
            v-if="s.type === 'macrodroid'"
            v-model="s.action"
            label="Intent action"
            hint="The action MacroDroid's trigger waits for."
        />
    </template>
</template>

<style scoped>
.note {
    margin: 0;
}
.pick {
    align-self: flex-start;
}
.chosen {
    display: flex;
    align-items: center;
    min-height: 48px;
    padding: 0 16px;
    border-radius: 12px;
    background: var(--sch);
    font-weight: 500;
}
</style>
