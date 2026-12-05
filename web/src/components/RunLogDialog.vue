<script setup lang="ts">
// The run log: the last runs of one automation (or all), newest first, each step's outcome.
import { computed } from 'vue';
import M3Dialog from '@beedywool/kit/components/M3Dialog.vue';
import Icon from '@beedywool/kit/components/Icon.vue';
import { ago } from '@/lib/library';
import { store } from '@/lib/store';
import { STEP_ENTRIES, allSteps, type Step } from '@/lib/steps';
import { sentence } from '@/lib/sentence';
import type { RunEntry, StepResult } from '@/lib/nfc';

const open = defineModel<boolean>({ required: true });
const props = defineProps<{ automation?: string }>();

const runs = computed(() => store.runs.filter((r) => !props.automation || r.id === props.automation));
const title = computed(() =>
    props.automation
        ? `${store.automations.find((a) => a.id === props.automation)?.name ?? 'Automation'}: runs`
        : 'Runs'
);
const SOURCES: Record<string, string> = {
    tag: 'Tag',
    try: 'Try it now',
    button: 'Notification button',
    confirm: 'After asking',
    resume: 'After a wait',
};
function stepLabel(r: RunEntry, s: StepResult) {
    const a = store.automations.find((x) => x.id === r.id);
    const step = a ? allSteps(a.turns.flat()).find((x: Step) => x.id === s.id) : undefined;
    return step ? sentence(step) : (STEP_ENTRIES.find((e) => e.type === s.type)?.label ?? s.type);
}
const ICON = { ok: 'done', skipped: 'skipped', failed: 'failed' } as const;
</script>

<template>
    <M3Dialog v-model="open" :title="title" sheet>
        <p v-if="!runs.length" class="muted none">No runs yet.</p>
        <section v-for="r in runs" :key="r.at + r.id" class="run">
            <div class="head">
                <Icon :name="r.ok ? 'done' : 'error'" :size="20" :class="r.ok ? 'ok' : 'bad'" />
                <span class="grow">
                    <span class="t">{{ automation ? (SOURCES[r.source] ?? r.source) : r.name }}</span>
                    <span class="muted small">
                        {{ ago(r.at) }}{{ automation ? '' : ` · ${SOURCES[r.source] ?? r.source}`
                        }}{{ r.turn > 1 ? ` · tap ${r.turn}` : '' }}
                    </span>
                </span>
            </div>
            <div v-if="r.steps.length" class="linked">
                <div v-for="(s, i) in r.steps" :key="i" class="step">
                    <Icon :name="ICON[s.result]" :size="18" :class="s.result" />
                    <span class="grow">
                        <span>{{ stepLabel(r, s) }}</span>
                        <span v-if="s.note" class="muted small">{{ s.note }}</span>
                    </span>
                </div>
            </div>
        </section>
    </M3Dialog>
</template>

<style scoped>
.none {
    margin: 0;
}
.run {
    display: flex;
    flex-direction: column;
    gap: 8px;
}
.head {
    display: flex;
    align-items: center;
    gap: 12px;
}
.head .grow,
.step .grow {
    display: flex;
    flex-direction: column;
    min-width: 0;
}
.t {
    font-weight: 500;
}
.step {
    display: flex;
    align-items: center;
    gap: 12px;
    padding: 10px 14px;
    background: var(--sch);
}
.ok {
    color: var(--ok);
}
.bad,
.failed {
    color: var(--error);
}
.skipped {
    color: var(--on-sv);
}
</style>
