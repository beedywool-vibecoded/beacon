<script setup lang="ts">
// One step in a list: drag handle, the step's big icon, its sentence (and a second line when it
// holds steps or runs only sometimes), a chevron. The whole row edits it; the handle reorders.
import { computed } from 'vue';
import Icon from '@beedywool/kit/components/Icon.vue';
import IconChip from '../IconChip.vue';
import { conditionSentence, stepIcon, stepProblem, type Step } from '@/lib/steps';
import { sentence } from '@/lib/sentence';

const props = defineProps<{ step: Step; problem?: boolean; held?: boolean }>();
const emit = defineEmits<{ edit: []; grab: [e: PointerEvent]; drag: [e: PointerEvent]; drop: [] }>();

const sub = computed(() => {
    const s = props.step;
    if (props.problem) {
        const p = stepProblem(s);
        if (p) return { text: p, error: true };
    }
    const count = (l?: Step[]) => (l?.length === 1 ? '1 step' : `${l?.length ?? 0} steps`);
    if (s.type === 'if')
        return { text: `Then ${count(s.then)}${s.else?.length ? `, otherwise ${count(s.else)}` : ''}` };
    if (s.type === 'repeat') return { text: count(s.steps) };
    if (s.when?.length)
        return { text: `Only if ${conditionSentence(s.when[0]!).replace(/^./, (c) => c.toLowerCase())}` };
    return null;
});
</script>

<template>
    <div class="row" :class="{ held }">
        <button
            v-tip="'Drag to move'"
            type="button"
            class="handle"
            aria-label="Drag to move"
            @pointerdown.prevent="emit('grab', $event)"
            @pointermove="emit('drag', $event)"
            @pointerup="emit('drop')"
            @pointercancel="emit('drop')"
        >
            <Icon name="drag" :size="20" />
        </button>
        <button type="button" class="main st" @click="emit('edit')">
            <IconChip :name="stepIcon(step)" />
            <span class="txt">
                <span class="sen">{{ sentence(step) }}</span>
                <span v-if="sub" class="small" :class="sub.error ? 'err' : 'muted'">{{ sub.text }}</span>
            </span>
            <Icon name="chevronRight" :size="20" class="muted" />
        </button>
    </div>
</template>

<style scoped>
/* A linked row (corners from .linked's --row-radius), one surface step above the page or dialog */
.row {
    position: relative;
    display: flex;
    align-items: stretch;
    background: var(--sch);
    border-radius: var(--row-radius, 16px);
    overflow: hidden;
}
.row.held {
    z-index: 2;
    background: var(--schh);
    box-shadow: 0 6px 18px rgb(0 0 0 / 0.18);
}
.handle {
    display: grid;
    place-items: center;
    width: 40px;
    flex: none;
    border: none;
    background: none;
    color: var(--on-sv);
    cursor: grab;
    touch-action: none;
}
.held .handle {
    cursor: grabbing;
}
/* The state layer covers the whole row (handle included), with the row's corners */
.main.st {
    position: static;
    overflow: visible;
    border-radius: inherit;
}
.main {
    display: flex;
    align-items: center;
    gap: 14px;
    flex: 1;
    min-width: 0;
    min-height: 68px;
    padding: 10px 14px 10px 0;
    border: none;
    background: none;
    color: var(--on-surface);
    font: inherit;
    text-align: left;
    cursor: pointer;
}
.txt {
    display: flex;
    flex-direction: column;
    gap: 2px;
    flex: 1;
    min-width: 0;
}
.sen {
    font-weight: 500;
    overflow-wrap: anywhere;
}
.err {
    color: var(--error);
}
</style>
