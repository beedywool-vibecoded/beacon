<script setup lang="ts" generic="T extends string | number | boolean">
// A choice among 2 to 4 options, all visible: the kit's .segmented button group (radiogroup).
import Icon from '@beedywool/kit/components/Icon.vue';

const model = defineModel<T>({ required: true });
defineProps<{ options: { value: T; label: string }[]; label: string }>();
</script>

<template>
    <div class="segmented" role="radiogroup" :aria-label="label">
        <button
            v-for="c in options"
            :key="String(c.value)"
            type="button"
            role="radio"
            class="st"
            :aria-checked="model === c.value"
            :class="{ on: model === c.value }"
            @click="model = c.value"
        >
            <Icon v-if="model === c.value" name="check" :size="18" /> {{ c.label }}
        </button>
    </div>
</template>
