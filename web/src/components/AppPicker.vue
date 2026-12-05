<script setup lang="ts">
// Choosing one of the phone's apps (a searchable select); the package name is what gets stored.
import { computed, onMounted } from 'vue';
import M3Select from '@beedywool/kit/components/M3Select.vue';
import { apps, loadApps } from '@/lib/apps';

const pkg = defineModel<string>({ required: true });
const emit = defineEmits<{ label: [label: string] }>();
onMounted(loadApps);
const options = computed(() => {
    const list = (apps.value ?? []).map((a) => ({ value: a.package, label: a.label, hint: a.package }));
    if (pkg.value && !list.some((o) => o.value === pkg.value))
        list.unshift({ value: pkg.value, label: pkg.value, hint: '' });
    return list;
});
const model = computed({
    get: () => pkg.value,
    set: (v: string) => {
        pkg.value = v;
        emit('label', apps.value?.find((a) => a.package === v)?.label ?? '');
    },
});
</script>

<template>
    <M3Select v-model="model" :options="options" label="App" searchable />
</template>
