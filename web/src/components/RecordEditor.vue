<script setup lang="ts">
// The fields of one record on the Write page, by kind, as one row of the page's linked list (its
// corners come from the .linked list around it). Edits the record in place.
import Icon from '@beedywool/kit/components/Icon.vue';
import AppPicker from './AppPicker.vue';
import { kindOf, type RecordSpec } from '@/lib/records';

const r = defineModel<RecordSpec>({ required: true });
defineProps<{ problem: string | null; index: number; count: number }>();
const emit = defineEmits<{ remove: [] }>();
</script>

<template>
    <div class="rec">
        <div class="head">
            <span class="ic"><Icon :name="kindOf(r.type)?.icon ?? 'info'" :size="20" /></span>
            <span class="t">{{ kindOf(r.type)?.label }}</span>
            <span v-if="count > 1" class="muted small count">{{ index + 1 }} of {{ count }}</span>
            <button v-tip="'Remove'" type="button" class="icon-btn st" aria-label="Remove" @click="emit('remove')">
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
                        class="st"
                        :class="{ on: r.auth === 'WPA' }"
                        @click="r.auth = 'WPA'"
                    >
                        <Icon v-if="r.auth === 'WPA'" name="check" :size="18" /> Password
                    </button>
                    <button
                        type="button"
                        role="radio"
                        :aria-checked="r.auth === 'OPEN'"
                        class="st"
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
    </div>
</template>

<style scoped>
/* A row of a linked list (2 px apart, 20 px outer corners, 6 px between) on the card's --sch; its
   fields one step up */
.rec {
    display: flex;
    flex-direction: column;
    gap: 12px;
    padding: 10px 16px 18px;
    border-radius: var(--row-radius, 16px);
    background: var(--sch);
    --select-bg: var(--schh);
}
.rec .tf {
    background: var(--schh);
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
.t {
    flex: 1;
    min-width: 0;
    font-weight: 500;
}
.count {
    white-space: nowrap;
}
.fields {
    display: flex;
    flex-direction: column;
    gap: 16px;
}
.problem {
    margin: 0;
    color: var(--error);
}
</style>
