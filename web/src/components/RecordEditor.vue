<script setup lang="ts">
// The fields of one record on the Write page, by kind. Edits the record in place.
import Icon from '@beedywool/kit/components/Icon.vue';
import AppPicker from './AppPicker.vue';
import { kindOf, type RecordSpec } from '@/lib/records';

const r = defineModel<RecordSpec>({ required: true });
defineProps<{ problem: string | null; index: number; count: number }>();
const emit = defineEmits<{ remove: [] }>();
</script>

<template>
    <section class="card rec">
        <div class="card-head">
            <Icon :name="kindOf(r.type)?.icon ?? 'info'" />
            <h2>{{ kindOf(r.type)?.label }}</h2>
            <span v-if="count > 1" class="muted small">{{ index + 1 }} of {{ count }}</span>
            <button v-tip="'Remove'" type="button" class="icon-btn" aria-label="Remove" @click="emit('remove')">
                <Icon name="close" />
            </button>
        </div>
        <div class="fields">
            <template v-if="r.type === 'url'">
                <label class="tf">
                    <span class="lbl">Link</span>
                    <input v-model="r.url" type="url" inputmode="url" autocapitalize="off" placeholder="example.com" />
                </label>
            </template>
            <template v-else-if="r.type === 'text'">
                <label class="tf">
                    <span class="lbl">Text</span>
                    <textarea v-model="r.text" rows="3" maxlength="400" />
                </label>
            </template>
            <template v-else-if="r.type === 'wifi'">
                <label class="tf">
                    <span class="lbl">Network name</span>
                    <input v-model="r.ssid" autocapitalize="off" autocomplete="off" />
                </label>
                <div class="segmented" role="radiogroup" aria-label="Security">
                    <button
                        type="button"
                        role="radio"
                        :aria-checked="r.auth === 'WPA'"
                        :class="{ on: r.auth === 'WPA' }"
                        @click="r.auth = 'WPA'"
                    >
                        <Icon v-if="r.auth === 'WPA'" name="check" :size="18" /> Password
                    </button>
                    <button
                        type="button"
                        role="radio"
                        :aria-checked="r.auth === 'OPEN'"
                        :class="{ on: r.auth === 'OPEN' }"
                        @click="r.auth = 'OPEN'"
                    >
                        <Icon v-if="r.auth === 'OPEN'" name="check" :size="18" /> Open
                    </button>
                </div>
                <label v-if="r.auth === 'WPA'" class="tf">
                    <span class="lbl">Password</span>
                    <input v-model="r.password" autocapitalize="off" autocomplete="off" />
                </label>
            </template>
            <template v-else-if="r.type === 'contact'">
                <label class="tf"><span class="lbl">Name</span><input v-model="r.name" autocomplete="off" /></label>
                <label class="tf">
                    <span class="lbl">Phone</span><input v-model="r.phone" type="tel" autocomplete="off" />
                </label>
                <label class="tf">
                    <span class="lbl">E-mail</span><input v-model="r.email" type="email" autocomplete="off" />
                </label>
                <label class="tf"> <span class="lbl">Company</span><input v-model="r.org" autocomplete="off" /> </label>
            </template>
            <template v-else-if="r.type === 'phone'">
                <label class="tf">
                    <span class="lbl">Phone number</span><input v-model="r.number" type="tel" autocomplete="off" />
                </label>
            </template>
            <template v-else-if="r.type === 'sms'">
                <label class="tf">
                    <span class="lbl">Phone number</span><input v-model="r.number" type="tel" autocomplete="off" />
                </label>
                <label class="tf">
                    <span class="lbl">Message</span>
                    <textarea v-model="r.body" rows="2" maxlength="300" />
                </label>
            </template>
            <template v-else-if="r.type === 'email'">
                <label class="tf">
                    <span class="lbl">To</span><input v-model="r.to" type="email" autocomplete="off" />
                </label>
                <label class="tf"><span class="lbl">Subject</span><input v-model="r.subject" /></label>
                <label class="tf">
                    <span class="lbl">Message</span>
                    <textarea v-model="r.body" rows="2" maxlength="300" />
                </label>
            </template>
            <template v-else-if="r.type === 'app'">
                <AppPicker v-model="r.package" @label="(l) => r.type === 'app' && (r.label = l)" />
            </template>
            <p v-if="problem" class="small problem">{{ problem }}</p>
        </div>
    </section>
</template>

<style scoped>
.fields {
    display: flex;
    flex-direction: column;
    gap: 16px;
}
.problem {
    margin: 0;
    color: var(--on-sv);
}
</style>
