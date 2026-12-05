<script setup lang="ts">
// "What this tag does": pick one of the automations or chores (or start a new automation). The tag
// page then writes it on that very tag.
import { computed } from 'vue';
import M3Dialog from '@beedywool/kit/components/M3Dialog.vue';
import Icon from '@beedywool/kit/components/Icon.vue';
import type { IconName } from '@beedywool/kit/components/Icon.vue';
import KindRows from './KindRows.vue';
import { automationIcon } from '@/lib/actions';
import { scheduleText } from '@/lib/chores';
import { allSteps } from '@/lib/steps';
import { store } from '@/lib/store';
import type { LinkTarget } from '@/lib/link';

const open = defineModel<boolean>({ required: true });
const emit = defineEmits<{ pick: [t: LinkTarget]; create: [] }>();

const automations = computed(() =>
    store.automations.map((a) => {
        const n = allSteps(a.turns.flat()).length;
        return {
            type: `a.${a.id}`,
            label: a.name || 'No name',
            icon: automationIcon(a),
            hint: a.turns.length > 1 ? `Takes turns, ${n} steps` : n === 1 ? '1 step' : `${n} steps`,
        };
    })
);
const chores = computed(() =>
    store.chores.map((c) => ({
        type: `c.${c.id}`,
        label: c.name || 'No name',
        icon: c.icon as IconName,
        hint: scheduleText(c.schedule),
    }))
);
const NEW = [
    { type: 'new', label: 'New automation', icon: 'plus' as IconName, hint: 'Start one, then come back here' },
];

function pick(type: string) {
    open.value = false;
    if (type === 'new') return emit('create');
    emit('pick', { kind: type.startsWith('a.') ? 'automation' : 'chore', id: type.slice(2) });
}
</script>

<template>
    <M3Dialog v-model="open" title="What this tag does" sheet>
        <template v-if="automations.length">
            <div class="sec-label"><Icon name="bolt" :size="18" /> Automations</div>
            <KindRows :kinds="automations" @pick="pick" />
        </template>
        <template v-if="chores.length">
            <div class="sec-label"><Icon name="chores" :size="18" /> Chores</div>
            <KindRows :kinds="chores" @pick="pick" />
        </template>
        <KindRows :kinds="NEW" @pick="pick" />
    </M3Dialog>
</template>
