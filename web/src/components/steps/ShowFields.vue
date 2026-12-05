<script setup lang="ts">
// Steps that show something: a notification (buttons may run other automations), a popup card over
// any screen, a short message.
import { computed } from 'vue';
import Icon from '@beedywool/kit/components/Icon.vue';
import M3Select from '@beedywool/kit/components/M3Select.vue';
import SwitchRow from '@beedywool/kit/components/SwitchRow.vue';
import TextField from '../TextField.vue';
import { store } from '@/lib/store';
import type { Step } from '@/lib/steps';

const s = defineModel<Step>({ required: true });
defineProps<{ advanced?: boolean }>();
const autos = computed(() => store.automations.map((a) => ({ value: a.id, label: a.name })));
const CLOSE = [
    { value: 0, label: 'When tapped' },
    { value: 3, label: 'After 3 s' },
    { value: 5, label: 'After 5 s' },
    { value: 10, label: 'After 10 s' },
    { value: 30, label: 'After 30 s' },
];
</script>

<template>
    <template v-if="!advanced">
        <template v-if="s.type === 'notify' || s.type === 'popup'">
            <TextField v-model="s.title" label="Title" vars placeholder="Good night" />
            <TextField v-model="s.text" label="Text" multiline vars placeholder="It is {time}." />
        </template>
        <TextField v-else-if="s.type === 'toast'" v-model="s.text" label="Message" vars />
        <template v-if="s.type === 'popup'">
            <M3Select
                :model-value="String(s.seconds ?? 0)"
                :options="CLOSE.map((o) => ({ ...o, value: String(o.value) }))"
                label="Closes"
                @update:model-value="(v: string) => (s.seconds = Number(v))"
            />
            <SwitchRow v-model="s.copy as boolean" label="Copy button" icon="copy" />
        </template>
        <SwitchRow v-else-if="s.type === 'read_tag'" v-model="s.copy as boolean" label="Copy buttons" icon="copy" />
    </template>
    <template v-else-if="s.type === 'notify'">
        <div class="sec-label"><Icon name="bolt" :size="18" /> Buttons that run an automation</div>
        <div v-for="(b, i) in s.buttons" :key="i" class="btnrow">
            <TextField v-model="b.label" label="Button" />
            <M3Select v-model="b.automation" :options="autos" label="Runs" searchable />
            <button
                v-tip="'Remove'"
                type="button"
                class="icon-btn st"
                aria-label="Remove"
                @click="s.buttons!.splice(i, 1)"
            >
                <Icon name="close" />
            </button>
        </div>
        <button
            v-if="(s.buttons?.length ?? 0) < 3"
            type="button"
            class="btn btn-text st add"
            :disabled="!autos.length"
            @click="(s.buttons ??= []).push({ label: '', automation: autos[0]?.value ?? '' })"
        >
            <Icon name="plus" :size="18" /> Add a button
        </button>
    </template>
</template>

<style scoped>
.btnrow {
    display: grid;
    grid-template-columns: 1fr 1fr auto;
    align-items: center;
    gap: 8px;
}
.add {
    align-self: flex-start;
}
</style>
