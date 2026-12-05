<script setup lang="ts">
// Making or changing an automation: a name and its actions, in order. A big task: the full screen
// dialog on a phone. Adding an action opens the list of kinds.
import { computed, ref, watch } from 'vue';
import M3FullscreenDialog from '@beedywool/kit/components/M3FullscreenDialog.vue';
import M3Dialog from '@beedywool/kit/components/M3Dialog.vue';
import Icon from '@beedywool/kit/components/Icon.vue';
import { confirmAction } from '@beedywool/kit/lib/confirm';
import ActionEditor from './ActionEditor.vue';
import KindTiles from './KindTiles.vue';
import {
    ACTION_KINDS,
    actionProblem,
    automationProblem,
    emptyAction,
    type ActionType,
    type Automation,
} from '@/lib/actions';

const open = defineModel<boolean>({ required: true });
const props = defineProps<{ automation: Automation; isNew: boolean }>();
const emit = defineEmits<{ save: [a: Automation] }>();

// Plain copies: the store's objects are reactive proxies, which structuredClone refuses
const copy = (a: Automation) => JSON.parse(JSON.stringify(a)) as Automation;
const edit = ref<Automation>(copy(props.automation));
const start = ref('');
const tried = ref(false);
const adding = ref(false);
watch(
    open,
    (v) => {
        if (!v) return;
        edit.value = copy(props.automation);
        start.value = JSON.stringify(edit.value);
        tried.value = false;
    },
    { immediate: true }
);
const problem = computed(() => automationProblem(edit.value));

const keys = new WeakMap<object, number>();
let next = 0;
const keyOf = (r: object) => keys.get(r) ?? (keys.set(r, ++next), next);

function add(type: string) {
    edit.value.actions.push(emptyAction(type as ActionType));
    adding.value = false;
}

function save() {
    tried.value = true;
    if (problem.value) return;
    emit('save', { ...edit.value, name: edit.value.name.trim() });
    open.value = false;
}

async function beforeClose() {
    if (JSON.stringify(edit.value) === start.value) return true;
    return confirmAction('Discard changes?', 'What you changed here is lost.', 'Discard');
}
</script>

<template>
    <M3FullscreenDialog
        v-model="open"
        :title="isNew ? 'New automation' : 'Edit automation'"
        :before-close="beforeClose"
    >
        <template #action>
            <button type="button" class="btn btn-filled" @click="save">Save</button>
        </template>
        <div class="form">
            <label class="tf">
                <span class="lbl">Name</span>
                <input v-model="edit.name" maxlength="60" placeholder="Bedtime" />
            </label>
            <div class="sec-label"><Icon name="bolt" :size="18" /> When the tag touches the phone</div>
            <TransitionGroup v-if="edit.actions.length" tag="div" name="list" class="linked list-wrap">
                <ActionEditor
                    v-for="(a, i) in edit.actions"
                    :key="keyOf(a)"
                    v-model="edit.actions[i]!"
                    :problem="tried ? actionProblem(a) : null"
                    @remove="edit.actions.splice(i, 1)"
                />
            </TransitionGroup>
            <button type="button" class="btn btn-tonal add" @click="adding = true">
                <Icon name="plus" :size="18" /> Add an action
            </button>
            <p v-if="tried && problem" class="small problem">{{ problem }}</p>
        </div>
        <M3Dialog v-model="adding" title="Add an action" sheet>
            <KindTiles :kinds="ACTION_KINDS" @pick="add" />
        </M3Dialog>
    </M3FullscreenDialog>
</template>

<style scoped>
.form {
    display: flex;
    flex-direction: column;
    gap: 16px;
}
.form > .tf {
    background: var(--schh);
}
.add {
    align-self: flex-start;
}
.problem {
    margin: 0;
    color: var(--error);
}
</style>
