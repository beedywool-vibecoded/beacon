<script setup lang="ts">
// Logic: wait, only if (with otherwise), repeat, remember a value, mark a chore done.
import { computed, defineAsyncComponent } from 'vue';
import Icon from '@beedywool/kit/components/Icon.vue';
import M3Select from '@beedywool/kit/components/M3Select.vue';
import NumField from '@beedywool/kit/components/NumField.vue';
import ChoiceGroup from '../ChoiceGroup.vue';
import TextField from '../TextField.vue';
import ConditionList from './ConditionList.vue';
import { VAR_OPS, type Step } from '@/lib/steps';
import { store } from '@/lib/store';

// StepList opens this editor, which holds StepLists: loaded when used, so the files don't import
// each other at start
const StepList = defineAsyncComponent(() => import('./StepList.vue'));

const s = defineModel<Step>({ required: true });
defineProps<{ advanced?: boolean; problems?: boolean }>();

const UNITS = [
    { value: 1, label: 'Seconds' },
    { value: 60, label: 'Minutes' },
    { value: 3600, label: 'Hours' },
];
const unit = computed({
    get: () => ((s.value.seconds ?? 0) >= 3600 && (s.value.seconds ?? 0) % 3600 === 0 ? 3600 : (s.value.seconds ?? 0) >= 60 && (s.value.seconds ?? 0) % 60 === 0 ? 60 : 1), // prettier-ignore
    set: (u: number) => (s.value.seconds = Math.max(1, Math.round((s.value.seconds ?? 1) / unit.value)) * u),
});
const amount = computed({
    get: () => Math.round((s.value.seconds ?? 0) / unit.value),
    set: (v: number | null) => (s.value.seconds = Math.max(1, v ?? 1) * unit.value),
});
const varRef = computed(() => `{${s.value.name || 'name'}}`);
const chores = computed(() => store.chores.map((c) => ({ value: c.id, label: c.name })));
</script>

<template>
    <template v-if="!advanced">
        <template v-if="s.type === 'wait'">
            <div class="two">
                <NumField v-model="amount" label="Wait" integer :min="1" :max="10080" />
                <M3Select
                    :model-value="String(unit)"
                    :options="UNITS.map((u) => ({ ...u, value: String(u.value) }))"
                    label="Unit"
                    @update:model-value="(v: string) => (unit = Number(v))"
                />
            </div>
            <p v-if="(s.seconds ?? 0) > 30" class="muted small note">
                Over 30 s, the rest runs from an alarm: apps may not open then.
            </p>
        </template>
        <template v-else-if="s.type === 'if'">
            <div class="sec-label"><Icon name="branch" :size="18" /> When</div>
            <ConditionList v-model="s.conds as never" v-model:any="s.any" :problems="problems" />
            <div class="sec-label"><Icon name="check" :size="18" /> Then</div>
            <StepList v-model="s.then as Step[]" nested :problems="problems" />
            <div class="sec-label"><Icon name="close" :size="18" /> Otherwise</div>
            <StepList v-model="s.else as Step[]" nested :problems="problems" />
        </template>
        <template v-else-if="s.type === 'repeat'">
            <NumField
                :model-value="s.times ?? 3"
                label="Times"
                integer
                :min="1"
                :max="100"
                @update:model-value="(v) => (s.times = v ?? 1)"
            />
            <div class="sec-label"><Icon name="repeat" :size="18" /> Steps to repeat</div>
            <StepList v-model="s.steps as Step[]" nested :problems="problems" />
        </template>
        <template v-else-if="s.type === 'set_var'">
            <TextField v-model="s.name" label="Value's name" placeholder="count" />
            <M3Select v-model="s.op as string" :options="VAR_OPS" label="Do" />
            <TextField
                v-if="s.op === 'set' || s.op === 'add' || s.op === 'subtract'"
                v-model="s.value"
                label="Value"
                vars
            />
            <p class="muted small note">Use it in any text as {{ varRef }}.</p>
        </template>
        <template v-else-if="s.type === 'chore_done'">
            <M3Select v-if="chores.length" v-model="s.chore as string" :options="chores" label="Chore" />
            <p v-else class="muted small note">Add a chore in Chores first.</p>
        </template>
    </template>
    <template v-else-if="s.type === 'wait'">
        <ChoiceGroup
            :model-value="s.mode === 'exact'"
            :options="[
                { value: false, label: 'About then' },
                { value: true, label: 'Exactly' },
            ]"
            label="Long waits"
            @update:model-value="(v: boolean) => (s.mode = v ? 'exact' : undefined)"
        />
    </template>
</template>

<style scoped>
.two {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: 8px;
}
.note {
    margin: 0;
}
</style>
