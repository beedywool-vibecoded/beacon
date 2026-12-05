<script setup lang="ts">
// The big choices (what a record or an action does) as linked option rows: icon, label and one line
// each. In a card the rows sit on --sch; inside a dialog the dialog raises --sch one step for them.
import Icon from '@beedywool/kit/components/Icon.vue';
import type { IconName } from '@beedywool/kit/components/Icon.vue';

defineProps<{ kinds: { type: string; label: string; icon: IconName; hint?: string }[] }>();
const emit = defineEmits<{ pick: [type: string] }>();
</script>

<template>
    <div class="linked kinds">
        <button v-for="k in kinds" :key="k.type" type="button" class="kind st" @click="emit('pick', k.type)">
            <span class="ic"><Icon :name="k.icon" :size="20" /></span>
            <span class="txt">
                <span>{{ k.label }}</span>
                <span v-if="k.hint" class="muted small">{{ k.hint }}</span>
            </span>
        </button>
    </div>
</template>

<style scoped>
.kind {
    display: flex;
    align-items: center;
    gap: 14px;
    min-height: 64px;
    padding: 10px 16px;
    border: none;
    background: var(--sch);
    color: var(--on-surface);
    font: inherit;
    text-align: left;
    cursor: pointer;
}
.ic {
    display: grid;
    place-items: center;
    width: 36px;
    height: 36px;
    flex: none;
    border-radius: 12px;
    background: var(--secc);
    color: var(--on-secc);
}
.txt {
    display: flex;
    flex-direction: column;
    min-width: 0;
}
</style>
