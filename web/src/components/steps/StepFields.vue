<script setup lang="ts">
// A step's own fields, by category; `advanced`: the ones behind More options.
import { computed } from 'vue';
import PhoneFields from './PhoneFields.vue';
import MediaFields from './MediaFields.vue';
import LightsFields from './LightsFields.vue';
import AppsFields from './AppsFields.vue';
import WebFields from './WebFields.vue';
import ShowFields from './ShowFields.vue';
import LogicFields from './LogicFields.vue';
import PrintFields from './PrintFields.vue';
import { entryOf, type Step } from '@/lib/steps';

const s = defineModel<Step>({ required: true });
defineProps<{ advanced?: boolean; problems?: boolean }>();
const cat = computed(() => entryOf(s.value).cat);
</script>

<template>
    <PhoneFields v-if="cat === 'phone' || (s.type === 'volume' && cat === 'media')" v-model="s" :advanced="advanced" />
    <MediaFields v-else-if="cat === 'media'" v-model="s" :advanced="advanced" />
    <LightsFields v-else-if="cat === 'lights'" v-model="s" :advanced="advanced" />
    <AppsFields v-else-if="cat === 'apps'" v-model="s" :advanced="advanced" />
    <WebFields v-else-if="cat === 'web'" v-model="s" :advanced="advanced" />
    <ShowFields v-else-if="cat === 'show'" v-model="s" :advanced="advanced" />
    <LogicFields v-else-if="cat === 'logic'" v-model="s" :advanced="advanced" :problems="problems" />
    <PrintFields v-else-if="cat === 'print'" v-model="s" :advanced="advanced" />
</template>
