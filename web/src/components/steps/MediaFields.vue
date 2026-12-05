<script setup lang="ts">
// Media steps with something to set: saying a text out loud, directions to an address.
import ChoiceGroup from '../ChoiceGroup.vue';
import TextField from '../TextField.vue';
import type { Step } from '@/lib/steps';

const s = defineModel<Step>({ required: true });
defineProps<{ advanced?: boolean }>();
</script>

<template>
    <template v-if="!advanced">
        <TextField v-if="s.type === 'speak'" v-model="s.text" label="Say" multiline vars placeholder="It is {time}." />
        <template v-else-if="s.type === 'navigate'">
            <TextField v-model="s.address" label="Address" placeholder="Gare de Lyon, Paris" vars />
            <ChoiceGroup
                v-model="s.mode as string"
                :options="[
                    { value: 'drive', label: 'Drive' },
                    { value: 'walk', label: 'Walk' },
                    { value: 'transit', label: 'Transit' },
                    { value: 'bike', label: 'Bike' },
                ]"
                label="Travel by"
            />
        </template>
    </template>
</template>
