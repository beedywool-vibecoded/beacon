<script setup lang="ts">
// One tag: what it does (the automation or chore written on it, chosen and written from here), what's
// on it, the chip, and what can be done to it (copy, erase, password, read-only).
// What was read comes from this session's last scan of it (`reads`); a saved tag not scanned since
// Beacon started shows its library entry and asks to be scanned for the rest.
import { computed, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import Icon from '@beedywool/kit/components/Icon.vue';
import ProgressBar from '@beedywool/kit/components/ProgressBar.vue';
import { toast } from '@beedywool/kit/lib/ui';
import { confirmAction, confirmDelete } from '@beedywool/kit/lib/confirm';
import SaveTagDialog from '@/components/SaveTagDialog.vue';
import PasswordDialog from '@/components/PasswordDialog.vue';
import NfcNotice from '@/components/NfcNotice.vue';
import IconChip from '@/components/IconChip.vue';
import LinkPicker from '@/components/LinkPicker.vue';
import { describe, holdsOther, linkOf, writeLink, type LinkTarget } from '@/lib/link';
import { holdTag } from '@/lib/scan';
import { findTag, reads, removeTag, store } from '@/lib/store';
import { ago, tagIcon, type SavedTag } from '@/lib/library';
import { describeDecoded, editable, type RecordSpec } from '@/lib/records';
import { draft } from '@/lib/draft';
import type { ScanOp, TagInfo } from '@/lib/nfc';

const route = useRoute();
const router = useRouter();
const uid = computed(() => String(route.params.uid ?? ''));
const saved = computed(() => findTag(uid.value));
const read = computed<TagInfo | undefined>(() => reads[uid.value]);
const busy = ref(false);

const entry = computed<SavedTag>(
    () =>
        saved.value ?? {
            uid: uid.value,
            name: '',
            place: '',
            icon: 'nfc',
            type: read.value?.type ?? '',
            lastScanned: Date.now(),
        }
);
const editing = ref(false);
const pwOpen = ref(false);

// What this tag does: the link written on it, or one chosen here and not written yet
const link = computed(() => linkOf(uid.value));
const picking = ref(false);
const choice = ref<LinkTarget | null>(null);
const chosen = computed(() => (choice.value ? describe(choice.value) : null));
const KIND = { automation: 'Automation', chore: 'Chore' } as const;
// Back from "New automation" (?pick=a.<id>): the new one is offered for writing
watch(
    () => route.query.pick,
    (p) => {
        if (typeof p !== 'string' || p.length < 3) return;
        choice.value = { kind: p.startsWith('c.') ? 'chore' : 'automation', id: p.slice(2) };
        void router.replace({ query: {} });
    },
    { immediate: true }
);
const blankLine = computed(() =>
    holdsOther(read.value)
        ? 'What it holds opens in other apps. It runs nothing in Beacon until an automation or chore is written on it.'
        : 'It does nothing by itself until an automation or chore is written on it.'
);
async function writeChoice() {
    if (!choice.value) return;
    if (holdsOther(read.value)) {
        const ok = await confirmAction('Write over what’s on it?', 'What the tag holds now is replaced.', 'Write');
        if (!ok) return;
    }
    busy.value = true;
    try {
        const t = await writeLink(choice.value, uid.value);
        if (!t) return;
        choice.value = null;
        toast('Written.');
    } finally {
        busy.value = false;
    }
}
function editLink() {
    const l = link.value;
    if (l) void router.push(l.kind === 'automation' ? `/automations?edit=${l.id}` : `/chores?edit=${l.id}`);
}
const createAutomation = () => void router.push(`/automations?new=1&tag=${encodeURIComponent(uid.value)}`);
const readOnly = computed(() => !!read.value && !read.value.writable);

const records = computed(() =>
    (read.value?.records ?? []).map((r) => {
        const d = describeDecoded(r);
        if (r.kind === 'beacon') {
            const a = store.automations.find((x) => x.id === r.fields.id);
            d.value = a ? a.name : 'From another phone';
        }
        if (r.kind === 'chore') {
            const c = store.chores.find((x) => x.id === r.fields.id);
            d.value = c ? c.name : 'From another phone';
        }
        return d;
    })
);
const canEdit = computed(() => (read.value?.records ?? []).some((r) => editable(r)));
const used = computed(() =>
    read.value && read.value.size ? Math.min(1, (read.value.used ?? 0) / read.value.size) : null
);
const memory = computed(() => {
    const t = read.value;
    if (!t || t.size === null) return 'No NDEF memory';
    return `${t.used ?? 0} of ${t.size} bytes`;
});
const state = computed(() => {
    const t = read.value;
    if (!t) return '';
    if (!t.writable) return 'Read-only';
    return t.protected ? 'Writable with its password' : 'Writable';
});
const passwordNote = computed(() => {
    const p = read.value?.password;
    if (p === 'no') return 'Not supported on this tag.';
    if (read.value?.protected) return 'On. Writing needs it.';
    return p === 'yes' ? 'Off.' : 'Scan the tag to know.';
});

/** Runs `op` on this very tag; the tag read back replaces what the page shows. */
async function onThisTag(op: ScanOp, title: string, done: string) {
    busy.value = true;
    try {
        const t = await holdTag({ ...op, uid: uid.value }, title, 'Hold this tag to the back of your phone.');
        if (!t) return false;
        reads[t.uid] = t;
        toast(done);
        return true;
    } finally {
        busy.value = false;
    }
}

const scanAgain = () => onThisTag({ op: 'read' }, 'Scan this tag', 'Read.');

function editAndWrite() {
    draft.records = (read.value?.records ?? []).map(editable).filter((r): r is RecordSpec => r !== null);
    void router.push('/write');
}

async function copy() {
    let source = read.value;
    if (!source) {
        if (!(await scanAgain())) return;
        source = read.value;
    }
    if (!source?.raw) return toast('Nothing on this tag to copy.', true);
    busy.value = true;
    try {
        const t = await holdTag(
            { op: 'writeRaw', raw: source.raw, notUid: uid.value },
            'Copy to another tag',
            'Now hold the new tag.'
        );
        if (!t) return;
        reads[t.uid] = t;
        toast('Copied.');
    } finally {
        busy.value = false;
    }
}

async function erase() {
    if (!(await confirmDelete({ title: 'Erase this tag?' }, 'Everything on it is removed.', 'Erase'))) return;
    await onThisTag({ op: 'erase' }, 'Erase', 'Erased.');
}

async function makeReadOnly() {
    const ok = await confirmDelete(
        { title: 'Make this tag read-only?' },
        "It can never be written, erased or changed again, by anyone. This can't be undone.",
        'Make read-only'
    );
    if (ok) await onThisTag({ op: 'lock' }, 'Make read-only', 'Read-only now.');
}

async function onPassword(password: string) {
    if (read.value?.protected) await onThisTag({ op: 'removePassword', password }, 'Remove the password', 'Removed.');
    else await onThisTag({ op: 'setPassword', password }, 'Set a password', 'Password set.');
}

async function forget() {
    if (!saved.value) return;
    const ok = await confirmAction(`Remove ${saved.value.name}?`, 'The tag keeps what is written on it.', 'Remove');
    if (!ok) return;
    await removeTag(uid.value);
    toast('Removed.');
    void router.push('/');
}
</script>

<template>
    <div class="page">
        <div class="page-title">
            <button v-tip="'Back'" type="button" class="icon-btn back st" aria-label="Back" @click="router.push('/')">
                <Icon name="back" />
            </button>
            <div class="titles">
                <h1 class="ellipsis">{{ saved?.name || 'New tag' }}</h1>
                <span class="muted">{{
                    saved ? [saved.place, ago(saved.lastScanned)].filter(Boolean).join(' · ') : read?.type
                }}</span>
            </div>
            <div class="acts">
                <button
                    v-if="saved"
                    v-tip="'Edit'"
                    type="button"
                    class="icon-btn st"
                    aria-label="Edit"
                    @click="editing = true"
                >
                    <Icon name="edit" />
                </button>
                <button v-else type="button" class="btn btn-filled st" @click="editing = true">
                    <Icon name="plus" :size="18" /> Save
                </button>
            </div>
        </div>

        <NfcNotice />

        <div class="cols">
            <div class="col">
                <section class="card">
                    <div class="card-head">
                        <Icon name="bolt" />
                        <h2>What this tag does</h2>
                    </div>
                    <div class="body">
                        <div class="glide">
                            <div v-if="chosen" class="what">
                                <IconChip :name="chosen.icon" tone="primary" />
                                <div class="grow">
                                    <div>{{ chosen.name }}</div>
                                    <div class="muted small">{{ KIND[chosen.kind] }} · not written yet</div>
                                </div>
                            </div>
                            <div v-else-if="link" class="what">
                                <IconChip :name="link.icon" />
                                <div class="grow">
                                    <div>{{ link.name }}</div>
                                    <div class="muted small">{{ KIND[link.kind] }}</div>
                                </div>
                            </div>
                            <p v-else class="muted line">{{ blankLine }}</p>
                        </div>
                        <p v-if="readOnly && !link" class="muted small line">This tag is read-only.</p>
                        <div class="foot">
                            <template v-if="chosen">
                                <button
                                    type="button"
                                    class="btn btn-filled st"
                                    :disabled="busy || readOnly"
                                    @click="writeChoice"
                                >
                                    <Icon name="contactless" :size="18" /> Write to this tag
                                </button>
                                <button type="button" class="btn btn-text st" @click="choice = null">Cancel</button>
                            </template>
                            <template v-else-if="link">
                                <button v-if="!link.unknown" type="button" class="btn btn-tonal st" @click="editLink">
                                    <Icon name="edit" :size="18" /> Edit
                                </button>
                                <button
                                    v-if="!readOnly"
                                    type="button"
                                    class="btn btn-text st"
                                    :disabled="busy"
                                    @click="picking = true"
                                >
                                    Change
                                </button>
                            </template>
                            <button
                                v-else-if="!readOnly"
                                type="button"
                                class="btn btn-filled st"
                                :disabled="busy"
                                @click="picking = true"
                            >
                                <Icon name="bolt" :size="18" /> Choose
                            </button>
                        </div>
                    </div>
                </section>

                <section class="card">
                    <div class="card-head">
                        <Icon :name="saved ? tagIcon(saved.icon) : 'nfc'" />
                        <h2>On the tag</h2>
                        <button
                            v-if="read"
                            v-tip="'Scan again'"
                            type="button"
                            class="icon-btn st end"
                            aria-label="Scan again"
                            :disabled="busy"
                            @click="scanAgain"
                        >
                            <Icon name="reset" />
                        </button>
                    </div>
                    <div class="body">
                        <div class="glide">
                            <div v-if="!read" class="empty-line">
                                <p class="muted">Scan it to see what's on it.</p>
                                <button type="button" class="btn btn-tonal st" :disabled="busy" @click="scanAgain">
                                    <Icon name="contactless" :size="18" /> Scan
                                </button>
                            </div>
                            <div v-else-if="!records.length" class="empty-line">
                                <p class="muted">Nothing written yet.</p>
                            </div>
                            <div v-else>
                                <div v-for="(r, i) in records" :key="i" class="row">
                                    <Icon :name="r.icon" :size="20" class="muted" />
                                    <div class="grow">
                                        <div>{{ r.title }}</div>
                                        <div class="muted small value">{{ r.value }}</div>
                                    </div>
                                </div>
                            </div>
                        </div>
                        <div v-if="read && read.writable && canEdit" class="foot">
                            <button type="button" class="btn btn-tonal st" @click="editAndWrite">
                                <Icon name="write" :size="18" /> Edit and write
                            </button>
                        </div>
                    </div>
                </section>

                <section v-if="read" class="card">
                    <div class="card-head">
                        <Icon name="memory" />
                        <h2>Chip</h2>
                    </div>
                    <div class="row">
                        <div class="grow">
                            <div>{{ read.type || 'Unknown chip' }}</div>
                            <div class="muted small">{{ read.techs.join(', ') }}</div>
                        </div>
                    </div>
                    <div class="row">
                        <div class="grow">
                            <div>Serial number</div>
                            <div class="muted small mono">{{ read.uid }}</div>
                        </div>
                    </div>
                    <div class="row">
                        <div class="grow mem">
                            <div>
                                <div>Memory</div>
                                <div class="muted small">{{ memory }}</div>
                            </div>
                            <ProgressBar v-if="used !== null" :value="used" label="Memory used" />
                        </div>
                    </div>
                    <div class="row">
                        <Icon :name="read.writable ? 'lockOpen' : 'lock'" :size="20" class="muted" />
                        <div class="grow">{{ state }}</div>
                    </div>
                </section>
            </div>

            <div class="col">
                <section class="card">
                    <div class="card-head">
                        <Icon name="tune" />
                        <h2>Tools</h2>
                    </div>
                    <div class="body">
                        <div class="linked tools">
                            <button type="button" class="tool st" :disabled="busy" @click="copy">
                                <Icon name="copy" :size="20" />
                                <span class="grow"><span>Copy to another tag</span></span>
                            </button>
                            <button
                                type="button"
                                class="tool st"
                                :disabled="busy || (read && !read.writable)"
                                @click="erase"
                            >
                                <Icon name="erase" :size="20" />
                                <span class="grow"><span>Erase</span></span>
                            </button>
                            <button
                                type="button"
                                class="tool st"
                                :disabled="busy || read?.password === 'no' || (read && !read.writable)"
                                @click="pwOpen = true"
                            >
                                <Icon name="password" :size="20" />
                                <span class="grow">
                                    <span>Password</span>
                                    <span class="muted small">{{ passwordNote }}</span>
                                </span>
                            </button>
                            <button
                                type="button"
                                class="tool danger st"
                                :disabled="busy || (read && !read.canLock)"
                                @click="makeReadOnly"
                            >
                                <Icon name="lock" :size="20" />
                                <span class="grow">
                                    <span>Make read-only</span>
                                    <span class="small">For good: it can't be undone.</span>
                                </span>
                            </button>
                        </div>
                        <button v-if="saved" type="button" class="btn btn-text forget st" @click="forget">
                            <Icon name="remove" :size="18" /> Remove from Tags
                        </button>
                    </div>
                </section>
            </div>
        </div>

        <SaveTagDialog v-model="editing" :tag="entry" :is-new="!saved" />
        <LinkPicker v-model="picking" @pick="(t) => (choice = t)" @create="createAutomation" />
        <PasswordDialog v-model="pwOpen" :remove="Boolean(read?.protected)" @done="onPassword" />
    </div>
</template>

<style scoped>
.cols {
    display: flex;
    gap: 16px;
    align-items: flex-start;
}
.col {
    flex: 1 1 0;
    min-width: 0;
    display: flex;
    flex-direction: column;
    gap: 16px;
}
@media (max-width: 900px) {
    .cols {
        flex-direction: column;
        align-items: stretch;
    }
}
.empty-line {
    display: flex;
    align-items: center;
    gap: 14px;
    flex-wrap: wrap;
    padding: 4px 6px 8px;
}
.empty-line p {
    margin: 0;
    flex: 1 1 160px;
}
.value {
    overflow-wrap: anywhere;
}
.what {
    display: flex;
    align-items: center;
    gap: 14px;
}
.line {
    margin: 0;
}
.mono {
    font-family: var(--mono);
}
.body {
    display: flex;
    flex-direction: column;
    gap: 12px;
}
.mem {
    display: flex;
    flex-direction: column;
    gap: 8px;
}
.foot {
    display: flex;
    gap: 8px;
    flex-wrap: wrap;
}
.tool {
    display: flex;
    align-items: center;
    gap: 14px;
    min-height: 56px;
    padding: 8px 16px;
    border: none;
    background: var(--sch);
    color: var(--on-surface);
    font: inherit;
    text-align: left;
    cursor: pointer;
    position: relative;
}
.tool .grow {
    display: flex;
    flex-direction: column;
}
.tool:disabled {
    opacity: 0.38;
    cursor: default;
}
.tool.danger {
    color: var(--error);
}
@media (hover: hover) {
    .tool:not(:disabled):hover {
        background: color-mix(in srgb, var(--on-surface) 8%, var(--sch));
    }
}
/* A trailing icon button: its icon on the card's edge, the head no taller than with a title alone */
.end {
    margin: -6px -8px -6px 0;
}
.forget {
    align-self: flex-start;
}
</style>
