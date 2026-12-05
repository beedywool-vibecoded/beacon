<script setup lang="ts">
// "Add a step": a searchable grid of icons, by category (Phone, Media, Lights, Apps, Web, Show,
// Logic, Your apps). A large floating dialog on a phone.
import { computed, ref, watch } from 'vue';
import M3Dialog from '@beedywool/kit/components/M3Dialog.vue';
import Icon from '@beedywool/kit/components/Icon.vue';
import IconChip from '../IconChip.vue';
import { CATEGORIES, STEP_ENTRIES, type Category, type StepEntry } from '@/lib/steps';
import ShapeLoader from '@beedywool/kit/components/ShapeLoader.vue';
import { hasPresetSources, listPresets, type Preset } from '@/lib/presets';

const open = defineModel<boolean>({ required: true });
const emit = defineEmits<{ pick: [e: StepEntry]; preset: [p: Preset] }>();

const query = ref('');
const cat = ref<Category | 'all'>('all');
// Your apps: asked from the connected apps each time the picker opens (their lists change there)
const presets = ref<Preset[]>([]);
const loadingPresets = ref(false);
watch(open, (v) => {
    if (v) {
        query.value = '';
        cat.value = 'all';
        if (hasPresetSources()) {
            loadingPresets.value = true;
            void listPresets()
                .then((l) => (presets.value = l))
                .finally(() => (loadingPresets.value = false));
        }
    }
});

const norm = (s: string) => s.toLowerCase().normalize('NFD').replace(/[̀-ͯ]/g, '');
const sections = computed(() => {
    const q = norm(query.value.trim());
    return CATEGORIES.filter((c) => cat.value === 'all' || c.id === cat.value)
        .map((c) => ({
            ...c,
            entries: STEP_ENTRIES.filter(
                (e) => e.cat === c.id && (!q || norm(`${e.label} ${e.words ?? ''} ${c.label}`).includes(q))
            ),
            presets:
                c.id === 'yourApps'
                    ? presets.value.filter((p) => !q || norm(`${p.label} ${p.source} ${c.label}`).includes(q))
                    : [],
        }))
        .filter(
            (c) =>
                c.entries.length ||
                c.presets.length ||
                (c.id === 'yourApps' && (cat.value === 'yourApps' || (loadingPresets.value && !q)))
        );
});
// "Cadence: play ‘Morning’" → "Play ‘Morning’": the section says the app already
const short = (p: Preset) => p.label.replace(/^[^:]+:\s*/, '').replace(/^./, (c) => c.toUpperCase());
const chips = [{ id: 'all' as const, label: 'All', icon: 'apps' as const }, ...CATEGORIES];
</script>

<template>
    <M3Dialog v-model="open" title="Add a step" sheet>
        <div class="picker">
            <label class="field search">
                <Icon name="search" :size="20" />
                <input
                    v-model="query"
                    type="text"
                    inputmode="search"
                    enterkeyhint="search"
                    placeholder="Search steps"
                    aria-label="Search steps"
                />
            </label>
            <div class="cats" data-hscroll role="radiogroup" aria-label="Category">
                <button
                    v-for="c in chips"
                    :key="c.id"
                    type="button"
                    role="radio"
                    class="cat st"
                    :class="{ on: cat === c.id }"
                    :aria-checked="cat === c.id"
                    @click="cat = c.id"
                >
                    <Icon :name="c.icon" :size="18" :filled="cat === c.id" /> {{ c.label }}
                </button>
            </div>
            <section v-for="c in sections" :key="c.id" class="sec">
                <div class="sec-label"><Icon :name="c.icon" :size="18" /> {{ c.label }}</div>
                <div v-if="c.entries.length" class="grid">
                    <button v-for="e in c.entries" :key="e.key" type="button" class="tile st" @click="emit('pick', e)">
                        <IconChip :name="e.icon" :size="48" />
                        <span class="lbl">{{ e.label }}</span>
                    </button>
                </div>
                <div v-else-if="c.presets.length" class="grid">
                    <button
                        v-for="p in c.presets"
                        :key="p.id"
                        v-tip="p.label"
                        type="button"
                        class="tile st"
                        :aria-label="p.label"
                        @click="emit('preset', p)"
                    >
                        <IconChip :name="p.icon" :size="48" />
                        <span class="lbl">{{ short(p) }}</span>
                        <span class="muted small src">{{ p.source }}</span>
                    </button>
                </div>
                <div v-else-if="loadingPresets" class="none"><ShapeLoader small label="Loading your apps" /></div>
                <p v-else-if="!hasPresetSources()" class="muted small none">
                    Connect your apps in Settings, Apps: their steps come here.
                </p>
                <p v-else class="muted small none">Your apps have nothing to offer here, or they did not answer.</p>
            </section>
            <p v-if="!sections.length" class="muted none">No step matches.</p>
        </div>
    </M3Dialog>
</template>

<style scoped>
.picker {
    display: flex;
    flex-direction: column;
    gap: 16px;
}
.search input {
    font: inherit;
}
.cats {
    display: flex;
    gap: 8px;
    overflow-x: auto;
    scrollbar-width: none;
}
.cat {
    display: inline-flex;
    align-items: center;
    gap: 6px;
    flex: none;
    height: 36px;
    padding: 0 14px 0 10px;
    border: 1px solid var(--outline-v);
    border-radius: 8px;
    background: transparent;
    color: var(--on-sv);
    font: inherit;
    font-size: 13px;
    font-weight: 500;
    cursor: pointer;
}
.cat.on {
    border-color: transparent;
    background: var(--secc);
    color: var(--on-secc);
}
.sec {
    display: flex;
    flex-direction: column;
    gap: 10px;
}
/* Tiles of one anatomy (icon, two lines at most): every tile the same height, no holes */
.grid {
    display: grid;
    grid-template-columns: repeat(auto-fill, minmax(92px, 1fr));
    gap: 8px;
}
.tile {
    display: flex;
    flex-direction: column;
    align-items: center;
    gap: 8px;
    padding: 12px 6px 10px;
    border: none;
    border-radius: 16px;
    background: var(--sch);
    color: var(--on-surface);
    font: inherit;
    cursor: pointer;
}
.lbl {
    display: -webkit-box;
    min-height: 2.6em;
    font-size: 13px;
    line-height: 1.3;
    text-align: center;
    -webkit-box-orient: vertical;
    -webkit-line-clamp: 2;
    line-clamp: 2;
    overflow: hidden;
}
.none {
    margin: 0;
}
.src {
    max-width: 100%;
    margin-top: -4px;
    overflow: hidden;
    text-align: center;
    text-overflow: ellipsis;
    white-space: nowrap;
}
</style>
