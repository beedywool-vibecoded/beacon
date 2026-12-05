<script setup lang="ts">
// Alarms: each card shows its time, when it repeats and when it rings next, with a switch. Only
// its tag stops a ringing alarm (the ringing screen is native: android/…/alarms/AlarmActivity).
import { computed, onMounted, onUnmounted, ref } from 'vue';
import Icon from '@beedywool/kit/components/Icon.vue';
import AppMark from '@beedywool/kit/components/AppMark.vue';
import M3Menu from '@beedywool/kit/components/M3Menu.vue';
import M3Switch from '@beedywool/kit/components/M3Switch.vue';
import { toast } from '@beedywool/kit/lib/ui';
import { confirmDelete } from '@beedywool/kit/lib/confirm';
import AlarmEditor from '@/components/AlarmEditor.vue';
import NeedsNotice from '@/components/NeedsNotice.vue';
import NfcNotice from '@/components/NfcNotice.vue';
import Collapse from '@beedywool/kit/components/Collapse.vue';
import { BeaconNfc } from '@/lib/nfc';
import { clock24, dayClock, isOn, newAlarm, nextOf, nextRing, repeatText, ringsIn, type Alarm } from '@/lib/alarms';
import { putAlarm, refreshNative, removeAlarm, setAlarmOn, store } from '@/lib/store';

const editing = ref(false);
const current = ref<Alarm>(newAlarm());
const isNew = ref(true);

// "Rings in…" follows the clock (once a minute: nothing finer is shown)
const now = ref(Date.now());
let timer = 0;
const onVis = () => {
    if (document.visibilityState === 'visible') {
        now.value = Date.now();
        void refreshNative();
        void readExact();
    }
};
onMounted(() => {
    void refreshNative();
    void readExact();
    timer = window.setInterval(() => (now.value = Date.now()), 30_000);
    document.addEventListener('visibilitychange', onVis);
});
onUnmounted(() => {
    clearInterval(timer);
    document.removeEventListener('visibilitychange', onVis);
});

const clock = clock24;

// The ringing screen is native: only there does the tag stop the alarm (this page has no reader on)
const ringingAlarm = computed(() => store.alarms.find((a) => a.id === store.alarmState.ringing?.id) ?? null);
async function openAlarm() {
    try {
        await BeaconNfc.openAlarm();
    } catch {
        toast('The alarm screen did not open. Try again.');
    }
}

// Without "Alarms on time" Android may not let an alarm ring with Beacon closed: said loud, first
const exact = ref(true);
async function readExact() {
    try {
        exact.value = (await BeaconNfc.permissions()).exactAlarm;
    } catch {
        exact.value = true;
    }
}
async function allowExact() {
    try {
        exact.value = (await BeaconNfc.request({ name: 'exactAlarm' })).exactAlarm;
    } catch {
        void readExact();
    }
}

const list = computed(() =>
    [...store.alarms]
        .sort((a, b) => a.time.localeCompare(b.time))
        .map((a) => {
            const st = store.alarmState;
            const on = isOn(a, st, now.value);
            const snoozed = st.snooze?.id === a.id && st.snooze.until > now.value ? st.snooze.until : null;
            const at = nextRing(a, st.rang[a.id], now.value);
            // Ringing now: only its tag stops it, so nothing here changes it
            const ringing = st.ringing?.id === a.id;
            const line = ringing
                ? `Ringing: scan ${a.tagName || 'its tag'} to stop`
                : snoozed
                  ? `Snoozed until ${clock(snoozed)}`
                  : on && at !== null
                    ? ringsIn(at, now.value)
                    : 'Off';
            return { a, on: on || ringing || !!snoozed, line, ringing };
        })
);
const next = computed(() => nextOf(store.alarms, store.alarmState, now.value));

function create() {
    current.value = newAlarm();
    isNew.value = true;
    editing.value = true;
}
function edit(a: Alarm) {
    current.value = a;
    isNew.value = false;
    editing.value = true;
}
async function save(a: Alarm) {
    await putAlarm(a);
    now.value = Date.now();
    const at = nextRing(
        store.alarms.find((x) => x.id === a.id)!,
        store.alarmState.rang[a.id],
        now.value
    );
    toast(at !== null ? `Saved. ${ringsIn(at, now.value)}.` : 'Saved.');
}
async function toggle(a: Alarm, on: boolean) {
    await setAlarmOn(a.id, on);
    now.value = Date.now();
}
async function remove(a: Alarm) {
    if (!(await confirmDelete(a.name || `the ${a.time} alarm`))) return;
    await removeAlarm(a.id);
    toast('Deleted.');
}
const menu = (a: Alarm, ringing: boolean) => [
    { label: 'Edit', icon: 'edit' as const, disabled: ringing, run: () => edit(a) },
    { label: 'Delete', icon: 'remove' as const, danger: true, disabled: ringing, run: () => void remove(a) },
];
</script>

<template>
    <div class="page">
        <div class="page-title">
            <h1>Alarms</h1>
            <span v-if="store.alarms.length" class="muted">{{ next ? `Next: ${dayClock(next.at)}` : 'None on' }}</span>
            <div v-if="store.alarms.length" class="acts">
                <button type="button" class="btn btn-filled st" @click="create">
                    <Icon name="plus" :size="18" /> New
                </button>
            </div>
        </div>

        <NfcNotice />
        <Collapse>
            <section v-if="ringingAlarm" class="card ring" role="alert">
                <Icon name="alarm" :size="22" />
                <div class="grow">
                    <h2>{{ ringingAlarm.time }} alarm is ringing</h2>
                    <div class="small">Open it, then scan {{ ringingAlarm.tagName || 'its tag' }} to stop it.</div>
                </div>
                <button type="button" class="btn btn-filled st" @click="openAlarm">Open the alarm</button>
            </section>
        </Collapse>
        <Collapse>
            <section v-if="store.alarms.length && !exact" class="card must" role="alert">
                <Icon name="alert" :size="22" />
                <div class="grow">
                    <h2>Alarms may not ring</h2>
                    <div class="small">Allow Alarms on time so they ring, even with Beacon closed.</div>
                </div>
                <button type="button" class="btn btn-filled st" @click="allowExact">Allow</button>
            </section>
        </Collapse>
        <NeedsNotice v-if="store.alarms.length" :needs="['notifications', 'fullScreen', 'overlay']" />

        <section v-if="!store.alarms.length" class="card empty">
            <AppMark :size="72" />
            <h2>No alarms yet</h2>
            <p class="muted">Get up and scan a tag: only that tag stops the alarm.</p>
            <button type="button" class="btn btn-filled btn-lg st" @click="create">
                <Icon name="plus" :size="18" /> New alarm
            </button>
        </section>

        <TransitionGroup v-else tag="div" name="list" class="card-grid list-wrap">
            <section
                v-for="{ a, on, line, ringing } in list"
                :key="a.id"
                class="card alarm rise-in"
                :class="{ off: !on }"
            >
                <div class="top">
                    <button
                        type="button"
                        class="open"
                        :aria-label="`Edit the ${a.time} alarm`"
                        :disabled="ringing"
                        @click="edit(a)"
                    >
                        <span class="time">{{ a.time }}</span>
                        <span class="muted small ellipsis">{{
                            a.name ? `${repeatText(a.days)} · ${a.name}` : repeatText(a.days)
                        }}</span>
                    </button>
                    <M3Switch
                        :model-value="on"
                        :label="`Alarm ${a.time}`"
                        :disabled="ringing"
                        @update:model-value="(v: boolean) => toggle(a, v)"
                    />
                </div>
                <div class="foot">
                    <Icon :name="on ? 'alarm' : 'bellOff'" :size="18" class="muted" />
                    <span class="small grow ellipsis" :class="on ? '' : 'muted'">{{ line }}</span>
                    <span class="muted small tag"
                        ><Icon name="contactless" :size="16" /><span class="ellipsis">{{ a.tagName }}</span></span
                    >
                    <M3Menu :items="menu(a, ringing)" :label="`${a.time} alarm actions`" />
                </div>
            </section>
        </TransitionGroup>

        <AlarmEditor v-model="editing" :alarm="current" :is-new="isNew" @save="save" />
    </div>
</template>

<style scoped>
/* Something wrong: the error container (design.md §2), the one red on the page */
.must {
    display: flex;
    align-items: center;
    gap: 14px;
    background: var(--ec);
    color: var(--on-ec);
}
.must h2 {
    font-size: 17px;
}
.must .btn-filled {
    background: var(--error);
    color: var(--on-error);
}
/* An alarm ringing: the primary container, above everything */
.ring {
    display: flex;
    align-items: center;
    gap: 14px;
    background: var(--pc);
    color: var(--on-pc);
}
.ring h2 {
    font-size: 17px;
}
/* On a phone the button goes under the text, whole */
.ring {
    flex-wrap: wrap;
}
.ring .grow {
    flex: 1 1 180px;
    min-width: 0;
}
.ring .btn {
    margin-inline-start: auto;
}
/* Every card the same anatomy (time and repeat, switch; one line, the tag, the menu) */
.alarm {
    display: flex;
    flex-direction: column;
    gap: 8px;
}
.top {
    display: flex;
    align-items: center;
    gap: 14px;
}
.open {
    flex: 1;
    min-width: 0;
    display: flex;
    flex-direction: column;
    align-items: flex-start;
    gap: 2px;
    padding: 0;
    border: none;
    background: none;
    color: inherit;
    font: inherit;
    text-align: start;
    cursor: pointer;
}
.open:disabled {
    cursor: default;
}
.open > .ellipsis {
    max-width: 100%;
}
.time {
    font-size: 44px;
    line-height: 1.1;
    font-weight: 400;
    font-variant-numeric: tabular-nums;
    color: var(--on-surface);
    transition: color 0.2s var(--ease);
}
.alarm.off .time {
    color: var(--on-sv);
}
.foot {
    display: flex;
    align-items: center;
    gap: 8px;
}
.tag {
    display: inline-flex;
    align-items: center;
    gap: 4px;
    flex: none;
    max-width: 45%;
    min-width: 0;
}
</style>
