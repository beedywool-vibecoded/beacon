<script setup lang="ts">
// A tag's password (NTAG213/215/216): set one (asked twice) or remove it (asked once). The dialog
// only collects it; TagView holds the tag and says what happened.
import { computed, ref, watch } from 'vue';
import M3Dialog from '@beedywool/kit/components/M3Dialog.vue';

const open = defineModel<boolean>({ required: true });
const props = defineProps<{ remove: boolean }>();
const emit = defineEmits<{ done: [password: string] }>();

const pw = ref('');
const again = ref('');
watch(open, (v) => v && ((pw.value = ''), (again.value = '')));
const problem = computed(() => {
    if (!pw.value) return 'empty';
    if (props.remove) return null;
    if (pw.value.length < 4) return 'Use 4 characters or more.';
    if (again.value && again.value !== pw.value) return "The two don't match.";
    return again.value ? null : 'empty';
});
function send() {
    if (problem.value) return;
    open.value = false;
    emit('done', pw.value);
}
</script>

<template>
    <M3Dialog v-model="open" :title="remove ? 'Remove the password' : 'Set a password'">
        <form class="form" @submit.prevent="send">
            <p v-if="!remove" class="muted note">Writing to the tag will need it. It can't be recovered.</p>
            <label class="tf">
                <span class="lbl">{{ remove ? 'Current password' : 'Password' }}</span>
                <input v-model="pw" type="password" autocomplete="new-password" />
            </label>
            <label v-if="!remove" class="tf">
                <span class="lbl">Again</span>
                <input v-model="again" type="password" autocomplete="new-password" />
                <span v-if="problem && problem !== 'empty'" class="hint err">{{ problem }}</span>
            </label>
        </form>
        <template #actions>
            <button type="button" class="btn btn-text" @click="open = false">Cancel</button>
            <button type="button" class="btn btn-filled" :disabled="Boolean(problem)" @click="send">
                {{ remove ? 'Remove' : 'Set' }}
            </button>
        </template>
    </M3Dialog>
</template>

<style scoped>
.form {
    display: flex;
    flex-direction: column;
    gap: 16px;
}
.form .tf {
    background: var(--schh);
}
.note {
    margin: 0;
}
.err {
    color: var(--error);
}
</style>
