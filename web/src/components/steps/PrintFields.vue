<script setup lang="ts">
// Print to the home printer (Dell C1660w): a file turned into the printer's language once, now, or
// a page drawn when the tag is tapped (a note, a checklist, a QR code; text may hold {values}).
import { ref } from 'vue';
import Icon from '@beedywool/kit/components/Icon.vue';
import NumField from '@beedywool/kit/components/NumField.vue';
import SwitchRow from '@beedywool/kit/components/SwitchRow.vue';
import ShapeLoader from '@beedywool/kit/components/ShapeLoader.vue';
import { toast } from '@beedywool/kit/lib/ui';
import ChoiceGroup from '../ChoiceGroup.vue';
import TextField from '../TextField.vue';
import { BeaconNfc } from '@/lib/nfc';
import { store } from '@/lib/store';
import type { Step } from '@/lib/steps';

const s = defineModel<Step>({ required: true });
defineProps<{ advanced?: boolean }>();

const busy = ref(false);
async function pick() {
    busy.value = true;
    try {
        const r = await BeaconNfc.encodeFile({ gray: s.value.gray !== false, copies: s.value.copies ?? 1 });
        if (!r?.job) return;
        if (s.value.job && s.value.job !== r.job) void BeaconNfc.dropJob({ job: s.value.job });
        s.value.job = r.job;
        s.value.file = r.file;
        s.value.pages = r.pages;
    } catch (e) {
        toast(e instanceof Error ? e.message : 'This file could not be read.', true);
    } finally {
        busy.value = false;
    }
}
const MODES = [
    { value: 'note', label: 'Note' },
    { value: 'checklist', label: 'Checklist' },
    { value: 'qr', label: 'QR code' },
];
</script>

<template>
    <template v-if="!advanced">
        <template v-if="s.type === 'print_file'">
            <div v-if="s.job" class="chosen">
                <Icon name="pdf" :size="20" />
                <span class="grow ellipsis">{{ s.file }}</span>
                <span class="muted small">{{ s.pages === 1 ? '1 page' : `${s.pages} pages` }}</span>
            </div>
            <SwitchRow
                :model-value="s.gray !== false"
                label="Black and white"
                hint="Uses only black toner."
                icon="print"
                @update:model-value="(v: boolean) => (s.gray = v)"
            />
            <NumField
                :model-value="s.copies ?? 1"
                label="Copies"
                integer
                :min="1"
                :max="20"
                @update:model-value="(v) => (s.copies = v ?? 1)"
            />
            <button type="button" class="btn btn-tonal st pick" :disabled="busy" @click="pick">
                <ShapeLoader v-if="busy" small /><Icon v-else name="filePick" :size="18" />
                {{ s.job ? 'Choose another file' : 'Choose a file' }}
            </button>
            <p class="muted small note">Changing color or copies needs the file chosen again.</p>
        </template>
        <template v-else-if="s.type === 'print_page'">
            <ChoiceGroup v-model="s.mode as string" :options="MODES" label="Page" />
            <TextField v-model="s.title" label="Title" vars placeholder="Shopping" />
            <TextField v-if="s.mode === 'note'" v-model="s.text" label="Text" multiline vars />
            <template v-if="s.mode === 'checklist'">
                <div v-for="(_, i) in s.items" :key="i" class="item">
                    <TextField v-model="s.items![i]" :label="`Item ${i + 1}`" vars />
                    <button
                        v-tip="'Remove'"
                        type="button"
                        class="icon-btn st"
                        aria-label="Remove"
                        @click="s.items!.splice(i, 1)"
                    >
                        <Icon name="close" />
                    </button>
                </div>
                <button type="button" class="btn btn-text st pick" @click="(s.items ??= []).push('')">
                    <Icon name="plus" :size="18" /> Add an item
                </button>
            </template>
            <TextField v-if="s.mode === 'qr'" v-model="s.qr" label="What the code holds" vars placeholder="https://" />
            <SwitchRow v-model="s.date as boolean" label="Print the date" icon="calendar" />
        </template>
        <p class="muted small note">Prints on {{ s.printer || store.printer.host }}.</p>
    </template>
    <template v-else>
        <TextField
            v-model="s.printer"
            label="Another printer (address)"
            :placeholder="store.printer.host"
            inputmode="url"
        />
    </template>
</template>

<style scoped>
.chosen {
    display: flex;
    align-items: center;
    gap: 12px;
    min-height: 52px;
    padding: 0 16px;
    border-radius: 12px;
    background: var(--sch);
}
.item {
    display: flex;
    align-items: center;
    gap: 8px;
}
.item > :first-child {
    flex: 1;
}
.pick {
    align-self: flex-start;
}
.note {
    margin: 0;
}
</style>
