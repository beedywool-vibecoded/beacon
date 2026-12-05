<script setup lang="ts">
// A step's or a kind's icon in its rounded chip (secondary container): the big icon each step row
// and each tile of "Add a step" starts with.
import Icon from '@beedywool/kit/components/Icon.vue';
import type { IconName } from '@beedywool/kit/components/Icon.vue';

withDefaults(defineProps<{ name: IconName; size?: number; tone?: 'secondary' | 'tertiary' | 'primary' }>(), {
    size: 40,
    tone: 'secondary',
});
</script>

<template>
    <span class="chipic" :class="tone" :style="{ width: `${size}px`, height: `${size}px` }">
        <Icon :name="name" />
    </span>
</template>

<style scoped>
.chipic {
    display: grid;
    place-items: center;
    flex: none;
    border-radius: 14px;
    background: var(--secc);
    color: var(--on-secc);
}
.chipic.tertiary {
    background: var(--tc);
    color: var(--on-tc);
}
.chipic.primary {
    background: var(--pc);
    color: var(--on-pc);
}
</style>
