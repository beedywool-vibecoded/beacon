<script setup lang="ts">
// Settings: the kit's page without sign-in (General only: Appearance, then Beacon's cards, About with
// the GitHub releases check). Beacon's cards: Phone access (NFC and what Android allows steps),
// Light strip, Printer, Remembered values, and Backup (everything Beacon keeps, as one file).
import { computed, onMounted, ref } from 'vue';
import Icon from '@beedywool/kit/components/Icon.vue';
import SettingsPage from '@beedywool/kit/components/SettingsPage.vue';
import { toast } from '@beedywool/kit/lib/ui';
import { confirmAction } from '@beedywool/kit/lib/confirm';
import { BeaconNfc, type PermissionName, type Permissions } from '@/lib/nfc';
import LightCard from '@/components/LightCard.vue';
import PrinterCard from '@/components/PrinterCard.vue';
import { NEED_TEXT } from '@/lib/steps';
import { nfc, readNfcState } from '@/lib/nfcState';
import { backupName, makeBackup, parseBackup } from '@/lib/backup';
import { clearVars, restoreBackup, store } from '@/lib/store';

const perms = ref<Permissions | null>(null);
async function readAccess() {
    void readNfcState();
    try {
        perms.value = await BeaconNfc.permissions();
    } catch {
        perms.value = null;
    }
}
// Every right a step may need, with what it is for; exact alarms make long waits and chores on time
const ACCESS: { name: PermissionName; label: string; hint: string; icon: string }[] = [
    ...(
        [
            'dnd',
            'notifications',
            'writeSettings',
            'bluetooth',
            'location',
            'localNetwork',
            'callPhone',
            'sendSms',
        ] as const
    ).map((n) => ({ name: n, ...NEED_TEXT[n] })),
    { name: 'exactAlarm', label: 'Alarms on time', hint: 'Long waits and chores to the minute.', icon: 'alarm' },
];
async function allow(n: PermissionName) {
    try {
        perms.value = await BeaconNfc.request({ name: n });
    } catch {
        void readAccess();
    }
}
const vars = computed(() => Object.entries(store.vars));
async function forgetVars() {
    if (await confirmAction('Forget every value?', 'Counters start again from nothing.', 'Forget')) await clearVars();
}
onMounted(() => {
    void readAccess();
    document.addEventListener('visibilitychange', () => document.visibilityState === 'visible' && readAccess());
});

const busy = ref(false);
async function exportBackup() {
    busy.value = true;
    try {
        const text = JSON.stringify(makeBackup(store.tags, store.automations, store.chores), null, 2);
        const { saved } = await BeaconNfc.saveFile({ name: backupName(), text });
        if (saved) toast('Backup saved.');
    } catch {
        toast('The backup was not saved.', true);
    } finally {
        busy.value = false;
    }
}

async function importBackup() {
    busy.value = true;
    try {
        const { text } = await BeaconNfc.openFile();
        if (text === null) return;
        const backup = parseBackup(text);
        const ok = await confirmAction(
            'Replace everything?',
            `Everything is replaced by the backup's ${backup.tags.length} tags, ${backup.automations.length} automations and ${backup.chores.length} chores.`,
            'Replace'
        );
        if (!ok) return;
        await restoreBackup(backup);
        toast('Backup restored.');
    } catch (e) {
        toast(e instanceof Error ? e.message : 'This file could not be read.', true);
    } finally {
        busy.value = false;
    }
}
</script>

<template>
    <SettingsPage :auth="false">
        <template #general>
            <section class="card">
                <div class="card-head">
                    <Icon name="contactless" />
                    <h2>Phone access</h2>
                </div>
                <div class="setting">
                    <Icon name="nfc" :size="20" class="muted" />
                    <div class="grow">
                        <div>NFC</div>
                        <div class="muted small">
                            {{ !nfc.supported ? 'This phone has no NFC.' : nfc.enabled ? 'On.' : 'Off.' }}
                        </div>
                    </div>
                    <button
                        v-if="nfc.supported"
                        type="button"
                        class="btn btn-tonal st"
                        @click="BeaconNfc.openNfcSettings()"
                    >
                        {{ nfc.enabled ? 'Settings' : 'Turn on' }}
                    </button>
                </div>
                <div v-for="x in ACCESS" :key="x.name" class="setting">
                    <Icon :name="x.icon as 'dnd'" :size="20" class="muted" />
                    <div class="grow">
                        <div>{{ x.label }}</div>
                        <div class="muted small">{{ perms?.[x.name] ? 'Allowed.' : x.hint }}</div>
                    </div>
                    <button
                        v-if="perms && !perms[x.name]"
                        type="button"
                        class="btn btn-tonal st"
                        @click="allow(x.name)"
                    >
                        Allow
                    </button>
                </div>
            </section>
            <LightCard />
            <PrinterCard />
            <section class="card">
                <div class="card-head">
                    <Icon name="variable" />
                    <h2>Remembered values</h2>
                </div>
                <div v-if="!vars.length" class="setting">
                    <div class="grow muted small">The step Remember a value keeps them here.</div>
                </div>
                <div v-for="[k, v] in vars" :key="k" class="setting">
                    <div class="grow">
                        <div>{{ k }}</div>
                        <div class="muted small ellipsis">{{ v }}</div>
                    </div>
                </div>
                <div v-if="vars.length" class="setting">
                    <div class="grow" />
                    <button type="button" class="btn btn-text st" @click="forgetVars">Forget all</button>
                </div>
            </section>
            <section class="card">
                <div class="card-head">
                    <Icon name="backup" />
                    <h2>Backup</h2>
                </div>
                <div class="setting">
                    <div class="grow">
                        <div>Tags, automations and chores</div>
                        <div class="muted small">One file, to keep or move to another phone.</div>
                    </div>
                    <div class="acts">
                        <button type="button" class="btn btn-tonal st" :disabled="busy" @click="exportBackup">
                            <Icon name="download" :size="18" /> Export
                        </button>
                        <button type="button" class="btn btn-text st" :disabled="busy" @click="importBackup">
                            <Icon name="restore" :size="18" /> Import
                        </button>
                    </div>
                </div>
            </section>
        </template>
    </SettingsPage>
</template>

<!-- The kit's settings rows, as its own cards use them (a line between rows, none under the head) -->
<style scoped src="@beedywool/kit/components/settingRows.css"></style>
