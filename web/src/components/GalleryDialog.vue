<script setup lang="ts">
// "New automation" starts here: ready-made automations (each works once saved) or Blank; the apps
// connected in Settings → Apps add theirs.
import M3Dialog from '@beedywool/kit/components/M3Dialog.vue';
import IconChip from './IconChip.vue';
import { computed } from 'vue';
import { TEMPLATES, type Template } from '@/lib/gallery';
import { appTemplates } from '@/lib/appPresets';
import { links } from '@/lib/appStore';

const open = defineModel<boolean>({ required: true });
const emit = defineEmits<{ pick: [t: Template | null] }>();
// The connected apps' own ready-made automations come after Beacon's
const all = computed<Template[]>(() => [...TEMPLATES, ...appTemplates(links)]);
</script>

<template>
    <M3Dialog v-model="open" title="New automation" sheet>
        <div class="grid">
            <button type="button" class="tile st" @click="emit('pick', null)">
                <IconChip name="plus" :size="48" tone="primary" />
                <span class="t">Blank</span>
                <span class="small muted h">Start from nothing</span>
            </button>
            <button v-for="t in all" :key="t.id" type="button" class="tile st" @click="emit('pick', t)">
                <IconChip :name="t.icon" :size="48" />
                <span class="t">{{ t.name }}</span>
                <span class="small muted h">{{ t.hint }}</span>
            </button>
        </div>
    </M3Dialog>
</template>

<style scoped>
/* Tiles of one anatomy (icon, name, a line clamped to two): the same height, no holes */
.grid {
    display: grid;
    grid-template-columns: repeat(auto-fill, minmax(140px, 1fr));
    gap: 8px;
}
.tile {
    display: flex;
    flex-direction: column;
    align-items: flex-start;
    gap: 8px;
    padding: 14px;
    border: none;
    border-radius: 16px;
    background: var(--sch);
    color: var(--on-surface);
    font: inherit;
    text-align: left;
    cursor: pointer;
}
.t {
    font-weight: 500;
}
.h {
    display: -webkit-box;
    min-height: 2.9em;
    -webkit-box-orient: vertical;
    -webkit-line-clamp: 2;
    line-clamp: 2;
    overflow: hidden;
}
</style>
