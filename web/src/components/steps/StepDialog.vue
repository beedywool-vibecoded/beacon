<script setup lang="ts">
// Editing one step: its few fields, then "More options" (only if…, what a failure does, and the
// step's own details: HTTP headers, intent extras…). A small step floats; a big one ("Only if…",
// a web request, a notification) takes the full screen on a phone.
import { computed, ref, watch } from 'vue';
import M3Dialog from '@beedywool/kit/components/M3Dialog.vue';
import M3FullscreenDialog from '@beedywool/kit/components/M3FullscreenDialog.vue';
import M3Expand from '@beedywool/kit/components/M3Expand.vue';
import Icon from '@beedywool/kit/components/Icon.vue';
import { confirmAction } from '@beedywool/kit/lib/confirm';
import StepFields from './StepFields.vue';
import ConditionList from './ConditionList.vue';
import ChoiceGroup from '../ChoiceGroup.vue';
import IconChip from '../IconChip.vue';
import { isBig } from './fields';
import { cloneStep, entryOf, isGone, stepIcon, stepProblem, type Step } from '@/lib/steps';
import { sentence } from '@/lib/sentence';

const open = defineModel<boolean>({ required: true });
const props = defineProps<{ step: Step; isNew: boolean; nested?: boolean }>();
const emit = defineEmits<{ done: [s: Step]; remove: [id: string] }>();

const edit = ref<Step>(cloneStep(props.step));
const start = ref('');
const tried = ref(false);
watch(
    open,
    (v) => {
        if (!v) return;
        edit.value = cloneStep(props.step);
        start.value = JSON.stringify(edit.value);
        tried.value = false;
    },
    { immediate: true }
);
const big = computed(() => isBig(edit.value));
const title = computed(() => entryOf(edit.value).label);
const problem = computed(() => stepProblem(edit.value));
// A step this version doesn't have (printing, removed in 0.2.1): nothing to edit, only Remove
const gone = computed(() => isGone(edit.value));
const ERRORS = [
    { value: 'default', label: 'Usual' },
    { value: 'stop', label: 'Stop' },
    { value: 'continue', label: 'Go on' },
];
const onError = computed({
    get: () => edit.value.onError ?? 'default',
    set: (v: string) => {
        if (v === 'default') delete edit.value.onError;
        else edit.value.onError = v as 'stop' | 'continue';
    },
});
const when = computed({
    get: () => edit.value.when ?? [],
    set: (v) => {
        if (v.length) edit.value.when = v;
        else delete edit.value.when;
    },
});
const moreCount = computed(() => (edit.value.when?.length ?? 0) + (edit.value.onError ? 1 : 0));

function done() {
    tried.value = true;
    if (problem.value) return;
    emit('done', edit.value);
    open.value = false;
}
async function remove() {
    if (!props.isNew) emit('remove', edit.value.id);
    open.value = false;
}
async function beforeClose() {
    if (props.isNew || JSON.stringify(edit.value) === start.value) return true;
    return confirmAction('Discard changes?', 'What you changed in this step is lost.', 'Discard');
}
</script>

<template>
    <component :is="big ? M3FullscreenDialog : M3Dialog" v-model="open" :title="title" :before-close="beforeClose">
        <template v-if="big" #action>
            <button type="button" class="btn btn-filled st" @click="done">Done</button>
        </template>
        <div class="form">
            <div class="what">
                <IconChip :name="stepIcon(edit)" :size="48" />
                <span class="sen">{{ sentence(edit) }}</span>
            </div>
            <p v-if="gone" class="muted gone">Beacon can’t do this anymore. Tags skip it and run the other steps.</p>
            <StepFields v-if="!gone" v-model="edit" :problems="tried" />
            <M3Expand v-if="!gone" class="more">
                <template #summary>
                    <Icon name="tune" :size="20" />
                    <span class="grow">More options</span>
                    <span v-if="moreCount" class="chip">{{ moreCount }}</span>
                </template>
                <div class="more-body">
                    <StepFields v-model="edit" advanced />
                    <div class="sec-label"><Icon name="branch" :size="18" /> Only if</div>
                    <ConditionList v-model="when" v-model:any="edit.whenAny" :problems="tried" />
                    <div class="sec-label"><Icon name="alert" :size="18" /> If this step fails</div>
                    <ChoiceGroup v-model="onError" :options="ERRORS" label="If this step fails" />
                </div>
            </M3Expand>
            <p v-if="tried && problem" class="small err">{{ problem }}</p>
            <button v-if="big" type="button" class="btn btn-text st rm" :class="{ danger: !isNew }" @click="remove">
                <Icon :name="isNew ? 'close' : 'remove'" :size="18" /> {{ isNew ? 'Cancel' : 'Remove this step' }}
            </button>
        </div>
        <template v-if="!big" #actions>
            <button type="button" class="btn btn-text st" :class="{ danger: !isNew }" @click="remove">
                {{ isNew ? 'Cancel' : 'Remove' }}
            </button>
            <button type="button" class="btn btn-filled st" @click="done">{{ isNew ? 'Add' : 'Done' }}</button>
        </template>
    </component>
</template>

<style scoped>
.form {
    display: flex;
    flex-direction: column;
    gap: 16px;
}
.gone {
    margin: 0;
}
.what {
    display: flex;
    align-items: center;
    gap: 14px;
}
.sen {
    font-weight: 500;
    overflow-wrap: anywhere;
}
.more-body {
    display: flex;
    flex-direction: column;
    gap: 16px;
    padding: 12px 0 4px;
}
.err {
    margin: 0;
    color: var(--error);
}
.danger {
    color: var(--error);
}
.rm {
    align-self: flex-start;
}
</style>
