<script setup lang="ts">
// Making or changing an automation (a big task: full screen on a phone). Its icon and name, what a
// tap does (steps, in order), and, folded under More options, taking turns, asking before running
// and what a failed step does. Someone who never opens More options still gets a working automation.
import { computed, ref, watch } from 'vue';
import M3FullscreenDialog from '@beedywool/kit/components/M3FullscreenDialog.vue';
import M3Dialog from '@beedywool/kit/components/M3Dialog.vue';
import M3Expand from '@beedywool/kit/components/M3Expand.vue';
import M3Reveal from '@beedywool/kit/components/M3Reveal.vue';
import Icon from '@beedywool/kit/components/Icon.vue';
import { confirmAction } from '@beedywool/kit/lib/confirm';
import ChoiceGroup from './ChoiceGroup.vue';
import IconGrid from './IconGrid.vue';
import NeedsNotice from './NeedsNotice.vue';
import StepList from './steps/StepList.vue';
import { automationIcon, automationNeeds, automationProblem, type Automation } from '@/lib/actions';
import { TEMPLATES } from '@/lib/gallery';
import { expandPresets } from '@/lib/presets';
import { riskyOnCopiedTag } from '@/lib/steps';
import type { IconName } from '@beedywool/kit/components/Icon.vue';

const open = defineModel<boolean>({ required: true });
const props = defineProps<{ automation: Automation; isNew: boolean }>();
const emit = defineEmits<{ save: [a: Automation] }>();

const copy = (a: Automation) => JSON.parse(JSON.stringify(a)) as Automation;
const edit = ref<Automation>(copy(props.automation));
const start = ref('');
const tried = ref(false);
const turn = ref(0);
const iconOpen = ref(false);
watch(
    open,
    (v) => {
        if (!v) return;
        edit.value = copy(props.automation);
        start.value = JSON.stringify(edit.value);
        tried.value = false;
        turn.value = 0;
    },
    { immediate: true }
);
const problem = computed(() => automationProblem(edit.value));
// Without asking first, a copied tag runs these steps for whoever holds it
const copiedRisk = computed(() => edit.value.turns.some(riskyOnCopiedTag));
const needs = computed(() => automationNeeds(edit.value));

const ICONS: IconName[] = [
    ...new Set<IconName>([
        'bolt',
        ...TEMPLATES.map((t) => t.icon),
        'home',
        'work',
        'desk',
        'coffee',
        'music',
        'tv',
        'alarm',
        'lightbulb',
        'shield',
        'school',
        'walk',
        'kitchen',
        'door',
        'pets',
        'bike',
    ]),
];

// Taking turns: tap 1 does the first list, tap 2 the second…
const taking = computed({
    get: () => edit.value.turns.length > 1,
    set: (v: boolean) => {
        if (v && edit.value.turns.length < 2) edit.value.turns.push([]);
        if (!v) edit.value.turns = [edit.value.turns[0] ?? []];
        turn.value = Math.min(turn.value, edit.value.turns.length - 1);
    },
});
const turnChoices = computed(() => edit.value.turns.map((_, i) => ({ value: i, label: `Tap ${i + 1}` })));
function addTurn() {
    edit.value.turns.push([]);
    turn.value = edit.value.turns.length - 1;
}
function removeTurn() {
    edit.value.turns.splice(turn.value, 1);
    turn.value = Math.max(0, turn.value - 1);
}
const CONFIRM = [
    { value: 'none' as const, label: 'No' },
    { value: 'notification' as const, label: 'Notification' },
    { value: 'popup' as const, label: 'Popup' },
];
const ERRORS = [
    { value: 'continue' as const, label: 'Go on' },
    { value: 'stop' as const, label: 'Stop' },
];

async function save() {
    tried.value = true;
    if (problem.value) return;
    // Steps from Your apps become the plain steps they stand for: the native side never sees a preset
    const turns = await Promise.all(edit.value.turns.map((t) => expandPresets(t)));
    emit('save', { ...edit.value, turns, name: edit.value.name.trim() });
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
            <button type="button" class="btn btn-filled st" @click="save">Save</button>
        </template>
        <div class="form">
            <div class="name">
                <button v-tip="'Icon'" type="button" class="iconbtn st" aria-label="Icon" @click="iconOpen = true">
                    <Icon :name="automationIcon(edit)" filled />
                </button>
                <label class="tf grow">
                    <span class="lbl">Name</span>
                    <input v-model="edit.name" maxlength="60" placeholder="Bedtime" />
                </label>
            </div>
            <NeedsNotice :needs="needs" />
            <div class="sec-label"><Icon name="contactless" :size="18" /> When the tag touches the phone</div>
            <div v-if="taking" class="turns">
                <ChoiceGroup v-model="turn" :options="turnChoices" label="Which tap" />
                <button
                    v-if="edit.turns.length < 4"
                    v-tip="'Add a tap'"
                    type="button"
                    class="icon-btn st"
                    aria-label="Add a tap"
                    @click="addTurn"
                >
                    <Icon name="plus" />
                </button>
                <button
                    v-if="edit.turns.length > 2"
                    v-tip="'Remove this tap'"
                    type="button"
                    class="icon-btn st"
                    aria-label="Remove this tap"
                    @click="removeTurn"
                >
                    <Icon name="remove" />
                </button>
            </div>
            <StepList :key="turn" v-model="edit.turns[turn]!" :problems="tried" />
            <M3Expand class="more">
                <template #summary>
                    <Icon name="tune" :size="20" />
                    <span class="grow">More options</span>
                </template>
                <div class="more-body">
                    <div class="opt">
                        <div>
                            <div>Each tap</div>
                            <div class="muted small">Taking turns: tap 1 does one thing, tap 2 another.</div>
                        </div>
                        <ChoiceGroup
                            v-model="taking"
                            :options="[
                                { value: false, label: 'Same steps' },
                                { value: true, label: 'Take turns' },
                            ]"
                            label="Each tap"
                        />
                    </div>
                    <div class="opt">
                        <div>
                            <div>Ask before running</div>
                            <div class="muted small">Run or Cancel, in a notification or a popup.</div>
                        </div>
                        <ChoiceGroup v-model="edit.confirm" :options="CONFIRM" label="Ask before running" />
                    </div>
                    <M3Reveal :show="edit.confirm === 'none' && copiedRisk">
                        <p class="small muted">
                            A copied tag runs it too: ask first for calls and texts.
                        </p>
                    </M3Reveal>
                    <div class="opt">
                        <div>
                            <div>When a step fails</div>
                            <div class="muted small">Each step can say otherwise in its own options.</div>
                        </div>
                        <ChoiceGroup v-model="edit.onError" :options="ERRORS" label="When a step fails" />
                    </div>
                </div>
            </M3Expand>
            <p v-if="tried && problem" class="small err">{{ problem }}</p>
        </div>
        <M3Dialog v-model="iconOpen" title="Icon">
            <IconGrid v-model="edit.icon" :icons="ICONS" @update:model-value="iconOpen = false" />
        </M3Dialog>
    </M3FullscreenDialog>
</template>

<style scoped>
.form {
    display: flex;
    flex-direction: column;
    gap: 16px;
}
.name {
    display: flex;
    align-items: center;
    gap: 12px;
}
.iconbtn {
    display: grid;
    place-items: center;
    width: 56px;
    height: 56px;
    flex: none;
    border: none;
    border-radius: 18px;
    background: var(--pc);
    color: var(--on-pc);
    cursor: pointer;
}
.turns {
    display: flex;
    align-items: center;
    gap: 8px;
}
.more-body {
    display: flex;
    flex-direction: column;
    gap: 16px;
    padding: 12px 0 4px;
}
.opt {
    display: flex;
    flex-direction: column;
    gap: 10px;
}
.err {
    margin: 0;
    color: var(--error);
}
</style>
