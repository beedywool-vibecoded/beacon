<script setup lang="ts">
// The settings of one automation action, by kind, with Android's limits said in one line.
import Icon from '@beedywool/kit/components/Icon.vue';
import M3Slider from '@beedywool/kit/components/M3Slider.vue';
import AppPicker from './AppPicker.vue';
import {
    RINGER_CHOICES,
    STREAM_CHOICES,
    TOGGLE_CHOICES,
    actionKind,
    type Action,
    type Ringer,
    type Stream,
    type Toggle,
} from '@/lib/actions';

const a = defineModel<Action>({ required: true });
defineProps<{ problem: string | null }>();
const emit = defineEmits<{ remove: [] }>();

const setToggle = (v: Toggle) => {
    if (a.value.type === 'dnd' || a.value.type === 'flashlight') a.value.mode = v;
};
const setRinger = (v: Ringer) => {
    if (a.value.type === 'ringer') a.value.mode = v;
};
const setStream = (v: Stream) => {
    if (a.value.type === 'volume') a.value.stream = v;
};
const setShield = (v: 'on' | 'off') => {
    if (a.value.type === 'shield') a.value.mode = v;
};
</script>

<template>
    <div class="act">
        <div class="head">
            <span class="ic"><Icon :name="actionKind(a.type).icon" :size="20" /></span>
            <span class="t">{{ actionKind(a.type).label }}</span>
            <button v-tip="'Remove'" type="button" class="icon-btn st" aria-label="Remove" @click="emit('remove')">
                <Icon name="close" />
            </button>
        </div>
        <p v-if="actionKind(a.type).note" class="muted small note">{{ actionKind(a.type).note }}</p>

        <AppPicker
            v-if="a.type === 'open_app'"
            v-model="a.package"
            @label="(l) => a.type === 'open_app' && (a.label = l)"
        />
        <label v-else-if="a.type === 'open_url'" class="tf">
            <span class="lbl">Link</span>
            <input v-model="a.url" type="url" inputmode="url" autocapitalize="off" placeholder="https://" />
        </label>
        <div
            v-else-if="a.type === 'dnd' || a.type === 'flashlight'"
            class="segmented"
            role="radiogroup"
            :aria-label="actionKind(a.type).label"
        >
            <button
                v-for="c in TOGGLE_CHOICES"
                :key="c.value"
                type="button"
                role="radio"
                class="st"
                :aria-checked="a.mode === c.value"
                :class="{ on: a.mode === c.value }"
                @click="setToggle(c.value)"
            >
                <Icon v-if="a.mode === c.value" name="check" :size="18" /> {{ c.label }}
            </button>
        </div>
        <div v-else-if="a.type === 'ringer'" class="segmented" role="radiogroup" aria-label="Ring mode">
            <button
                v-for="c in RINGER_CHOICES"
                :key="c.value"
                type="button"
                role="radio"
                class="st"
                :aria-checked="a.mode === c.value"
                :class="{ on: a.mode === c.value }"
                @click="setRinger(c.value)"
            >
                <Icon v-if="a.mode === c.value" name="check" :size="18" /> {{ c.label }}
            </button>
        </div>
        <template v-else-if="a.type === 'volume'">
            <div class="segmented" role="radiogroup" aria-label="Which volume">
                <button
                    v-for="c in STREAM_CHOICES"
                    :key="c.value"
                    type="button"
                    role="radio"
                    class="st"
                    :aria-checked="a.stream === c.value"
                    :class="{ on: a.stream === c.value }"
                    @click="setStream(c.value)"
                >
                    <Icon v-if="a.stream === c.value" name="check" :size="18" /> {{ c.label }}
                </button>
            </div>
            <div class="level">
                <M3Slider v-model="a.level" label="Volume" :value-text="`${a.level} %`" />
                <span class="pct">{{ a.level }} %</span>
            </div>
        </template>
        <label v-else-if="a.type === 'intent'" class="tf">
            <span class="lbl">Link</span>
            <input v-model="a.uri" autocapitalize="off" placeholder="spotify:playlist:…" />
        </label>
        <div v-else-if="a.type === 'shield'" class="segmented" role="radiogroup" aria-label="Shield">
            <button
                v-for="c in [
                    { value: 'on' as const, label: 'Turn on' },
                    { value: 'off' as const, label: 'Turn off' },
                ]"
                :key="c.value"
                type="button"
                role="radio"
                class="st"
                :aria-checked="a.mode === c.value"
                :class="{ on: a.mode === c.value }"
                @click="setShield(c.value)"
            >
                <Icon v-if="a.mode === c.value" name="check" :size="18" /> {{ c.label }}
            </button>
        </div>
        <p v-if="problem" class="small problem">{{ problem }}</p>
    </div>
</template>

<style scoped>
/* One row of the dialog's linked list: corners from .linked (20 px outer ends, 6 px between, 2 px
   apart). On --sch, which is one step above the dialog's surface (M3Dialog raises it on a computer;
   on a phone the full-screen dialog sits on --surface); its fields one step further, like a
   FormSection's (--sect-row in an M3Dialog, --schh on a phone). */
.act {
    display: flex;
    flex-direction: column;
    gap: 12px;
    padding: 10px 16px 18px;
    background: var(--sch);
    border-radius: var(--row-radius, 16px);
    --select-bg: var(--sect-row, var(--schh));
}
.head {
    display: flex;
    align-items: center;
    gap: 14px;
    min-height: 44px;
    margin-right: -8px;
}
.ic {
    display: grid;
    place-items: center;
    width: 36px;
    height: 36px;
    flex: none;
    border-radius: 12px;
    background: var(--secc);
    color: var(--on-secc);
}
.problem {
    color: var(--error);
}
.note,
.problem {
    margin: 0;
}
.act .tf {
    background: var(--sect-row, var(--schh));
}
.t {
    flex: 1;
    min-width: 0;
    font-weight: 500;
}
.count {
    white-space: nowrap;
}
.level {
    display: flex;
    align-items: center;
    gap: 14px;
}
.level > :first-child {
    flex: 1;
}
.pct {
    min-width: 48px;
    text-align: right;
    font-variant-numeric: tabular-nums;
}
</style>
