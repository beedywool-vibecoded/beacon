<script setup lang="ts">
// Chores: things to do again and again. Each shows how much of its time has passed (a ring: on
// time, due soon, overdue) and when it was last done. Tapping its tag, or Done here, marks it done;
// when it is due, a notification stays until then.
import { computed, onMounted, onUnmounted, ref } from 'vue';
import Icon from '@beedywool/kit/components/Icon.vue';
import AppMark from '@beedywool/kit/components/AppMark.vue';
import M3Menu from '@beedywool/kit/components/M3Menu.vue';
import M3Dialog from '@beedywool/kit/components/M3Dialog.vue';
import { toast } from '@beedywool/kit/lib/ui';
import { confirmDelete } from '@beedywool/kit/lib/confirm';
import type { IconName } from '@beedywool/kit/components/Icon.vue';
import ChoreEditor from '@/components/ChoreEditor.vue';
import NeedsNotice from '@/components/NeedsNotice.vue';
import ProgressRing from '@/components/ProgressRing.vue';
import NfcNotice from '@/components/NfcNotice.vue';
import { choreStatus, dueText, newChore, scheduleText, type Chore } from '@/lib/chores';
import { ago } from '@/lib/library';
import { writeLink } from '@/lib/link';
import { useRoute, useRouter } from 'vue-router';
import { lastDone, markChoreDone, putChore, refreshNative, removeChore, store } from '@/lib/store';

const editing = ref(false);
const current = ref<Chore>(newChore());
const isNew = ref(true);
const historyOf = ref<Chore | null>(null);
const historyOpen = ref(false);

// The rings and lines follow the clock (once a minute: nothing finer is shown)
const now = ref(Date.now());
let timer = 0;
const onVis = () => {
    if (document.visibilityState === 'visible') {
        now.value = Date.now();
        void refreshNative();
    }
};
// From a tag's page: ?edit=<id> opens that chore
const route = useRoute();
const router = useRouter();
onMounted(() => {
    const id = route.query.edit;
    const c = typeof id === 'string' ? store.chores.find((x) => x.id === id) : undefined;
    if (c) edit(c);
    if (id) void router.replace({ query: {} });
    timer = window.setInterval(() => (now.value = Date.now()), 60_000);
    document.addEventListener('visibilitychange', onVis);
});
onUnmounted(() => {
    clearInterval(timer);
    document.removeEventListener('visibilitychange', onVis);
});

const list = computed(() =>
    store.chores
        .map((c) => ({ c, last: lastDone(c.id), st: choreStatus(c, lastDone(c.id), now.value) }))
        .sort((a, b) => a.st.due - b.st.due)
);
const dueCount = computed(() => list.value.filter((x) => x.st.state === 'due').length);

function create() {
    current.value = newChore();
    isNew.value = true;
    editing.value = true;
}
function edit(c: Chore) {
    current.value = c;
    isNew.value = false;
    editing.value = true;
}
async function save(c: Chore) {
    const wasNew = isNew.value;
    await putChore(c);
    toast(
        wasNew ? 'Saved. Write it to a tag to tap it done.' : 'Saved.',
        false,
        wasNew ? { label: 'Write', run: () => void writeTag(c) } : null
    );
}
async function done(c: Chore) {
    await markChoreDone(c.id);
    now.value = Date.now();
    toast(`${c.name}: done.`);
}
async function writeTag(c: Chore) {
    const known = new Set(store.tags.map((t) => t.uid));
    const tag = await writeLink({ kind: 'chore', id: c.id });
    if (tag) toast(known.has(tag.uid) ? 'Written.' : 'Written and kept in Tags.');
}
async function remove(c: Chore) {
    if (!(await confirmDelete(c.name, 'Its tag will do nothing.'))) return;
    await removeChore(c.id);
    toast('Deleted.');
}
function history(c: Chore) {
    historyOf.value = c;
    historyOpen.value = true;
}
const menu = (c: Chore) => [
    { label: 'Edit', icon: 'edit' as const, run: () => edit(c) },
    { label: 'Write to a tag', icon: 'contactless' as const, run: () => void writeTag(c) },
    { label: 'History', icon: 'history' as const, run: () => history(c) },
    { label: 'Delete', icon: 'remove' as const, danger: true, run: () => void remove(c) },
];
const historyList = computed(() => [...(store.choreDone[historyOf.value?.id ?? ''] ?? [])].reverse());
const when = (ms: number) =>
    new Date(ms).toLocaleString(undefined, {
        weekday: 'short',
        day: 'numeric',
        month: 'short',
        hour: '2-digit',
        minute: '2-digit',
    });
</script>

<template>
    <div class="page">
        <div class="page-title">
            <h1>Chores</h1>
            <span v-if="store.chores.length" class="muted">{{ dueCount ? `${dueCount} due` : 'All done' }}</span>
            <div v-if="store.chores.length" class="acts">
                <button type="button" class="btn btn-filled st" @click="create">
                    <Icon name="plus" :size="18" /> New
                </button>
            </div>
        </div>

        <NfcNotice />
        <NeedsNotice v-if="store.chores.length" :needs="['notifications']" />

        <section v-if="!store.chores.length" class="card empty">
            <AppMark :size="72" />
            <h2>No chores yet</h2>
            <p class="muted">Tap a tag when it&rsquo;s done. Beacon reminds you when it&rsquo;s due again.</p>
            <button type="button" class="btn btn-filled btn-lg st" @click="create">
                <Icon name="plus" :size="18" /> New chore
            </button>
        </section>

        <TransitionGroup v-else tag="div" name="list" class="card-grid list-wrap">
            <section v-for="{ c, last, st } in list" :key="c.id" class="card chore rise-in">
                <div class="top">
                    <ProgressRing :progress="st.progress" :state="st.state" :icon="c.icon as IconName" />
                    <div class="grow txt">
                        <h2>{{ c.name }}</h2>
                        <span class="small" :class="st.state === 'due' ? 'due' : 'muted'">{{
                            dueText(st.due, now)
                        }}</span>
                    </div>
                    <M3Menu :items="menu(c)" :label="`${c.name} actions`" />
                </div>
                <div class="foot">
                    <span class="muted small grow ellipsis"
                        >{{ scheduleText(c.schedule) }} ·
                        {{ last ? `done ${ago(last, now).toLowerCase()}` : 'never done' }}</span
                    >
                    <button
                        type="button"
                        class="btn st"
                        :class="st.state === 'due' ? 'btn-filled' : 'btn-tonal'"
                        @click="done(c)"
                    >
                        <Icon name="check" :size="18" /> Done
                    </button>
                </div>
            </section>
        </TransitionGroup>

        <ChoreEditor v-model="editing" :chore="current" :is-new="isNew" @save="save" />
        <M3Dialog v-model="historyOpen" :title="historyOf ? `${historyOf.name}: history` : 'History'" sheet>
            <p v-if="!historyList.length" class="muted none">Not done yet.</p>
            <div v-else class="linked">
                <div v-for="t in historyList" :key="t" class="hrow">
                    <Icon name="choreDone" :size="20" class="muted" />
                    <span class="grow">{{ when(t) }}</span>
                    <span class="muted small nowrap">{{ ago(t, now) }}</span>
                </div>
            </div>
        </M3Dialog>
    </div>
</template>

<style scoped>
/* Every card the same anatomy (ring and name, one line and Done): side by side they match */
.chore {
    display: flex;
    flex-direction: column;
    gap: 12px;
}
.top {
    display: flex;
    align-items: center;
    gap: 14px;
}
.txt {
    display: flex;
    flex-direction: column;
    gap: 2px;
    min-width: 0;
}
.due {
    color: var(--error);
    font-weight: 600;
}
.foot {
    display: flex;
    align-items: center;
    gap: 8px;
}
.hrow {
    display: flex;
    align-items: center;
    gap: 14px;
    min-height: 52px;
    padding: 0 16px;
    background: var(--sch);
}
.none {
    margin: 0;
}
.nowrap {
    white-space: nowrap;
}
</style>
