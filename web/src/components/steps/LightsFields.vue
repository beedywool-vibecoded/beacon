<script setup lang="ts">
// The light strip: color, white, brightness or an effect. Beacon sends it over Bluetooth itself,
// with nothing opening on the screen. With Lights connected (Settings → Apps), a scene of the
// account fills the same fields. Every step that shows something turns the strip on first.
import { computed, onMounted, ref } from 'vue';
import M3Slider from '@beedywool/kit/components/M3Slider.vue';
import M3Select from '@beedywool/kit/components/M3Select.vue';
import Icon from '@beedywool/kit/components/Icon.vue';
import ChoiceGroup from '../ChoiceGroup.vue';
import { EFFECTS, LIGHT_COLORS, type Step } from '@/lib/steps';
import { store } from '@/lib/store';
import { lookToStep, scenes, type SceneLook } from '@/lib/presets';

const s = defineModel<Step>({ required: true });
defineProps<{ advanced?: boolean }>();
const MODES = [
    { value: 'color', label: 'Color' },
    { value: 'white', label: 'White' },
    { value: 'effect', label: 'Effect' },
];
const effects = computed(() => EFFECTS.map((label, value) => ({ value: String(value), label })));
const pickable = computed(() => s.value.mode === 'color' || s.value.mode === 'white' || s.value.mode === 'effect');

// Lights' scenes, when connected: picking one copies its look into the step
const sceneList = ref<{ id: string; name: string; look: SceneLook }[]>([]);
const scene = ref('');
onMounted(async () => {
    const src = scenes();
    if (!src) return;
    try {
        sceneList.value = await src.list();
    } catch {
        // Lights didn't answer: the step is made by hand
    }
});
const sceneOptions = computed(() => sceneList.value.map((x) => ({ value: x.id, label: x.name })));
function useScene(id: string) {
    scene.value = id;
    const x = sceneList.value.find((y) => y.id === id);
    if (x) Object.assign(s.value, lookToStep(x.look));
}
</script>

<template>
    <template v-if="!advanced">
        <M3Select
            v-if="pickable && sceneOptions.length"
            :model-value="scene"
            :options="sceneOptions"
            label="A scene from Lights"
            @update:model-value="useScene"
        />
        <ChoiceGroup v-if="pickable" v-model="s.mode as string" :options="MODES" label="Lights show" />
        <template v-if="s.mode === 'color'">
            <div class="swatches" role="radiogroup" aria-label="Color">
                <button
                    v-for="c in LIGHT_COLORS"
                    :key="c.value"
                    v-tip="c.label"
                    type="button"
                    role="radio"
                    class="sw st"
                    :class="{ on: s.color === c.value }"
                    :aria-checked="s.color === c.value"
                    :aria-label="c.label"
                    :style="{ '--c': c.value }"
                    @click="s.color = c.value"
                >
                    <span v-if="s.color === c.value" class="chk"><Icon name="check" :size="16" /></span>
                </button>
                <label v-tip="'Any color'" class="sw any st" aria-label="Any color">
                    <Icon name="palette" :size="18" />
                    <input v-model="s.color" type="color" />
                </label>
            </div>
        </template>
        <div v-else-if="s.mode === 'white'" class="level">
            <span class="small muted">Warm</span>
            <M3Slider
                :model-value="s.white ?? 30"
                label="Warm to cool"
                :value-text="`${s.white} %`"
                @update:model-value="(v: number) => (s.white = v)"
            />
            <span class="small muted">Cool</span>
        </div>
        <template v-else-if="s.mode === 'effect'">
            <M3Select
                :model-value="String(s.effect ?? 8)"
                :options="effects"
                label="Effect"
                searchable
                @update:model-value="(v: string) => (s.effect = Number(v))"
            />
            <div class="level">
                <span class="small muted lbl">Speed</span>
                <M3Slider
                    :model-value="s.speed ?? 50"
                    label="Speed"
                    :value-text="`${s.speed} %`"
                    @update:model-value="(v: number) => (s.speed = v)"
                />
                <span class="pct">{{ s.speed }} %</span>
            </div>
        </template>
        <div v-if="pickable || s.mode === 'brightness'" class="level">
            <span class="small muted lbl">Brightness</span>
            <M3Slider
                :model-value="s.level ?? 60"
                label="Brightness"
                :value-text="`${s.level} %`"
                @update:model-value="(v: number) => (s.level = v)"
            />
            <span class="pct">{{ s.level }} %</span>
        </div>
        <p class="muted small note">
            {{
                store.light
                    ? `Sent to ${store.light.name || store.light.address}, turned on first.`
                    : 'Pick your strip in Settings first.'
            }}
        </p>
    </template>
</template>

<style scoped>
.swatches {
    display: flex;
    flex-wrap: wrap;
    gap: 8px;
}
.sw {
    position: relative;
    display: grid;
    place-items: center;
    width: 40px;
    height: 40px;
    border: 2px solid var(--outline-v);
    border-radius: 20px;
    background: var(--c);
    cursor: pointer;
    transition: border-radius 0.2s var(--ease);
}
.chk {
    display: grid;
    place-items: center;
    width: 22px;
    height: 22px;
    border-radius: 11px;
    background: var(--surface);
    color: var(--on-surface);
}
.sw.on {
    border-radius: 12px;
    border-color: var(--primary);
}
.sw.any {
    background: var(--sect-row, var(--schh));
    color: var(--on-surface);
}
.sw.any input {
    position: absolute;
    inset: 0;
    opacity: 0;
    cursor: pointer;
}
.level {
    display: flex;
    align-items: center;
    gap: 12px;
}
.level > :nth-child(2) {
    flex: 1;
}
.lbl {
    min-width: 72px;
}
.pct {
    min-width: 48px;
    text-align: right;
    font-variant-numeric: tabular-nums;
}
.note {
    margin: 0;
}
</style>
