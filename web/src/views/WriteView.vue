<script setup lang="ts">
// Write: pick what the tag should do, fill it in, write. Several records can go on one tag ("Add
// another"); the first one is what the phone does when it touches the tag.
import { computed, ref } from 'vue';
import { useRouter } from 'vue-router';
import Icon from '@beedywool/kit/components/Icon.vue';
import M3Dialog from '@beedywool/kit/components/M3Dialog.vue';
import { toast } from '@beedywool/kit/lib/ui';
import KindRows from '@/components/KindRows.vue';
import RecordEditor from '@/components/RecordEditor.vue';
import NfcNotice from '@/components/NfcNotice.vue';
import { draft } from '@/lib/draft';
import { RECORD_KINDS, cleanRecord, emptyRecord, recordProblem, type RecordKind } from '@/lib/records';
import { holdTag } from '@/lib/scan';
import { findTag, reads, touchTag } from '@/lib/store';
import { nfc, readNfcState } from '@/lib/nfcState';

void readNfcState();
const router = useRouter();
const adding = ref(false);
const tried = ref(false);
const busy = ref(false);
// Stable keys for the list (a record removed from the middle folds away, the others slide)
const keys = new WeakMap<object, number>();
let next = 0;
const keyOf = (r: object) => keys.get(r) ?? (keys.set(r, ++next), next);
const problems = computed(() => draft.records.map(recordProblem));
const ready = computed(() => draft.records.length > 0 && problems.value.every((p) => !p));

function add(type: string) {
    draft.records.push(emptyRecord(type as RecordKind['type']));
    adding.value = false;
    tried.value = false;
}

async function write() {
    tried.value = true;
    if (!ready.value) return;
    busy.value = true;
    try {
        const tag = await holdTag({ op: 'write', records: draft.records.map(cleanRecord) }, 'Write to a tag');
        if (!tag) return;
        reads[tag.uid] = tag;
        await touchTag(tag.uid, tag.type);
        toast(findTag(tag.uid) ? 'Written.' : 'Written. Keep it in Tags?', false, {
            label: findTag(tag.uid) ? 'Open' : 'Save',
            run: () => void router.push(`/tag/${encodeURIComponent(tag.uid)}`),
        });
    } finally {
        busy.value = false;
    }
}

function clear() {
    draft.records = [];
    tried.value = false;
}
</script>

<template>
    <div class="page">
        <div class="page-title">
            <h1>Write</h1>
            <div v-if="draft.records.length" class="acts">
                <button
                    type="button"
                    class="btn btn-filled st"
                    :disabled="busy || !nfc.supported || !nfc.enabled"
                    @click="write"
                >
                    <Icon name="contactless" :size="18" /> Write to a tag
                </button>
            </div>
        </div>

        <NfcNotice />

        <section v-if="!draft.records.length" class="card narrow rise-in">
            <div class="card-head">
                <Icon name="write" />
                <h2>What should the tag do?</h2>
            </div>
            <KindRows :kinds="RECORD_KINDS" @pick="add" />
        </section>

        <section v-else class="card narrow rise-in">
            <div class="card-head">
                <Icon name="nfc" />
                <h2>On the tag</h2>
                <button type="button" class="btn btn-text st" @click="clear">Start over</button>
            </div>
            <div class="body">
                <TransitionGroup tag="div" name="list" class="linked list-wrap">
                    <RecordEditor
                        v-for="(r, i) in draft.records"
                        :key="keyOf(r)"
                        v-model="draft.records[i]!"
                        class="rise-in"
                        :index="i"
                        :count="draft.records.length"
                        :problem="tried ? problems[i]! : null"
                        @remove="draft.records.splice(i, 1)"
                    />
                </TransitionGroup>
                <button type="button" class="btn btn-tonal st add" @click="adding = true">
                    <Icon name="plus" :size="18" /> Add another
                </button>
            </div>
        </section>

        <M3Dialog v-model="adding" title="Add to the tag" sheet>
            <KindRows :kinds="RECORD_KINDS" @pick="add" />
        </M3Dialog>
    </div>
</template>

<style scoped>
.narrow {
    max-width: 720px;
}
.body {
    display: flex;
    flex-direction: column;
    gap: 16px;
}
.add {
    align-self: flex-start;
}
</style>
