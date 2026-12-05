<script setup lang="ts">
// Conditions as linked rows ("It is between 22:00 and 07:00", "Charging"), each with its few fields
// inline; "Add a condition" lists the kinds. Used by "Only if…" steps and every step's More options.
import { ref } from 'vue';
import Icon from '@beedywool/kit/components/Icon.vue';
import M3Dialog from '@beedywool/kit/components/M3Dialog.vue';
import M3Slider from '@beedywool/kit/components/M3Slider.vue';
import M3Select from '@beedywool/kit/components/M3Select.vue';
import KindRows from '../KindRows.vue';
import IconChip from '../IconChip.vue';
import ChoiceGroup from '../ChoiceGroup.vue';
import {
    CONDITION_KINDS,
    DAY_CHOICES,
    VAR_COMPARE,
    conditionProblem,
    newCondition,
    type Condition,
    type ConditionType,
} from '@/lib/steps';

const list = defineModel<Condition[]>({ required: true });
const any = defineModel<boolean | undefined>('any');
defineProps<{ problems?: boolean }>();
const adding = ref(false);

const kind = (t: ConditionType) => CONDITION_KINDS.find((k) => k.type === t)!;
function add(t: string) {
    list.value = [...list.value, newCondition(t as ConditionType)];
    adding.value = false;
}
function toggleDay(c: Condition, d: number) {
    const days = new Set(c.days ?? []);
    if (days.has(d)) days.delete(d);
    else days.add(d);
    c.days = [...days].sort();
}
const IS = [
    { value: true, label: 'Yes' },
    { value: false, label: 'No' },
];
const ISNT: Record<string, [string, string]> = {
    charging: ['Charging', 'Not charging'],
    headphones: ['Connected', 'Not connected'],
    dnd: ['On', 'Off'],
    wifi: ['Connected', 'Not connected'],
};
const isChoices = (t: string) => IS.map((c, i) => ({ value: c.value, label: ISNT[t]?.[i] ?? c.label }));
</script>

<template>
    <div class="conds">
        <div v-if="list.length > 1" class="match">
            <ChoiceGroup
                :model-value="!!any"
                :options="[
                    { value: false, label: 'All of these' },
                    { value: true, label: 'Any of these' },
                ]"
                label="Which must hold"
                @update:model-value="(v: boolean) => (any = v)"
            />
        </div>
        <TransitionGroup v-if="list.length" tag="div" name="list" class="linked list-wrap">
            <div v-for="(c, i) in list" :key="i + c.type" class="cond">
                <div class="head">
                    <IconChip :name="kind(c.type).icon" :size="36" />
                    <span class="t">{{ kind(c.type).label }}</span>
                    <button
                        v-tip="'Remove'"
                        type="button"
                        class="icon-btn st"
                        aria-label="Remove"
                        @click="list = list.filter((_, j) => j !== i)"
                    >
                        <Icon name="close" />
                    </button>
                </div>
                <div v-if="c.type === 'time'" class="two">
                    <label class="tf"><span class="lbl">From</span><input v-model="c.from" type="time" /></label>
                    <label class="tf"><span class="lbl">To</span><input v-model="c.to" type="time" /></label>
                </div>
                <div v-else-if="c.type === 'days'" class="days" role="group" aria-label="Days">
                    <button
                        v-for="d in DAY_CHOICES"
                        :key="d.value"
                        type="button"
                        class="day st"
                        :class="{ on: c.days?.includes(d.value) }"
                        :aria-pressed="!!c.days?.includes(d.value)"
                        @click="toggleDay(c, d.value)"
                    >
                        {{ d.label }}
                    </button>
                </div>
                <template v-else-if="c.type === 'wifi'">
                    <label class="tf"
                        ><span class="lbl">Network name</span
                        ><input v-model="c.ssid" autocapitalize="off" placeholder="Home"
                    /></label>
                    <ChoiceGroup
                        :model-value="c.is !== false"
                        :options="isChoices('wifi')"
                        label="Connected"
                        @update:model-value="(v: boolean) => (c.is = v)"
                    />
                </template>
                <template v-else-if="c.type === 'battery'">
                    <ChoiceGroup
                        :model-value="c.op ?? 'below'"
                        :options="[
                            { value: 'below', label: 'Below' },
                            { value: 'above', label: 'Above' },
                        ]"
                        label="Battery"
                        @update:model-value="(v: string) => (c.op = v)"
                    />
                    <div class="level">
                        <M3Slider
                            :model-value="c.level ?? 20"
                            label="Battery level"
                            :value-text="`${c.level ?? 20} %`"
                            @update:model-value="(v: number) => (c.level = v)"
                        />
                        <span class="pct">{{ c.level ?? 20 }} %</span>
                    </div>
                </template>
                <ChoiceGroup
                    v-else-if="c.type === 'charging' || c.type === 'headphones' || c.type === 'dnd'"
                    :model-value="c.is !== false"
                    :options="isChoices(c.type)"
                    :label="kind(c.type).label"
                    @update:model-value="(v: boolean) => (c.is = v)"
                />
                <template v-else-if="c.type === 'var'">
                    <label class="tf"
                        ><span class="lbl">Value&rsquo;s name</span><input v-model="c.name" autocapitalize="off"
                    /></label>
                    <div class="two">
                        <M3Select
                            :model-value="c.op ?? '='"
                            :options="VAR_COMPARE"
                            label="Is"
                            @update:model-value="(v: string) => (c.op = v)"
                        />
                        <label class="tf"
                            ><span class="lbl">This</span><input v-model="c.value" autocapitalize="off"
                        /></label>
                    </div>
                </template>
                <p v-if="problems && conditionProblem(c)" class="small err">{{ conditionProblem(c) }}</p>
            </div>
        </TransitionGroup>
        <button type="button" class="btn btn-tonal st add" @click="adding = true">
            <Icon name="plus" :size="18" /> Add a condition
        </button>
        <M3Dialog v-model="adding" title="Add a condition" sheet>
            <KindRows :kinds="CONDITION_KINDS" @pick="add" />
        </M3Dialog>
    </div>
</template>

<style scoped>
.conds {
    display: flex;
    flex-direction: column;
    gap: 12px;
}
.cond {
    display: flex;
    flex-direction: column;
    gap: 12px;
    padding: 10px 16px 16px;
    background: var(--sch);
    border-radius: var(--row-radius, 16px);
    --select-bg: var(--sect-row, var(--schh));
}
.cond .tf {
    background: var(--sect-row, var(--schh));
}
.head {
    display: flex;
    align-items: center;
    gap: 14px;
    min-height: 44px;
    margin-right: -8px;
}
.t {
    flex: 1;
    font-weight: 500;
}
.two {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: 8px;
}
.days {
    display: grid;
    grid-template-columns: repeat(7, 1fr);
    gap: 4px;
}
.day {
    height: 40px;
    border: none;
    border-radius: 20px;
    background: var(--sect-row, var(--schh));
    color: var(--on-surface);
    font: inherit;
    font-size: 13px;
    font-weight: 600;
    cursor: pointer;
    transition:
        background 0.2s var(--ease),
        color 0.2s var(--ease);
}
.day.on {
    background: var(--primary);
    color: var(--on-primary);
}
.level {
    display: flex;
    align-items: center;
    gap: 14px;
}
.level > :first-child {
    flex: 1;
}
.pct {
    min-width: 48px;
    text-align: right;
    font-variant-numeric: tabular-nums;
}
.add {
    align-self: flex-start;
}
.err {
    margin: 0;
    color: var(--error);
}
</style>
