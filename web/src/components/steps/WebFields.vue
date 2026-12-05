<script setup lang="ts">
// Web steps: a link or deep link, a web request (its details behind More options), a custom intent.
import Icon from '@beedywool/kit/components/Icon.vue';
import M3Select from '@beedywool/kit/components/M3Select.vue';
import NumField from '@beedywool/kit/components/NumField.vue';
import ChoiceGroup from '../ChoiceGroup.vue';
import TextField from '../TextField.vue';
import { HTTP_METHODS, type Extra, type Step } from '@/lib/steps';

const s = defineModel<Step>({ required: true });
defineProps<{ advanced?: boolean }>();

const methods = HTTP_METHODS.map((m) => ({ value: m, label: m }));
const EXTRA_TYPES: { value: Extra['type']; label: string }[] = [
    { value: 'string', label: 'Text' },
    { value: 'int', label: 'Whole number' },
    { value: 'long', label: 'Long number' },
    { value: 'float', label: 'Decimal' },
    { value: 'bool', label: 'Yes or no' },
    { value: 'uri', label: 'Link' },
];
const TARGETS = [
    { value: 'activity' as const, label: 'Open' },
    { value: 'broadcast' as const, label: 'Broadcast' },
    { value: 'service' as const, label: 'Service' },
];
const catText = () => (s.value.categories ?? []).join(', ');
const setCats = (v: string | undefined) =>
    (s.value.categories = (v ?? '')
        .split(',')
        .map((x) => x.trim())
        .filter(Boolean));
</script>

<template>
    <template v-if="!advanced">
        <TextField
            v-if="s.type === 'open_url'"
            v-model="s.url"
            label="Link or deep link"
            placeholder="https:// or spotify:…"
            type="url"
            inputmode="url"
            vars
        />
        <template v-else-if="s.type === 'http'">
            <div class="mrow">
                <M3Select v-model="s.method as string" :options="methods" label="Method" />
                <TextField v-model="s.url" label="Address" type="url" inputmode="url" placeholder="https://" vars />
            </div>
            <TextField
                v-if="s.method !== 'GET'"
                v-model="s.body"
                label="Body"
                multiline
                vars
                placeholder='{"on": true}'
            />
            <p class="muted small note">The answer is kept for the next steps: {http.body}.</p>
        </template>
        <template v-else-if="s.type === 'intent'">
            <ChoiceGroup v-model="s.target as 'activity'" :options="TARGETS" label="How" />
            <TextField v-model="s.action" label="Action" placeholder="android.intent.action.VIEW" />
            <TextField v-model="s.data" label="Data (link)" placeholder="geo:0,0?q=…" vars />
            <TextField v-model="s.package" label="Package (optional)" placeholder="com.example.app" />
        </template>
    </template>
    <template v-else>
        <template v-if="s.type === 'open_url'">
            <TextField v-model="s.package" label="Open with this app (package)" placeholder="com.spotify.music" />
        </template>
        <template v-else-if="s.type === 'http'">
            <div class="sec-label"><Icon name="list" :size="18" /> Headers</div>
            <div v-for="(h, i) in s.headers" :key="i" class="kv">
                <label class="tf"><span class="lbl">Name</span><input v-model="h.key" autocapitalize="off" /></label>
                <TextField v-model="h.value" label="Value" vars />
                <button
                    v-tip="'Remove'"
                    type="button"
                    class="icon-btn st"
                    aria-label="Remove"
                    @click="s.headers!.splice(i, 1)"
                >
                    <Icon name="close" />
                </button>
            </div>
            <button
                type="button"
                class="btn btn-text st small-add"
                @click="(s.headers ??= []).push({ key: '', value: '' })"
            >
                <Icon name="plus" :size="18" /> Add a header
            </button>
            <ChoiceGroup
                v-model="s.auth as 'none'"
                :options="[
                    { value: 'none', label: 'No sign-in' },
                    { value: 'basic', label: 'Basic' },
                    { value: 'bearer', label: 'Token' },
                ]"
                label="Sign-in"
            />
            <div v-if="s.auth === 'basic'" class="two">
                <TextField v-model="s.user" label="User" />
                <TextField v-model="s.password" label="Password" type="password" />
            </div>
            <TextField v-else-if="s.auth === 'bearer'" v-model="s.token" label="Token" type="password" />
            <NumField
                :model-value="s.timeout ?? 10"
                label="Give up after (s)"
                integer
                :min="1"
                :max="60"
                @update:model-value="(v) => (s.timeout = v ?? 10)"
            />
        </template>
        <template v-else-if="s.type === 'intent'">
            <TextField
                v-model="s.component"
                label="Component (package/.Class)"
                placeholder="com.example/.MainActivity"
            />
            <TextField v-model="s.mime" label="Type (MIME)" placeholder="text/plain" />
            <TextField
                :model-value="catText()"
                label="Categories (comma separated)"
                placeholder="android.intent.category.DEFAULT"
                @update:model-value="setCats"
            />
            <div class="sec-label"><Icon name="list" :size="18" /> Extras</div>
            <div v-for="(x, i) in s.extras" :key="i" class="extra">
                <div class="two">
                    <label class="tf"><span class="lbl">Key</span><input v-model="x.key" autocapitalize="off" /></label>
                    <M3Select v-model="x.type" :options="EXTRA_TYPES" label="Type" />
                </div>
                <div class="kv">
                    <TextField v-model="x.value" label="Value" vars />
                    <button
                        v-tip="'Remove'"
                        type="button"
                        class="icon-btn st"
                        aria-label="Remove"
                        @click="s.extras!.splice(i, 1)"
                    >
                        <Icon name="close" />
                    </button>
                </div>
            </div>
            <button
                type="button"
                class="btn btn-text st small-add"
                @click="(s.extras ??= []).push({ key: '', type: 'string', value: '' })"
            >
                <Icon name="plus" :size="18" /> Add an extra
            </button>
        </template>
    </template>
</template>

<style scoped>
.mrow {
    display: grid;
    grid-template-columns: 120px 1fr;
    gap: 8px;
}
.two {
    display: grid;
    grid-template-columns: 1fr 1fr;
    gap: 8px;
}
.kv {
    display: flex;
    align-items: center;
    gap: 8px;
}
.kv > .tf {
    flex: 1;
}
.extra {
    display: flex;
    flex-direction: column;
    gap: 8px;
}
.small-add {
    align-self: flex-start;
}
.note {
    margin: 0;
}
</style>
