<script setup lang="ts">
// Waiting for a tag (lib/scan.ts): one floating dialog with the shape loader and one line, Cancel to
// stop. When a write meets a password, the same dialog asks for it and the wait starts again.
import { computed, nextTick, ref, watch } from 'vue';
import M3Dialog from '@beedywool/kit/components/M3Dialog.vue';
import ShapeLoader from '@beedywool/kit/components/ShapeLoader.vue';
import { cancelScan, scanState } from '@/lib/scan';

const open = computed({
    get: () => scanState.open && !scanState.asking,
    // The <dialog>'s close event is async: when one wait ends and the next starts at once, the old
    // close arrives after the new wait opened and would cancel it (reader mode off, the tap missed)
    set: (v) => !v && scanState.open && !scanState.asking && Date.now() - scanState.since > 400 && cancelScan(),
});
const asking = computed({
    get: () => Boolean(scanState.asking),
    set: (v) => !v && scanState.asking?.(null),
});
const password = ref('');
const field = ref<HTMLInputElement>();
watch(asking, async (v) => {
    if (!v) return;
    password.value = '';
    await nextTick();
    field.value?.focus();
});
function send() {
    if (password.value) scanState.asking?.(password.value);
}
</script>

<template>
    <M3Dialog v-model="open" :title="scanState.title" no-close>
        <div class="wait">
            <ShapeLoader contained />
            <p class="muted">{{ scanState.hint }}</p>
        </div>
        <template #actions>
            <button type="button" class="btn btn-text st" @click="cancelScan">Cancel</button>
        </template>
    </M3Dialog>
    <M3Dialog v-model="asking" title="This tag has a password" no-close>
        <form class="ask" @submit.prevent="send">
            <label class="tf">
                <span class="lbl">Password</span>
                <input ref="field" v-model="password" type="password" autocomplete="off" />
            </label>
        </form>
        <template #actions>
            <button type="button" class="btn btn-text st" @click="asking = false">Cancel</button>
            <button type="button" class="btn btn-filled st" :disabled="!password" @click="send">Continue</button>
        </template>
    </M3Dialog>
</template>

<style scoped>
.wait {
    display: flex;
    flex-direction: column;
    align-items: center;
    gap: 16px;
    padding: 8px 0;
    text-align: center;
}
.wait p {
    margin: 0;
}
.ask {
    display: flex;
    flex-direction: column;
    gap: 16px;
}
</style>
