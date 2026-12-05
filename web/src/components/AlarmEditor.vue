<script setup lang="ts">
// Making or changing an alarm: the time, the days it repeats (none: once), a name, the tag that
// stops it (from the library, or scanned now), the sound, vibration and the light-strip sunrise.
// Many fields: the full-screen dialog (a floating card on a computer).
import { computed, ref, watch } from 'vue';
import M3FullscreenDialog from '@beedywool/kit/components/M3FullscreenDialog.vue';
import M3Select from '@beedywool/kit/components/M3Select.vue';
import M3Reveal from '@beedywool/kit/components/M3Reveal.vue';
import SwitchRow from '@beedywool/kit/components/SwitchRow.vue';
import M3Slider from '@beedywool/kit/components/M3Slider.vue';
import Icon from '@beedywool/kit/components/Icon.vue';
import { toast } from '@beedywool/kit/lib/ui';
import { confirmAction } from '@beedywool/kit/lib/confirm';
import {
    RAMP_CHOICES,
    SUNRISE_CHOICES,
    alarmProblem,
    rampText,
    repeatText,
    volumeText,
    type Alarm,
} from '@/lib/alarms';
import { DAY_CHOICES } from '@/lib/steps';
import { BeaconNfc } from '@/lib/nfc';
import { holdTag } from '@/lib/scan';
import { findTag, putTag, store } from '@/lib/store';

const open = defineModel<boolean>({ required: true });
const props = defineProps<{ alarm: Alarm; isNew: boolean }>();
const emit = defineEmits<{ save: [a: Alarm] }>();

const copy = () => JSON.parse(JSON.stringify(props.alarm)) as Alarm;
const edit = ref<Alarm>(copy());
const start = ref('');
const tried = ref(false);
watch(
    open,
    (v) => {
        if (!v) return;
        edit.value = copy();
        start.value = JSON.stringify(edit.value);
        tried.value = false;
    },
    { immediate: true }
);

function toggleDay(d: number) {
    const days = new Set(edit.value.days);
    if (days.has(d)) days.delete(d);
    else days.add(d);
    edit.value.days = [...days].sort();
}

// The library's tags, and the alarm's own tag if it isn't (or is no longer) in the library
const tagOptions = computed(() => {
    const opts = store.tags.map((t) => ({ value: t.uid, label: t.name || t.uid, hint: t.place || undefined }));
    const a = edit.value;
    if (a.tagUid && !opts.some((o) => o.value === a.tagUid)) opts.unshift({ value: a.tagUid, label: a.tagName || a.tagUid, hint: undefined }); // prettier-ignore
    return opts;
});
const tagUid = computed({
    get: () => edit.value.tagUid,
    set: (uid: string) => {
        edit.value.tagUid = uid;
        edit.value.tagName = findTag(uid)?.name || edit.value.tagName || 'your tag';
    },
});

async function scanTag() {
    const tag = await holdTag({ op: 'read' }, 'Scan the tag', 'Hold the tag that will stop this alarm.');
    if (!tag) return;
    const known = findTag(tag.uid);
    if (!known) {
        // Kept in Tags so it has a name and can be picked again
        await putTag({ uid: tag.uid, name: 'Alarm tag', place: '', icon: 'alarm', type: tag.type, lastScanned: Date.now() }); // prettier-ignore
        toast('Kept in Tags as “Alarm tag”.');
    }
    edit.value.tagUid = tag.uid;
    edit.value.tagName = known?.name || 'Alarm tag';
}

async function pickSound() {
    try {
        const r = await BeaconNfc.pickRingtone({ uri: edit.value.sound });
        if (r.uri === null) return;
        edit.value.sound = r.uri;
        edit.value.soundName = r.uri ? r.name || 'Chosen sound' : '';
    } catch (e) {
        toast(e instanceof Error ? e.message : 'The sounds could not be opened.', true);
    }
}

// M3Select takes string values: minutes as text, kept as a number on the alarm
const sunriseOptions = SUNRISE_CHOICES.map((m) => ({ value: String(m), label: `${m} min before` }));
const sunriseMin = computed({
    get: () => String(edit.value.sunriseMin),
    set: (v: string) => (edit.value.sunriseMin = Number(v)),
});
// The volume: the start never above the end (moving one past the other takes it along)
const volStart = computed({
    get: () => edit.value.volStart,
    set: (v: number) => {
        edit.value.volStart = v;
        if (edit.value.volEnd < v) edit.value.volEnd = Math.max(10, v);
    },
});
const volEnd = computed({
    get: () => edit.value.volEnd,
    set: (v: number) => {
        edit.value.volEnd = v;
        if (edit.value.volStart > v) edit.value.volStart = v;
    },
});
const pct = (v: number) => `${v} %`;
const rampOptions = RAMP_CHOICES.map((s) => ({ value: String(s), label: rampText(s) }));
const rampSec = computed({
    get: () => String(edit.value.rampSec),
    set: (v: string) => (edit.value.rampSec = Number(v)),
});
const problem = computed(() => alarmProblem(edit.value));

function save() {
    tried.value = true;
    if (problem.value) return;
    emit('save', { ...edit.value, name: edit.value.name.trim(), enabled: true });
    open.value = false;
}
async function beforeClose() {
    if (JSON.stringify(edit.value) === start.value) return true;
    return confirmAction('Discard changes?', 'What you changed here is lost.', 'Discard');
}
</script>

<template>
    <M3FullscreenDialog v-model="open" :title="isNew ? 'New alarm' : 'Edit alarm'" :before-close="beforeClose">
        <template #action>
            <button type="button" class="btn btn-filled st" @click="save">Save</button>
        </template>
        <div class="form">
            <label class="tf time">
                <span class="lbl">Time</span>
                <input v-model="edit.time" type="time" required />
            </label>

            <label class="tf">
                <span class="lbl">Name</span>
                <input v-model="edit.name" maxlength="40" placeholder="Work, Weekend…" />
            </label>

            <div class="sec-label"><Icon name="repeat" :size="18" /> Repeat: {{ repeatText(edit.days) }}</div>
            <div class="days" role="group" aria-label="Repeat on">
                <button
                    v-for="d in DAY_CHOICES"
                    :key="d.value"
                    type="button"
                    class="day st"
                    :class="{ on: edit.days.includes(d.value) }"
                    :aria-pressed="edit.days.includes(d.value)"
                    @click="toggleDay(d.value)"
                >
                    {{ d.label }}
                </button>
            </div>
            <p class="muted small note">No day chosen: it rings once.</p>

            <div class="sec-label"><Icon name="contactless" :size="18" /> Stops with</div>
            <div class="tagrow">
                <M3Select
                    v-model="tagUid"
                    class="grow"
                    :options="tagOptions"
                    label="Tag"
                    placeholder="Choose a tag"
                    :searchable="tagOptions.length > 8"
                />
                <button type="button" class="btn btn-tonal st" @click="scanTag">
                    <Icon name="nfc" :size="18" /> Scan
                </button>
            </div>
            <p class="muted small note">Only this tag stops it.</p>

            <div class="sec-label"><Icon name="ringer" :size="18" /> Sound</div>
            <div class="linked">
                <div class="srow">
                    <Icon name="music" :size="20" />
                    <span class="grow">
                        <span class="t">{{ edit.soundName || 'Phone’s alarm sound' }}</span>
                        <span class="muted small">{{ volumeText(edit) }}</span>
                    </span>
                    <button type="button" class="btn btn-text st" @click="pickSound">Change</button>
                </div>
                <div class="srow vol">
                    <div class="vline">
                        <span id="vol-start" class="t">Starts at</span>
                        <span class="muted num">{{ pct(volStart) }}</span>
                    </div>
                    <M3Slider v-model="volStart" :min="0" :max="100" :step="5" labelledby="vol-start" :format="pct" />
                    <div class="vline">
                        <span id="vol-end" class="t">Rises to</span>
                        <span class="muted num">{{ pct(volEnd) }}</span>
                    </div>
                    <M3Slider v-model="volEnd" :min="10" :max="100" :step="5" labelledby="vol-end" :format="pct" />
                    <M3Select v-model="rampSec" :options="rampOptions" label="Rises over" />
                    <span class="muted small">100 % is the phone’s loudest alarm volume.</span>
                </div>
                <SwitchRow v-model="edit.vibrate" icon="vibrate" label="Vibrate" />
                <SwitchRow
                    v-model="edit.sunrise"
                    icon="sunrise"
                    label="Lights sunrise"
                    :hint="
                        store.light
                            ? 'The light strip fades up before it rings.'
                            : 'Pick your light strip in Settings first.'
                    "
                    :disabled="!store.light"
                />
            </div>
            <M3Reveal :show="edit.sunrise && !!store.light">
                <M3Select v-model="sunriseMin" :options="sunriseOptions" label="Sunrise starts" />
            </M3Reveal>

            <p v-if="tried && problem" class="small err">{{ problem }}</p>
        </div>
    </M3FullscreenDialog>
</template>

<style scoped>
.form {
    display: flex;
    flex-direction: column;
    gap: 16px;
}
.time input {
    font-size: 32px;
    font-variant-numeric: tabular-nums;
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
    /* One step above the dialog, like its fields */
    background: var(--schh);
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
.tagrow {
    display: flex;
    align-items: center;
    gap: 8px;
}
.tagrow .grow {
    flex: 1;
    min-width: 0;
}
.srow {
    display: flex;
    align-items: center;
    gap: 14px;
    min-height: 64px;
    padding: 8px 6px 8px 14px;
    border-radius: var(--row-radius, 16px);
    background: var(--sch);
    color: var(--on-sv);
}
.srow .grow {
    flex: 1;
    min-width: 0;
}
.srow .grow > * {
    display: block;
}
.srow.vol {
    flex-direction: column;
    align-items: stretch;
    gap: 8px;
    padding: 14px 16px 16px;
}
.vline {
    display: flex;
    justify-content: space-between;
    align-items: baseline;
}
.num {
    font-variant-numeric: tabular-nums;
}
.t {
    color: var(--on-surface);
    font-size: 15px;
}
.note,
.err {
    margin: 0;
}
.err {
    color: var(--error);
}
</style>
