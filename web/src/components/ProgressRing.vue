<script setup lang="ts">
// How much of a chore's time has passed: a ring around its icon, green on time, amber due soon, red
// overdue (the kit's fixed status colors, so a state always reads the same).
import Icon from '@beedywool/kit/components/Icon.vue';
import type { IconName } from '@beedywool/kit/components/Icon.vue';
import type { ChoreState } from '@/lib/chores';

const props = withDefaults(defineProps<{ progress: number; state: ChoreState; icon: IconName; size?: number }>(), {
    size: 56,
});
const R = 24;
const C = 2 * Math.PI * R;
</script>

<template>
    <span class="ring" :class="state" :style="{ width: `${size}px`, height: `${size}px` }">
        <svg viewBox="0 0 56 56" aria-hidden="true">
            <circle class="track" cx="28" cy="28" :r="R" />
            <circle
                class="bar"
                cx="28"
                cy="28"
                :r="R"
                :stroke-dasharray="C"
                :stroke-dashoffset="C * (1 - props.progress)"
            />
        </svg>
        <Icon :name="icon" :filled="state === 'due'" />
    </span>
</template>

<style scoped>
.ring {
    position: relative;
    display: grid;
    place-items: center;
    flex: none;
}
svg {
    position: absolute;
    inset: 0;
    rotate: -90deg;
}
circle {
    fill: none;
    stroke-width: 5;
}
.track {
    stroke: var(--sch);
}
.bar {
    stroke: var(--ok);
    stroke-linecap: round;
    transition: stroke-dashoffset 0.6s var(--ease-decel);
}
.soon .bar {
    stroke: var(--warn);
}
.due .bar {
    stroke: var(--bad);
}
.due {
    color: var(--bad);
}
</style>
