<script setup lang="ts">
// Settings → Apps: the owner's apps Beacon can talk to. One linked row per app (connected or not); a
// tap opens its dialog: the address (filled in), the token made in that app, Save (checked first),
// Remove. Their steps then show under "Your apps" in "Add a step".
import { computed, ref } from 'vue';
import Icon from '@beedywool/kit/components/Icon.vue';
import M3Dialog from '@beedywool/kit/components/M3Dialog.vue';
import M3Reveal from '@beedywool/kit/components/M3Reveal.vue';
import ShapeLoader from '@beedywool/kit/components/ShapeLoader.vue';
import IconChip from './IconChip.vue';
import { toast } from '@beedywool/kit/lib/ui';
import { confirmDelete } from '@beedywool/kit/lib/confirm';
import { APPS, cleanUrl, defaultUrl, type AppDef } from '@/lib/appLinks';
import { appGet, links, putLink, removeLink } from '@/lib/appStore';

const open = ref(false);
const app = ref<AppDef>(APPS[0]!);
const url = ref('');
const token = ref('');
const problem = ref('');
const busy = ref(false);

const connected = (id: string) => !!links[id];

function start(a: AppDef) {
    app.value = a;
    url.value = links[a.id]?.url ?? defaultUrl(a.id);
    token.value = links[a.id]?.token ?? '';
    problem.value = '';
    open.value = true;
}

const canSave = computed(() => !!url.value.trim() && !!token.value.trim() && !busy.value);

async function save() {
    const u = cleanUrl(url.value);
    if (!u) {
        problem.value = 'Type the address (https://…).';
        return;
    }
    const link = { url: u, token: token.value.trim() };
    busy.value = true;
    problem.value = '';
    try {
        await appGet(link, app.value.check);
        await putLink(app.value.id, link);
        open.value = false;
        toast(`${app.value.name} connected.`);
    } catch (e) {
        problem.value = e instanceof Error ? e.message : 'It did not work.';
    } finally {
        busy.value = false;
    }
}

async function remove() {
    const a = app.value;
    if (!(await confirmDelete(`Remove ${a.name}?`, 'Steps made with it stop working.', 'Remove'))) return;
    await removeLink(a.id);
    open.value = false;
    toast(`${a.name} removed.`);
}
</script>

<template>
    <section class="card">
        <div class="card-head">
            <Icon name="yourApps" />
            <h2>Your apps</h2>
        </div>
        <div class="body">
            <p class="muted small about">Connect an app once: its steps show under Your apps when you add a step.</p>
            <div class="linked">
                <button v-for="a in APPS" :key="a.id" type="button" class="row st" @click="start(a)">
                    <IconChip :name="a.icon" />
                    <span class="grow">
                        <span class="t">{{ a.name }}</span>
                        <span class="muted small">{{ connected(a.id) ? 'Connected.' : a.can }}</span>
                    </span>
                    <Icon v-if="connected(a.id)" name="check" :size="20" class="ok" />
                    <Icon name="chevronRight" :size="20" class="muted" />
                </button>
            </div>
        </div>

        <M3Dialog v-model="open" :title="app.name">
            <form class="form" @submit.prevent="save">
                <p class="muted small lead">{{ app.can }}. {{ app.where }}</p>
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
                <label class="tf">
                    <span class="lbl">Token</span>
                    <input
                        v-model="token"
                        type="password"
                        autocomplete="off"
                        spellcheck="false"
                        placeholder="Paste the token"
                        aria-label="Token"
                    />
                </label>
                <M3Reveal :show="!!problem">
                    <p class="small err">{{ problem }}</p>
                </M3Reveal>
                <button type="submit" hidden />
            </form>
            <template #actions>
                <button v-if="connected(app.id)" type="button" class="btn btn-text st danger" @click="remove">
                    Remove
                </button>
                <span class="spacer" />
                <button type="button" class="btn btn-text st" @click="open = false">Cancel</button>
                <button type="button" class="btn btn-filled st" :disabled="!canSave" @click="save">
                    <ShapeLoader v-if="busy" small label="Checking" />
                    Save
                </button>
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
.lead,
.err {
    margin: 0;
}
.err {
    color: var(--error);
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
.ok {
    color: var(--primary);
}
.danger {
    color: var(--error);
}
</style>
