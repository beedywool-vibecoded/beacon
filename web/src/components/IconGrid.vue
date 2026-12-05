<script setup lang="ts">
// Choosing an icon: a grid of picks, the chosen one filled on its container and rounded to a pill
// (the same as the tag dialog's).
import Icon from '@beedywool/kit/components/Icon.vue';
import type { IconName } from '@beedywool/kit/components/Icon.vue';

const model = defineModel<string>({ required: true });
defineProps<{ icons: IconName[] }>();
</script>

<template>
    <div class="icons" role="radiogroup" aria-label="Icon">
        <button
            v-for="n in icons"
            :key="n"
            v-tip="n"
            type="button"
            role="radio"
            class="pick st"
            :class="{ on: model === n }"
            :aria-checked="model === n"
            :aria-label="n"
            @click="model = n"
        >
            <Icon :name="n" :filled="model === n" />
        </button>
    </div>
</template>

<style scoped>
.icons {
    display: grid;
    grid-template-columns: repeat(auto-fill, minmax(44px, 1fr));
    gap: 6px;
}
.pick {
    display: grid;
    place-items: center;
    height: 44px;
    border: none;
    border-radius: 12px;
    background: var(--sch);
    color: var(--on-sv);
    cursor: pointer;
    transition:
        background 0.2s var(--ease),
        color 0.2s var(--ease),
        border-radius 0.2s var(--ease);
}
.pick.on {
    background: var(--secc);
    color: var(--on-secc);
    border-radius: 22px;
}
</style>
