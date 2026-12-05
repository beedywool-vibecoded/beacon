<script setup lang="ts">
// Tags, the home page: one clear action (Scan), then the tags kept in the library. Scanning opens
// the tag's page with everything read off it; a tag not kept yet can be saved there.
import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import Icon from '@beedywool/kit/components/Icon.vue';
import AppMark from '@beedywool/kit/components/AppMark.vue';
import NfcNotice from '@/components/NfcNotice.vue';
import { holdTag } from '@/lib/scan';
import { reads, store, touchTag } from '@/lib/store';
import { ago, tagIcon } from '@/lib/library';
import { nfc, readNfcState } from '@/lib/nfcState';

const router = useRouter();
const busy = ref(false);
const sorted = computed(() =>
    [...store.tags].sort((a, b) => b.lastScanned - a.lastScanned || a.name.localeCompare(b.name))
);
const count = computed(() => (store.tags.length === 1 ? '1 saved' : `${store.tags.length} saved`));

onMounted(readNfcState);

async function scan() {
    busy.value = true;
    try {
        const tag = await holdTag({ op: 'read' }, 'Scan a tag');
        if (!tag) return;
        reads[tag.uid] = tag;
        await touchTag(tag.uid, tag.type);
        await router.push(`/tag/${encodeURIComponent(tag.uid)}`);
    } finally {
        busy.value = false;
    }
}
</script>

<template>
    <div class="page">
        <div class="page-title">
            <h1>Tags</h1>
            <span v-if="store.tags.length" class="muted">{{ count }}</span>
            <div class="acts">
                <button
                    type="button"
                    class="btn btn-filled st"
                    :disabled="busy || !nfc.supported || !nfc.enabled"
                    @click="scan"
                >
                    <Icon name="contactless" :size="18" /> Scan
                </button>
            </div>
        </div>

        <NfcNotice />

        <section v-if="!store.tags.length" class="card empty">
            <AppMark :size="72" />
            <h2>No tags yet</h2>
            <p class="muted">Scan a tag to see what's on it and keep it here.</p>
            <button
                type="button"
                class="btn btn-filled btn-lg st"
                :disabled="busy || !nfc.supported || !nfc.enabled"
                @click="scan"
            >
                <Icon name="contactless" :size="18" /> Scan a tag
            </button>
        </section>

        <TransitionGroup v-else tag="div" name="list" class="linked list-wrap tags">
            <RouterLink
                v-for="t in sorted"
                :key="t.uid"
                :to="`/tag/${encodeURIComponent(t.uid)}`"
                class="tag st rise-in"
            >
                <span class="badge"><Icon :name="tagIcon(t.icon)" filled /></span>
                <div class="grow">
                    <div class="ellipsis name">{{ t.name }}</div>
                    <div class="muted small ellipsis">
                        {{ [t.place, ago(t.lastScanned)].filter(Boolean).join(' · ') }}
                    </div>
                </div>
                <Icon v-if="t.automation" name="bolt" class="muted" />
                <Icon name="chevronRight" class="muted" />
            </RouterLink>
        </TransitionGroup>
    </div>
</template>

<style scoped>
/* The library as one linked list (20 px outer corners, 6 px between, 2 px apart), never separate
   rounded cards stacked with gaps; one column, as wide as a phone's list on a computer */
.tags {
    max-width: 720px;
}
.tag {
    display: flex;
    align-items: center;
    gap: 14px;
    min-height: 72px;
    padding: 12px 16px;
    background: var(--sc);
    color: inherit;
    text-decoration: none;
}
.badge {
    display: grid;
    place-items: center;
    width: 44px;
    height: 44px;
    flex: none;
    border-radius: 12px;
    background: var(--secc);
    color: var(--on-secc);
}
.name {
    font-weight: 500;
}
</style>
