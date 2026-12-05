<script setup lang="ts">
// Making or changing a chore: name, icon, and when it is due again (every N hours or days from the
// last time, or fixed days at a time). A short form: a floating dialog.
import { computed, ref, watch } from 'vue';
import M3Dialog from '@beedywool/kit/components/M3Dialog.vue';
import NumField from '@beedywool/kit/components/NumField.vue';
import Icon from '@beedywool/kit/components/Icon.vue';
import ChoiceGroup from './ChoiceGroup.vue';
import IconGrid from './IconGrid.vue';
import { CHORE_ICONS, choreProblem, type Chore } from '@/lib/chores';
import { DAY_CHOICES } from '@/lib/steps';

const open = defineModel<boolean>({ required: true });
const props = defineProps<{ chore: Chore; isNew: boolean }>();
const emit = defineEmits<{ save: [c: Chore] }>();

const edit = ref<Chore>(JSON.parse(JSON.stringify(props.chore)) as Chore);
const tried = ref(false);
// Both kinds keep their values while the person switches between them
const every = ref({ every: 3, unit: 'days' as 'hours' | 'days' });
const weekly = ref({ days: [2] as number[], time: '20:00' });
watch(
    open,
    (v) => {
        if (!v) return;
        edit.value = JSON.parse(JSON.stringify(props.chore)) as Chore;
        const s = edit.value.schedule;
        if (s.kind === 'every') every.value = { every: s.every, unit: s.unit };
        else weekly.value = { days: [...s.days], time: s.time };
        tried.value = false;
    },
    { immediate: true }
);
const kind = computed({
    get: () => edit.value.schedule.kind,
    set: (k: 'every' | 'weekly') =>
        (edit.value.schedule = k === 'every' ? { kind: k, ...every.value } : { kind: k, ...weekly.value }),
});
watch([every, weekly], () => (kind.value = edit.value.schedule.kind), { deep: true });
function toggleDay(d: number) {
    const days = new Set(weekly.value.days);
    if (days.has(d)) days.delete(d);
    else days.add(d);
    weekly.value.days = [...days].sort();
}
const problem = computed(() => choreProblem(edit.value));
function save() {
    tried.value = true;
    if (problem.value) return;
    emit('save', { ...edit.value, name: edit.value.name.trim() });
    open.value = false;
}
</script>

<template>
    <M3Dialog v-model="open" :title="isNew ? 'New chore' : 'Edit chore'" sheet>
        <div class="form">
            <label class="tf">
                <span class="lbl">Name</span>
                <input v-model="edit.name" maxlength="60" placeholder="Water the plants" />
            </label>
            <div class="sec-label"><Icon name="clock" :size="18" /> Due again</div>
            <ChoiceGroup
                v-model="kind"
                :options="[
                    { value: 'every', label: 'Every…' },
                    { value: 'weekly', label: 'On days' },
                ]"
                label="Due again"
            />
            <div v-if="kind === 'every'" class="two">
                <NumField
                    :model-value="every.every"
                    label="Every"
                    integer
                    :min="1"
                    :max="365"
                    @update:model-value="(v) => (every.every = v ?? 1)"
                />
                <ChoiceGroup
                    v-model="every.unit"
                    :options="[
                        { value: 'hours', label: 'Hours' },
                        { value: 'days', label: 'Days' },
                    ]"
                    label="Unit"
                />
            </div>
            <template v-else>
                <div class="days" role="group" aria-label="Days">
                    <button
                        v-for="d in DAY_CHOICES"
                        :key="d.value"
                        type="button"
                        class="day st"
                        :class="{ on: weekly.days.includes(d.value) }"
                        :aria-pressed="weekly.days.includes(d.value)"
                        @click="toggleDay(d.value)"
                    >
                        {{ d.label }}
                    </button>
                </div>
                <label class="tf"><span class="lbl">At</span><input v-model="weekly.time" type="time" /></label>
            </template>
            <p class="muted small note">Counted from the last time it was done.</p>
            <div class="sec-label"><Icon name="icon" :size="18" /> Icon</div>
            <IconGrid v-model="edit.icon" :icons="CHORE_ICONS" />
            <p v-if="tried && problem" class="small err">{{ problem }}</p>
        </div>
        <template #actions>
            <button type="button" class="btn btn-text st" @click="open = false">Cancel</button>
            <button type="button" class="btn btn-filled st" @click="save">Save</button>
        </template>
    </M3Dialog>
</template>

<style scoped>
.form {
    display: flex;
    flex-direction: column;
    gap: 16px;
}
.two {
    display: grid;
    grid-template-columns: 1fr auto;
    align-items: center;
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
    background: var(--sch);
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
.note,
.err {
    margin: 0;
}
.err {
    color: var(--error);
}
</style>
