<script setup lang="ts">
// Settings: the kit's page without sign-in, in tabs. General is the kit's (Appearance, About with the
// GitHub releases check): nothing of Beacon's is general enough to sit there. Beacon's own tabs:
//   Access   what Android lets Beacon do (NFC, notifications, alarms, the alarm screen…, and what some steps need)
//   Devices  the light strip and Shield
//   Apps     the owner's apps whose steps show under "Your apps" (address and token), and the
//            web apps the step "Your web apps" opens
//   Data     the backup file, remembered values, the run log
import { computed, onMounted, onUnmounted, ref } from 'vue';
import Icon, { type IconName } from '@beedywool/kit/components/Icon.vue';
import SettingsPage from '@beedywool/kit/components/SettingsPage.vue';
import type { SettingsTab } from '@beedywool/kit/lib/settingsTabs';
import { toast } from '@beedywool/kit/lib/ui';
import { confirmAction } from '@beedywool/kit/lib/confirm';
import { BeaconNfc, type PermissionName, type Permissions } from '@/lib/nfc';
import LightCard from '@/components/LightCard.vue';
import AppLinksCard from '@/components/AppLinksCard.vue';
import { links, restoreLinks, restoreWebApps, webApps } from '@/lib/appStore';
import WebAppsCard from '@/components/WebAppsCard.vue';
import { NEED_TEXT } from '@/lib/steps';
import { nfc, readNfcState } from '@/lib/nfcState';
import { backupName, makeBackup, parseBackup } from '@/lib/backup';
import { clearRuns, clearVars, restoreBackup, store } from '@/lib/store';

const TABS: SettingsTab[] = [
    { id: 'access', label: 'Access', icon: 'key' },
    { id: 'devices', label: 'Devices', icon: 'devices' },
    { id: 'apps', label: 'Apps', icon: 'yourApps' },
    { id: 'data', label: 'Data', icon: 'backup' },
];

const perms = ref<Permissions | null>(null);
const shield = ref<{ installed: boolean; linked: boolean } | null>(null);
async function readAccess() {
    void readNfcState();
    try {
        perms.value = await BeaconNfc.permissions();
        shield.value = await BeaconNfc.shieldStatus();
    } catch {
        perms.value = null;
    }
}

interface AccessRow {
    name: PermissionName;
    label: string;
    hint: string;
    icon: IconName;
}
// What Beacon itself relies on (tags, reminders, chores, alarms, updates)…
const CORE: AccessRow[] = [
    { name: 'notifications', ...NEED_TEXT.notifications },
    { name: 'exactAlarm', ...NEED_TEXT.exactAlarm },
    { name: 'fullScreen', ...NEED_TEXT.fullScreen },
    { name: 'overlay', ...NEED_TEXT.overlay },
    { name: 'installApps', label: 'Install updates', hint: 'To install a new Beacon from About.', icon: 'download' },
];
// …and what only some steps need
const FOR_STEPS: AccessRow[] = (
    ['dnd', 'writeSettings', 'bluetooth', 'location', 'localNetwork', 'callPhone', 'sendSms'] as const
).map((n) => ({ name: n, ...NEED_TEXT[n] }));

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
async function clearLog() {
    if (await confirmAction('Clear the run log?', 'The list of past runs is emptied.', 'Clear')) await clearRuns();
}

const onVisible = () => document.visibilityState === 'visible' && readAccess();
onMounted(() => {
    void readAccess();
    document.addEventListener('visibilitychange', onVisible);
});
onUnmounted(() => document.removeEventListener('visibilitychange', onVisible));

const busy = ref(false);
async function exportBackup() {
    busy.value = true;
    try {
        const text = JSON.stringify(
            makeBackup(
                store.tags,
                store.automations,
                store.chores,
                new Date(),
                { ...links },
                [...webApps],
                store.alarms
            ),
            null,
            2
        );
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
            `Everything is replaced by the backup's ${backup.tags.length} tags, ${backup.automations.length} automations, ${backup.chores.length} chores and ${backup.alarms?.length ?? 0} alarms.`,
            'Replace'
        );
        if (!ok) return;
        await restoreBackup(backup);
        if (backup.apps && Object.keys(backup.apps).length) await restoreLinks(backup.apps);
        if (backup.webApps?.length) await restoreWebApps(backup.webApps);
        toast('Backup restored.');
    } catch (e) {
        toast(e instanceof Error ? e.message : 'This file could not be read.', true);
    } finally {
        busy.value = false;
    }
}

const shieldText = computed(() => {
    if (!shield.value) return '';
    if (!shield.value.installed) return 'Not installed. Its steps do nothing without it.';
    return shield.value.linked
        ? 'Installed. Steps can turn it on, off or pause it.'
        : 'Installed, but Beacon may not switch it.';
});
</script>

<template>
    <SettingsPage :auth="false" :tabs="TABS" remember>
        <template #tab-access>
            <div class="cols">
                <div class="col">
                    <section class="card">
                        <div class="card-head">
                            <Icon name="contactless" />
                            <h2>Beacon</h2>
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
                        <div v-for="x in CORE" :key="x.name" class="setting">
                            <Icon :name="x.icon" :size="20" class="muted" />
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
                </div>
                <div class="col">
                    <section class="card">
                        <div class="card-head">
                            <Icon name="logic" />
                            <h2>For some steps</h2>
                        </div>
                        <div v-for="x in FOR_STEPS" :key="x.name" class="setting">
                            <Icon :name="x.icon" :size="20" class="muted" />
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
                </div>
            </div>
        </template>

        <template #tab-devices>
            <div class="cols">
                <div class="col">
                    <LightCard />
                </div>
                <div class="col">
                    <section class="card">
                        <div class="card-head">
                            <Icon name="shield" />
                            <h2>Shield</h2>
                        </div>
                        <div class="setting">
                            <Icon :name="shield?.linked ? 'check' : 'info'" :size="20" class="muted" />
                            <div class="grow">
                                <div>Status</div>
                                <div class="muted small">{{ shieldText }}</div>
                            </div>
                        </div>
                    </section>
                </div>
            </div>
        </template>

        <template #tab-apps>
            <div class="cols">
                <div class="col">
                    <AppLinksCard />
                </div>
                <div class="col">
                    <WebAppsCard />
                </div>
            </div>
        </template>

        <template #tab-data>
            <div class="cols">
                <div class="col">
                    <section class="card">
                        <div class="card-head">
                            <Icon name="backup" />
                            <h2>Backup</h2>
                        </div>
                        <div class="setting">
                            <div class="grow">
                                <div>Tags, automations, chores and alarms</div>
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
                    <section class="card">
                        <div class="card-head">
                            <Icon name="runLog" />
                            <h2>Run log</h2>
                        </div>
                        <div class="setting">
                            <div class="grow">
                                <div>Past runs</div>
                                <div class="muted small">
                                    {{
                                        store.runs.length ? `${store.runs.length} kept (the last 50).` : 'Nothing yet.'
                                    }}
                                </div>
                            </div>
                            <button v-if="store.runs.length" type="button" class="btn btn-text st" @click="clearLog">
                                Clear
                            </button>
                        </div>
                    </section>
                </div>
                <div class="col">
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
                </div>
            </div>
        </template>
    </SettingsPage>
</template>

<!-- The kit's settings rows, as its own cards use them (a line between rows, none under the head) -->
<style scoped src="@beedywool/kit/components/settingRows.css"></style>
<style scoped>
/* Two columns of cards like the kit's own tabs (design.md §5: gap 16, one column under 900 px) */
.cols {
    display: flex;
    gap: 16px;
    align-items: flex-start;
}
.col {
    flex: 1 1 0;
    min-width: 0;
    display: flex;
    flex-direction: column;
    gap: 16px;
}
@media (max-width: 900px) {
    .cols {
        flex-direction: column;
        align-items: stretch;
    }
}
</style>
