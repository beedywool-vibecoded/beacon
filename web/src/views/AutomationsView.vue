<script setup lang="ts">
// Automations: a tag that does things when it touches the phone, even with Beacon closed. Each one
// is written on a tag once ("Write to a tag"); changing its steps later needs no new write (the tag
// only carries its id and secret, the steps stay here). New ones start from the gallery.
import { computed, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import Icon from '@beedywool/kit/components/Icon.vue';
import AppMark from '@beedywool/kit/components/AppMark.vue';
import M3Menu from '@beedywool/kit/components/M3Menu.vue';
import { toast } from '@beedywool/kit/lib/ui';
import { confirmDelete } from '@beedywool/kit/lib/confirm';
import AutomationEditor from '@/components/AutomationEditor.vue';
import GalleryDialog from '@/components/GalleryDialog.vue';
import RunLogDialog from '@/components/RunLogDialog.vue';
import NfcNotice from '@/components/NfcNotice.vue';
import { automationIcon, newAutomation, type Automation } from '@/lib/actions';
import { fromTemplate, type Template } from '@/lib/gallery';
import { sentence } from '@/lib/sentence';
import { ago } from '@/lib/library';
import { BeaconNfc } from '@/lib/nfc';
import { tagsWith, writeLink } from '@/lib/link';
import { putAutomation, refreshNative, removeAutomation, store } from '@/lib/store';
import { readNfcState } from '@/lib/nfcState';

const editing = ref(false);
const gallery = ref(false);
const current = ref<Automation>(newAutomation());
const isNew = ref(true);
const busy = ref(false);
const log = ref(false);
const logFor = ref<string | undefined>();

// From a tag's page: ?edit=<id> opens that automation; ?new=1&tag=<uid> starts a new one and, saved
// or not, goes back to the tag (with ?pick=<id> when saved, so the tag page offers to write it)
const route = useRoute();
const router = useRouter();
const forTag = ref(typeof route.query.tag === 'string' ? route.query.tag : '');
let savedId = '';
function backToTag() {
    if (!forTag.value) return;
    const uid = forTag.value;
    forTag.value = '';
    void router.replace(savedId ? `/tag/${uid}?pick=a.${savedId}` : `/tag/${uid}`);
}
watch(editing, (v) => !v && backToTag());
watch(gallery, (v) => !v && !editing.value && backToTag());

onMounted(() => {
    void readNfcState();
    const id = route.query.edit;
    const a = typeof id === 'string' ? store.automations.find((x) => x.id === id) : undefined;
    if (a) edit(a);
    else if (route.query.new) create();
    if (id || route.query.new) void router.replace({ query: forTag.value ? { tag: forTag.value } : {} });
});
// From the notification of a tag run where a step failed: ?log=<id> opens that automation's run log
watch(
    () => route.query.log,
    (id) => {
        if (typeof id !== 'string' || !id) return;
        openLog(id);
        void router.replace({ query: {} });
    },
    { immediate: true }
);

function create() {
    gallery.value = true;
}
function fromGallery(t: Template | null) {
    gallery.value = false;
    current.value = fromTemplate(t);
    isNew.value = true;
    editing.value = true;
}
function edit(a: Automation) {
    current.value = a;
    isNew.value = false;
    editing.value = true;
}

async function save(a: Automation) {
    const wasNew = isNew.value;
    await putAutomation(a);
    if (forTag.value) {
        savedId = a.id;
        return toast('Saved.');
    }
    toast(
        wasNew ? 'Saved. Write it to a tag to use it.' : 'Saved.',
        false,
        wasNew ? { label: 'Write', run: () => void writeTag(a) } : null
    );
}

async function writeTag(a: Automation) {
    busy.value = true;
    try {
        const known = new Set(store.tags.map((t) => t.uid));
        const tag = await writeLink({ kind: 'automation', id: a.id });
        if (tag) toast(known.has(tag.uid) ? 'Written.' : 'Written and kept in Tags.');
    } finally {
        busy.value = false;
    }
}

async function tryIt(a: Automation) {
    try {
        const { run } = await BeaconNfc.run({ automation: JSON.parse(JSON.stringify(a)) as Automation });
        await refreshNative();
        const failed = run.steps.filter((s) => s.result === 'failed').length;
        toast(failed ? `${failed} step${failed > 1 ? 's' : ''} failed.` : 'Done.', failed > 0, {
            label: 'Details',
            run: () => openLog(a.id),
        });
    } catch (e) {
        toast(e instanceof Error ? e.message : 'It did not run.', true);
    }
}

function openLog(id?: string) {
    logFor.value = id;
    log.value = true;
}

async function remove(a: Automation) {
    const tags = store.tags.filter((t) => t.automation === a.id).length;
    const text = tags ? 'Tags written with it will do nothing.' : "This can't be undone.";
    if (!(await confirmDelete(a.name, text))) return;
    await removeAutomation(a.id);
    toast('Deleted.');
}

const menu = (a: Automation) => [
    { label: 'Edit', icon: 'edit' as const, run: () => edit(a) },
    { label: 'Try it now', icon: 'play' as const, run: () => void tryIt(a) },
    { label: 'Runs', icon: 'runLog' as const, run: () => openLog(a.id) },
    { label: 'Delete', icon: 'remove' as const, danger: true, run: () => void remove(a) },
];
const lastRun = (a: Automation) => store.runs.find((r) => r.id === a.id);
const summary = (a: Automation) => {
    const first = a.turns[0] ?? [];
    const text = first.map(sentence).join(' · ');
    return a.turns.length > 1 ? `Takes turns · ${text}` : text;
};
const line = (a: Automation) => {
    // The library's names of its tags ("On Bedside, Desk"), a count past two
    const on = tagsWith({ kind: 'automation', id: a.id }).map((t) => t.name || 'a tag');
    const tags = !on.length
        ? 'Not on a tag yet'
        : on.length <= 2
          ? `On ${on.join(', ')}`
          : `On ${on[0]} and ${on.length - 1} more`;
    const r = lastRun(a);
    return r ? `${tags} · ran ${ago(r.at).toLowerCase()}` : tags;
};
const anyRuns = computed(() => store.runs.length > 0);
</script>

<template>
    <div class="page">
        <div class="page-title">
            <h1>Automations</h1>
            <div v-if="store.automations.length" class="acts">
                <button
                    v-if="anyRuns"
                    v-tip="'Runs'"
                    type="button"
                    class="icon-btn st"
                    aria-label="Runs"
                    @click="openLog()"
                >
                    <Icon name="runLog" />
                </button>
                <button type="button" class="btn btn-filled st" @click="create">
                    <Icon name="plus" :size="18" /> New
                </button>
            </div>
        </div>

        <NfcNotice />

        <section v-if="!store.automations.length" class="card empty">
            <AppMark :size="72" />
            <h2>No automations yet</h2>
            <p class="muted">
                A tag can dim the lights, silence the phone, open an app and more, even with Beacon closed.
            </p>
            <button type="button" class="btn btn-filled btn-lg st" @click="create">
                <Icon name="plus" :size="18" /> New automation
            </button>
        </section>

        <TransitionGroup v-else tag="div" name="list" class="card-grid list-wrap">
            <section v-for="a in store.automations" :key="a.id" class="card auto rise-in">
                <div class="card-head">
                    <Icon :name="automationIcon(a)" />
                    <h2 class="ellipsis">{{ a.name }}</h2>
                    <M3Menu :items="menu(a)" :label="`${a.name} actions`" />
                </div>
                <div class="body">
                    <p class="muted ellipsis sum">{{ summary(a) }}</p>
                    <div class="foot">
                        <span class="muted small grow ellipsis">{{ line(a) }}</span>
                        <button type="button" class="btn btn-tonal st" :disabled="busy" @click="writeTag(a)">
                            <Icon name="contactless" :size="18" /> Write to a tag
                        </button>
                    </div>
                </div>
            </section>
        </TransitionGroup>

        <GalleryDialog v-model="gallery" @pick="fromGallery" />
        <AutomationEditor v-model="editing" :automation="current" :is-new="isNew" @save="save" />
        <RunLogDialog v-model="log" :automation="logFor" />
    </div>
</template>

<style scoped>
/* Every card has the same anatomy (head, one line of actions, the tag count and Write), so cards
   side by side in the grid are the same height: none stretched, no holes */
.body {
    display: flex;
    flex-direction: column;
    gap: 12px;
}
.sum {
    margin: 0;
}
.foot {
    display: flex;
    align-items: center;
    gap: 8px;
}
</style>
