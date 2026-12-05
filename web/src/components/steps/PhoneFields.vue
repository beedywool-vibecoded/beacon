<script setup lang="ts">
// Phone steps: Do Not Disturb, ring mode, volume, flashlight, brightness, screen timeout, rotation,
// vibration, copying text, alarm, timer, call, text message, camera, a settings page.
import M3Slider from '@beedywool/kit/components/M3Slider.vue';
import M3Select from '@beedywool/kit/components/M3Select.vue';
import NumField from '@beedywool/kit/components/NumField.vue';
import SwitchRow from '@beedywool/kit/components/SwitchRow.vue';
import ChoiceGroup from '../ChoiceGroup.vue';
import TextField from '../TextField.vue';
import {
    RINGER_CHOICES,
    SETTINGS_PAGES,
    STREAM_CHOICES,
    TIMEOUT_CHOICES,
    TOGGLE_CHOICES,
    type Step,
} from '@/lib/steps';

const s = defineModel<Step>({ required: true });
defineProps<{ advanced?: boolean }>();
const num = (v: number | null, d: number) => (v === null || !Number.isFinite(v) ? d : v);
const minutes = (sec?: number) => Math.round((sec ?? 0) / 60);
</script>

<template>
    <template v-if="!advanced">
        <ChoiceGroup
            v-if="s.type === 'dnd' || s.type === 'flashlight' || s.type === 'rotate'"
            v-model="s.mode as string"
            :options="TOGGLE_CHOICES"
            label="Turn"
        />
        <ChoiceGroup
            v-else-if="s.type === 'ringer'"
            v-model="s.mode as string"
            :options="RINGER_CHOICES"
            label="Ring mode"
        />
        <template v-else-if="s.type === 'volume'">
            <M3Select v-model="s.stream as string" :options="STREAM_CHOICES" label="Which volume" />
            <div class="level">
                <M3Slider
                    :model-value="s.level ?? 50"
                    label="Volume"
                    :value-text="`${s.level} %`"
                    @update:model-value="(v: number) => (s.level = v)"
                />
                <span class="pct">{{ s.level }} %</span>
            </div>
        </template>
        <template v-else-if="s.type === 'brightness'">
            <ChoiceGroup
                v-model="s.mode as string"
                :options="[
                    { value: 'level', label: 'This level' },
                    { value: 'auto', label: 'Automatic' },
                ]"
                label="Brightness"
            />
            <div v-if="s.mode !== 'auto'" class="level">
                <M3Slider
                    :model-value="s.level ?? 50"
                    label="Brightness"
                    :value-text="`${s.level} %`"
                    @update:model-value="(v: number) => (s.level = v)"
                />
                <span class="pct">{{ s.level }} %</span>
            </div>
            <p class="muted small note">Needs the right to change system settings.</p>
        </template>
        <template v-else-if="s.type === 'screen_timeout'">
            <M3Select
                :model-value="String(s.seconds ?? 60)"
                :options="TIMEOUT_CHOICES.map((o) => ({ ...o, value: String(o.value) }))"
                label="Screen turns off after"
                @update:model-value="(v: string) => (s.seconds = Number(v))"
            />
            <p class="muted small note">Needs the right to change system settings.</p>
        </template>
        <TextField
            v-else-if="s.type === 'vibrate'"
            v-model="s.pattern"
            label="Pattern (ms on, off, on…)"
            placeholder="200, 100, 200"
            inputmode="numeric"
        />
        <TextField v-else-if="s.type === 'clipboard'" v-model="s.text" label="Text to copy" multiline vars />
        <template v-else-if="s.type === 'alarm'">
            <label class="tf">
                <span class="lbl">Time</span>
                <input
                    type="time"
                    :value="`${String(s.hour ?? 7).padStart(2, '0')}:${String(s.minute ?? 0).padStart(2, '0')}`"
                    @change="
                        (e) => {
                            const [h, m] = (e.target as HTMLInputElement).value.split(':').map(Number);
                            s.hour = h ?? 7;
                            s.minute = m ?? 0;
                        }
                    "
                />
            </label>
            <TextField v-model="s.text" label="Label" placeholder="Wake up" />
        </template>
        <template v-else-if="s.type === 'timer'">
            <NumField
                :model-value="minutes(s.seconds)"
                label="Minutes"
                integer
                :min="1"
                :max="1440"
                @update:model-value="(v) => (s.seconds = num(v, 5) * 60)"
            />
            <TextField v-model="s.text" label="Label" placeholder="Tea" />
        </template>
        <template v-else-if="s.type === 'call'">
            <TextField v-model="s.number" label="Number" type="tel" inputmode="tel" placeholder="+33 6…" />
            <SwitchRow
                v-model="s.direct as boolean"
                label="Call straight away"
                hint="Off: the number is ready to dial."
                icon="call"
            />
        </template>
        <template v-else-if="s.type === 'sms'">
            <TextField v-model="s.number" label="Number" type="tel" inputmode="tel" placeholder="+33 6…" />
            <TextField v-model="s.text" label="Message" multiline vars />
            <SwitchRow
                v-model="s.direct as boolean"
                label="Send straight away"
                hint="Off: the message opens, ready to send."
                icon="send"
            />
        </template>
        <ChoiceGroup
            v-else-if="s.type === 'camera'"
            v-model="s.mode as string"
            :options="[
                { value: 'photo', label: 'Photo' },
                { value: 'video', label: 'Video' },
            ]"
            label="Camera"
        />
        <M3Select
            v-else-if="s.type === 'settings'"
            v-model="s.page as string"
            :options="SETTINGS_PAGES"
            label="Page"
            searchable
        />
    </template>
</template>

<style scoped>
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
.note {
    margin: 0;
}
</style>
