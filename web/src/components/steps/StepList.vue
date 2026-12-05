<script setup lang="ts">
// A list of steps: one .linked list of sentences with a big icon each, reordered by the drag
// handle, a tap opens the step's editor. "Add a step" under it opens the searchable grid. Used for
// an automation's taps and, nested, inside "Only if…" and "Repeat" steps.
import { computed, ref } from 'vue';
import Icon from '@beedywool/kit/components/Icon.vue';
import StepRow from './StepRow.vue';
import StepPicker from './StepPicker.vue';
import StepDialog from './StepDialog.vue';
import { hasFields } from './fields';
import { newStep, randomHex, type Step, type StepEntry } from '@/lib/steps';
import type { Preset } from '@/lib/presets';
import { toast } from '@beedywool/kit/lib/ui';

const list = defineModel<Step[]>({ required: true });
const props = defineProps<{ addLabel?: string; nested?: boolean; problems?: boolean }>();

const picking = ref(false);
const editing = ref(false);
const current = ref<Step | null>(null);
const isNew = ref(false);

function add(e: StepEntry) {
    picking.value = false;
    const s = newStep(e);
    if (!hasFields(s)) {
        list.value.push(s);
        return;
    }
    current.value = s;
    isNew.value = true;
    editing.value = true;
}
// A preset from Your apps: one row now, its plain steps kept with it; saving puts them in its place
async function addPreset(p: Preset) {
    picking.value = false;
    try {
        const steps = await p.steps();
        const first = steps[0];
        list.value.push({
            id: randomHex(4),
            type: 'preset',
            preset: p.id,
            steps,
            from: first?.from ?? { app: p.source, label: p.label, icon: p.icon },
        });
    } catch {
        toast('This step could not be added. Try again.', true);
    }
}
function edit(i: number) {
    current.value = list.value[i]!;
    isNew.value = false;
    editing.value = true;
}
function done(s: Step) {
    const i = list.value.findIndex((x) => x.id === s.id);
    if (i >= 0) list.value[i] = s;
    else list.value.push(s);
}
function remove(id: string) {
    list.value = list.value.filter((x) => x.id !== id);
}

// --- Drag to reorder: only the handle starts it; the page doesn't scroll while a row is held
const wrap = ref<HTMLElement>();
const drag = ref<{ from: number; to: number; dy: number; h: number } | null>(null);
let startY = 0;
let mids: number[] = [];

function down(i: number, e: PointerEvent) {
    const rows = [...(wrap.value?.children ?? [])] as HTMLElement[];
    const r = rows[i]?.getBoundingClientRect();
    if (!r) return;
    (e.currentTarget as HTMLElement).setPointerCapture(e.pointerId);
    startY = e.clientY;
    mids = rows.map((el) => {
        const b = el.getBoundingClientRect();
        return b.top + b.height / 2;
    });
    drag.value = { from: i, to: i, dy: 0, h: r.height + 2 };
}
function move(e: PointerEvent) {
    const d = drag.value;
    if (!d) return;
    d.dy = e.clientY - startY;
    const y = mids[d.from]! + d.dy;
    let to = d.from;
    while (to < mids.length - 1 && y > mids[to + 1]!) to++;
    while (to > 0 && y < mids[to - 1]!) to--;
    d.to = to;
}
function up() {
    const d = drag.value;
    drag.value = null;
    if (!d || d.from === d.to) return;
    const l = [...list.value];
    const [s] = l.splice(d.from, 1);
    l.splice(d.to, 0, s!);
    list.value = l;
}
// Where each row is drawn while one is held: the held one follows the finger, the ones it passed
// slide by one row (a transform, so nothing reflows)
function shift(i: number): string | undefined {
    const d = drag.value;
    if (!d) return undefined;
    if (i === d.from) return `translateY(${d.dy}px)`;
    if (d.from < d.to && i > d.from && i <= d.to) return `translateY(${-d.h}px)`;
    if (d.from > d.to && i < d.from && i >= d.to) return `translateY(${d.h}px)`;
    return 'translateY(0)';
}
const dragging = computed(() => drag.value !== null);
defineExpose({ add: () => (picking.value = true) });
</script>

<template>
    <div class="steps">
        <TransitionGroup
            v-if="list.length"
            ref="wrap"
            tag="div"
            name="list"
            class="linked list-wrap"
            :class="{ dragging }"
        >
            <StepRow
                v-for="(s, i) in list"
                :key="s.id"
                :step="s"
                :problem="props.problems"
                :held="drag?.from === i"
                :style="{ transform: shift(i) }"
                @edit="edit(i)"
                @grab="(e: PointerEvent) => down(i, e)"
                @drag="move"
                @drop="up"
            />
        </TransitionGroup>
        <button type="button" class="btn btn-tonal st add" @click="picking = true">
            <Icon name="plus" :size="18" /> {{ addLabel ?? 'Add a step' }}
        </button>
        <StepPicker v-model="picking" @pick="add" @preset="addPreset" />
        <StepDialog
            v-if="current"
            v-model="editing"
            :step="current"
            :is-new="isNew"
            :nested="nested"
            @done="done"
            @remove="remove"
        />
    </div>
</template>

<style scoped>
.steps {
    display: flex;
    flex-direction: column;
    gap: 12px;
}
.add {
    align-self: flex-start;
}
/* While a row is held, the others slide on the standard curve; the held one follows at once */
.dragging > :deep(*) {
    transition: transform 0.2s var(--ease);
}
.dragging > :deep(.held) {
    transition: none;
}
</style>
