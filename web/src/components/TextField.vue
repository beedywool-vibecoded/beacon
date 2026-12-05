<script setup lang="ts">
// A filled text field; with `vars`, a trailing button inserts a {value} at the caret (the time, the
// date, the battery, a remembered value, a web answer). Someone who never taps it loses nothing.
import { computed, nextTick, ref } from 'vue';
import M3Menu from '@beedywool/kit/components/M3Menu.vue';
import { BUILTIN_VARS } from '@/lib/steps';
import { store } from '@/lib/store';

const model = defineModel<string | undefined>({ required: true });
const props = defineProps<{
    label: string;
    placeholder?: string;
    multiline?: boolean;
    vars?: boolean;
    hint?: string;
    type?: string;
    inputmode?: 'text' | 'url' | 'tel' | 'email' | 'numeric' | 'decimal';
    maxlength?: number;
}>();
const el = ref<HTMLInputElement | HTMLTextAreaElement>();

const items = computed(() =>
    [
        ...BUILTIN_VARS.map((v) => ({ name: v.name, hint: v.hint })),
        ...Object.keys(store.vars).map((name) => ({ name, hint: '' })),
    ].map((v) => ({
        label: `{${v.name}}${v.hint ? `  ${v.hint}` : ''}`,
        icon: 'variable' as const,
        run: () => insert(`{${v.name}}`),
    }))
);
async function insert(t: string) {
    const f = el.value;
    const v = model.value ?? '';
    const at = f?.selectionStart ?? v.length;
    const end = f?.selectionEnd ?? at;
    model.value = v.slice(0, at) + t + v.slice(end);
    await nextTick();
    f?.focus();
    f?.setSelectionRange(at + t.length, at + t.length);
}
const auto = () => {
    const f = el.value;
    if (f instanceof HTMLTextAreaElement) {
        f.style.height = 'auto';
        f.style.height = `${f.scrollHeight}px`;
    }
};
</script>

<template>
    <div class="tf tfv">
        <label class="in">
            <span class="lbl">{{ label }}</span>
            <textarea
                v-if="multiline"
                ref="el"
                v-model="model"
                rows="2"
                :placeholder="placeholder"
                :maxlength="maxlength"
                @input="auto"
            />
            <input
                v-else
                ref="el"
                v-model="model"
                :type="props.type ?? 'text'"
                :inputmode="inputmode"
                autocapitalize="off"
                :placeholder="placeholder"
                :maxlength="maxlength"
            />
            <span v-if="hint" class="hint">{{ hint }}</span>
        </label>
        <M3Menu v-if="vars" :items="items" icon="variable" label="Insert a value" />
    </div>
</template>

<style scoped>
.tfv {
    flex-direction: row;
    align-items: center;
    gap: 4px;
    padding-right: 4px;
}
.in {
    display: flex;
    flex-direction: column;
    flex: 1;
    min-width: 0;
}
</style>
