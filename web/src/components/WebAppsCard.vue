<script setup lang="ts">
// Settings → Apps: the person's web apps, for the step "Your web apps" (open one at a page). None
// ship with Beacon: each is a name and an address typed here, kept on the phone. One linked row per
// web app, a tap opens its dialog (Remove, Cancel, Save); "Add a web app" opens it empty.
import { computed, ref } from 'vue';
import Icon from '@beedywool/kit/components/Icon.vue';
import M3Dialog from '@beedywool/kit/components/M3Dialog.vue';
import M3Reveal from '@beedywool/kit/components/M3Reveal.vue';
import IconChip from './IconChip.vue';
import { toast } from '@beedywool/kit/lib/ui';
import { confirmDelete } from '@beedywool/kit/lib/confirm';
import { cleanUrl } from '@/lib/appLinks';
import { putWebApp, removeWebApp, webApps } from '@/lib/appStore';
import type { WebApp } from '@/lib/pwas';

const open = ref(false);
const editing = ref<WebApp | null>(null);
const name = ref('');
const url = ref('');
const problem = ref('');

function start(w: WebApp | null) {
    editing.value = w;
    name.value = w?.name ?? '';
    url.value = w?.url ?? '';
    problem.value = '';
    open.value = true;
}

const canSave = computed(() => !!name.value.trim() && !!url.value.trim());

async function save() {
    const u = cleanUrl(url.value);
    if (!u) {
        problem.value = 'Type the address (https://…), without a page.';
        return;
    }
    const w = { id: editing.value?.id ?? `w${Date.now().toString(36)}`, name: name.value.trim(), url: u };
    await putWebApp(w);
    open.value = false;
    toast(editing.value ? 'Saved.' : `${w.name} added.`);
}

async function remove() {
    const w = editing.value;
    if (!w) return;
    if (!(await confirmDelete(`Remove ${w.name}?`, 'Steps that open it keep working.', 'Remove'))) return;
    await removeWebApp(w.id);
    open.value = false;
    toast(`${w.name} removed.`);
}
</script>

<template>
    <section class="card">
        <div class="card-head">
            <Icon name="pwa" />
            <h2>Your web apps</h2>
        </div>
        <div class="body">
            <p class="muted small about">Add a web app once: the step Your web apps can then open it at any page.</p>
            <div v-if="webApps.length" class="linked">
                <button v-for="w in webApps" :key="w.id" type="button" class="row st" @click="start(w)">
                    <IconChip name="pwa" />
                    <span class="grow">
                        <span class="t ellipsis">{{ w.name }}</span>
                        <span class="muted small ellipsis">{{ w.url }}</span>
                    </span>
                    <Icon name="chevronRight" :size="20" class="muted" />
                </button>
            </div>
            <button type="button" class="btn btn-tonal st add" @click="start(null)">
                <Icon name="plus" :size="18" /> Add a web app
            </button>
        </div>

        <M3Dialog v-model="open" :title="editing ? editing.name : 'Add a web app'">
            <form class="form" @submit.prevent="save">
                <label class="tf">
                    <span class="lbl">Name</span>
                    <input v-model="name" type="text" autocomplete="off" placeholder="Photos" aria-label="Name" />
                </label>
                <label class="tf">
                    <span class="lbl">Address</span>
                    <input
                        v-model="url"
                        type="url"
                        inputmode="url"
                        autocomplete="off"
                        spellcheck="false"
                        placeholder="https://…"
                        aria-label="Address"
                    />
                </label>
                <M3Reveal :show="!!problem">
                    <p class="small err">{{ problem }}</p>
                </M3Reveal>
                <button type="submit" hidden />
            </form>
            <template #actions>
                <button v-if="editing" type="button" class="btn btn-text st danger" @click="remove">Remove</button>
                <span class="spacer" />
                <button type="button" class="btn btn-text st" @click="open = false">Cancel</button>
                <button type="button" class="btn btn-filled st" :disabled="!canSave" @click="save">Save</button>
            </template>
        </M3Dialog>
    </section>
</template>

<style scoped>
.body,
.form {
    display: flex;
    flex-direction: column;
    gap: 12px;
}
.form {
    gap: 16px;
}
.about,
.err {
    margin: 0;
}
.err {
    color: var(--error);
}
.add {
    align-self: flex-start;
}
.row {
    display: flex;
    align-items: center;
    gap: 14px;
    width: 100%;
    min-height: 64px;
    padding: 8px 14px 8px 10px;
    border: none;
    background: var(--sch);
    color: var(--on-surface);
    font: inherit;
    text-align: left;
    cursor: pointer;
}
.grow {
    display: flex;
    flex-direction: column;
    flex: 1;
    min-width: 0;
}
.danger {
    color: var(--error);
}
</style>
