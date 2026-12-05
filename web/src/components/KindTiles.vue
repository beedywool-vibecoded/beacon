<script setup lang="ts">
// A grid of big choices (what a record or an action does): icon, label and one line each.
import Icon from '@beedywool/kit/components/Icon.vue';
import type { IconName } from '@beedywool/kit/components/Icon.vue';

defineProps<{ kinds: { type: string; label: string; icon: IconName; hint?: string }[] }>();
const emit = defineEmits<{ pick: [type: string] }>();
</script>

<template>
    <div class="kinds">
        <button v-for="k in kinds" :key="k.type" type="button" class="kind" @click="emit('pick', k.type)">
            <span class="ic"><Icon :name="k.icon" /></span>
            <span class="txt">
                <span>{{ k.label }}</span>
                <span v-if="k.hint" class="muted small">{{ k.hint }}</span>
            </span>
        </button>
    </div>
</template>

<style scoped>
.kinds {
    display: grid;
    grid-template-columns: repeat(auto-fill, minmax(min(240px, 100%), 1fr));
    gap: 10px;
}
.kind {
    display: flex;
    align-items: center;
    gap: 14px;
    min-height: 64px;
    padding: 10px 14px;
    border: none;
    border-radius: 16px;
    background: var(--sch);
    color: var(--on-surface);
    font: inherit;
    text-align: left;
    cursor: pointer;
    transition: border-radius 0.2s var(--ease);
}
.kind:active {
    border-radius: 24px;
}
@media (hover: hover) {
    .kind:hover {
        background: color-mix(in srgb, var(--on-surface) 8%, var(--sch));
    }
}
.ic {
    display: grid;
    place-items: center;
    width: 40px;
    height: 40px;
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
