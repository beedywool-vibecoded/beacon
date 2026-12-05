<script setup lang="ts">
// Settings: the kit's page without sign-in (General only: Appearance, then Beacon's cards, About with
// the GitHub releases check). Beacon's cards: Phone access (NFC, Do Not Disturb) and Backup (export
// and import everything Beacon keeps, as one file).
import { onMounted, ref } from 'vue';
import Icon from '@beedywool/kit/components/Icon.vue';
import SettingsPage from '@beedywool/kit/components/SettingsPage.vue';
import { toast } from '@beedywool/kit/lib/ui';
import { confirmAction } from '@beedywool/kit/lib/confirm';
import { BeaconNfc } from '@/lib/nfc';
import { nfc, readNfcState } from '@/lib/nfcState';
import { backupName, makeBackup, parseBackup } from '@/lib/backup';
import { restoreBackup, store } from '@/lib/store';

const dnd = ref<boolean | null>(null);
async function readAccess() {
    void readNfcState();
    try {
        dnd.value = (await BeaconNfc.permissions()).dnd;
    } catch {
        dnd.value = null;
    }
}
onMounted(() => {
    void readAccess();
    document.addEventListener('visibilitychange', () => document.visibilityState === 'visible' && readAccess());
});

const busy = ref(false);
async function exportBackup() {
    busy.value = true;
    try {
        const text = JSON.stringify(makeBackup(store.tags, store.automations), null, 2);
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
            `Your tags and automations are replaced by the backup's ${backup.tags.length} tags and ${backup.automations.length} automations.`,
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
                <div class="setting">
                    <Icon name="dnd" :size="20" class="muted" />
                    <div class="grow">
                        <div>Do Not Disturb</div>
                        <div class="muted small">
                            {{
                                dnd
                                    ? 'Allowed: automations can change it.'
                                    : 'Needed for Do Not Disturb and silent mode.'
                            }}
                        </div>
                    </div>
                    <button
                        v-if="dnd === false"
                        type="button"
                        class="btn btn-filled st"
                        @click="BeaconNfc.requestDnd()"
                    >
                        Allow
                    </button>
                </div>
            </section>
            <section class="card">
                <div class="card-head">
                    <Icon name="backup" />
                    <h2>Backup</h2>
                </div>
                <div class="setting">
                    <div class="grow">
                        <div>Tags and automations</div>
                        <div class="muted small">One file, to keep or move to another phone.</div>
                    </div>
                </div>
                <div class="btns">
                    <button type="button" class="btn btn-tonal" :disabled="busy" @click="exportBackup">
                        <Icon name="download" :size="18" /> Export
                    </button>
                    <button type="button" class="btn btn-text" :disabled="busy" @click="importBackup">
                        <Icon name="restore" :size="18" /> Import
                    </button>
                </div>
            </section>
        </template>
    </SettingsPage>
</template>

<style scoped>
.setting {
    display: flex;
    align-items: center;
    gap: 16px;
    padding: 14px 0;
    border-top: 1px solid var(--sch);
}
.card-head + .setting {
    border-top: none;
}
.btns {
    display: flex;
    gap: 8px;
    flex-wrap: wrap;
}
</style>
