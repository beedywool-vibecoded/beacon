<script setup lang="ts">
// Automations: a tag that does things when it touches the phone, even with Beacon closed. Each one
// is written on a tag once ("Write to a tag"); changing its actions later needs no new write (the
// tag only carries its id and secret, the actions stay here).
import { computed, onMounted, ref } from 'vue';
import Icon from '@beedywool/kit/components/Icon.vue';
import AppMark from '@beedywool/kit/components/AppMark.vue';
import M3Menu from '@beedywool/kit/components/M3Menu.vue';
import Collapse from '@beedywool/kit/components/Collapse.vue';
import { toast } from '@beedywool/kit/lib/ui';
import { confirmDelete } from '@beedywool/kit/lib/confirm';
import AutomationDialog from '@/components/AutomationDialog.vue';
import NfcNotice from '@/components/NfcNotice.vue';
import { actionSummary, needsDndAccess, newAutomation, type Automation } from '@/lib/actions';
import { BeaconNfc } from '@/lib/nfc';
import { holdTag } from '@/lib/scan';
import { findTag, putAutomation, putTag, reads, removeAutomation, store } from '@/lib/store';
import { readNfcState } from '@/lib/nfcState';

const editing = ref(false);
const current = ref<Automation>(newAutomation());
const isNew = ref(true);
const busy = ref(false);
const dnd = ref(true);

async function readPermissions() {
    try {
        dnd.value = (await BeaconNfc.permissions()).dnd;
    } catch {
        dnd.value = true;
    }
}
onMounted(() => {
    void readNfcState();
    void readPermissions();
    document.addEventListener('visibilitychange', () => document.visibilityState === 'visible' && readPermissions());
});
const askDnd = computed(() => !dnd.value && store.automations.some(needsDndAccess));

function create() {
    current.value = newAutomation();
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
    toast(
        wasNew ? 'Saved. Write it to a tag to use it.' : 'Saved.',
        false,
        wasNew ? { label: 'Write', run: () => void writeTag(a) } : null
    );
}

async function writeTag(a: Automation) {
    busy.value = true;
    try {
        const tag = await holdTag(
            { op: 'write', records: [{ type: 'beacon', id: a.id, key: a.key }] },
            `Write ${a.name}`
        );
        if (!tag) return;
        reads[tag.uid] = tag;
        const known = findTag(tag.uid);
        await putTag(
            known
                ? { ...known, automation: a.id, lastScanned: Date.now(), type: tag.type }
                : {
                      uid: tag.uid,
                      name: a.name,
                      place: '',
                      icon: 'nfc',
                      type: tag.type,
                      lastScanned: Date.now(),
                      automation: a.id,
                  }
        );
        toast(known ? 'Written.' : 'Written and kept in Tags.');
    } finally {
        busy.value = false;
    }
}

async function tryIt(a: Automation) {
    try {
        await BeaconNfc.run({ actions: a.actions });
    } catch (e) {
        toast(e instanceof Error ? e.message : 'It did not run.', true);
    }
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
    { label: 'Delete', icon: 'remove' as const, danger: true, run: () => void remove(a) },
];
const tagCount = (a: Automation) => store.tags.filter((t) => t.automation === a.id).length;
</script>

<template>
    <div class="page">
        <div class="page-title">
            <h1>Automations</h1>
            <div v-if="store.automations.length" class="acts">
                <button type="button" class="btn btn-filled st" @click="create">
                    <Icon name="plus" :size="18" /> New
                </button>
            </div>
        </div>

        <NfcNotice />

        <Collapse>
            <section v-if="askDnd" class="card notice">
                <Icon name="dnd" />
                <div class="grow">
                    <div>Do Not Disturb needs access.</div>
                    <div class="small">Without it, Do Not Disturb and silent mode can't change.</div>
                </div>
                <button type="button" class="btn btn-filled st" @click="BeaconNfc.requestDnd()">Allow</button>
            </section>
        </Collapse>

        <section v-if="!store.automations.length" class="card empty">
            <AppMark :size="72" />
            <h2>No automations yet</h2>
            <p class="muted">A tag can turn on the flashlight, open an app and more, even with Beacon closed.</p>
            <button type="button" class="btn btn-filled btn-lg st" @click="create">
                <Icon name="plus" :size="18" /> New automation
            </button>
        </section>

        <TransitionGroup v-else tag="div" name="list" class="card-grid list-wrap">
            <section v-for="a in store.automations" :key="a.id" class="card auto rise-in">
                <div class="card-head">
                    <Icon name="bolt" />
                    <h2 class="ellipsis">{{ a.name }}</h2>
                    <M3Menu :items="menu(a)" :label="`${a.name} actions`" />
                </div>
                <div class="body">
                    <p class="muted ellipsis sum">{{ a.actions.map(actionSummary).join(' · ') }}</p>
                    <div class="foot">
                        <span class="muted small grow">
                            {{
                                tagCount(a)
                                    ? tagCount(a) === 1
                                        ? 'On 1 tag'
                                        : `On ${tagCount(a)} tags`
                                    : 'Not on a tag yet'
                            }}
                        </span>
                        <button type="button" class="btn btn-tonal st" :disabled="busy" @click="writeTag(a)">
                            <Icon name="contactless" :size="18" /> Write to a tag
                        </button>
                    </div>
                </div>
            </section>
        </TransitionGroup>

        <AutomationDialog v-model="editing" :automation="current" :is-new="isNew" @save="save" />
    </div>
</template>

<style scoped>
.notice {
    display: flex;
    align-items: center;
    gap: 14px;
    flex-wrap: wrap;
    background: var(--tc);
    color: var(--on-tc);
}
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
