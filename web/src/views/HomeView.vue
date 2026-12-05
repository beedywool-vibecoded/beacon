<script setup lang="ts">
// Example page, to replace with the app's own. It shows the patterns every page follows:
// page title with a short description after it, cards on the surface, a skeleton while loading
// (shaped like what comes), an empty state with the app's mark, rows that rise in, a confirmation
// before deleting, a snackbar after an action, and the saved copy offline.
import { computed, onMounted, ref } from 'vue';
import AppMark from '@beedywool/kit/components/AppMark.vue';
import Icon from '@beedywool/kit/components/Icon.vue';
import ShapeLoader from '@beedywool/kit/components/ShapeLoader.vue';
import SkeletonBlock from '@beedywool/kit/components/SkeletonBlock.vue';
import { api, del, patch, post, savedCopies } from '@beedywool/kit/lib/api';
import { confirmDelete } from '@beedywool/kit/lib/confirm';
import { ago } from '@beedywool/kit/lib/format';
import { toast, toastError } from '@beedywool/kit/lib/ui';
import type { Item } from '@/types';

const items = ref<Item[] | null>(null);
const title = ref('');
const adding = ref(false);
const left = computed(() => items.value?.filter((i) => !i.done).length ?? 0);
const savedAt = computed(() => savedCopies['/items']);

async function load() {
    try {
        items.value = (await api<{ items: Item[] }>('/items')).items;
    } catch (e) {
        items.value ??= [];
        toastError(e);
    }
}
onMounted(load);

async function add() {
    if (!title.value.trim() || adding.value) return;
    adding.value = true;
    try {
        items.value = (await post<{ items: Item[] }>('/items', { title: title.value })).items;
        title.value = '';
    } catch (e) {
        toastError(e);
    } finally {
        adding.value = false;
    }
}

async function toggle(i: Item) {
    try {
        items.value = (await patch<{ items: Item[] }>(`/items/${i.id}`, { done: !i.done })).items;
    } catch (e) {
        toastError(e);
    }
}

async function remove(i: Item) {
    if (!(await confirmDelete(`“${i.title}”`))) return;
    try {
        items.value = (await del<{ items: Item[] }>(`/items/${i.id}`)).items;
        toast('Item deleted');
    } catch (e) {
        toastError(e);
    }
}
</script>

<template>
    <div class="page">
        <div class="page-title">
            <h1>Home</h1>
            <span v-if="items?.length" class="muted">{{ left }} left of {{ items.length }}</span>
        </div>

        <p v-if="savedAt" class="saved small" role="status">
            <Icon name="offline" :size="18" /> Saved copy from {{ ago(savedAt) }}: changes need a connection.
        </p>

        <section class="card">
            <form class="add" @submit.prevent="add">
                <label class="field grow">
                    <Icon name="plus" />
                    <input
                        v-model="title"
                        maxlength="120"
                        placeholder="Add an item"
                        aria-label="New item"
                        enterkeyhint="done"
                    />
                </label>
                <button type="submit" class="btn btn-filled st" :disabled="!title.trim() || adding">
                    <ShapeLoader v-if="adding" small label="Adding" /><Icon v-else name="plus" :size="18" /> Add
                </button>
            </form>
        </section>

        <section v-if="items === null" class="card"><SkeletonBlock kind="rows" :count="4" /></section>
        <section v-else-if="items.length" class="card list">
            <TransitionGroup name="list">
                <div v-for="i in items" :key="i.id" class="row item rise-in" :class="{ done: i.done }">
                    <button
                        type="button"
                        class="tick st"
                        role="checkbox"
                        :aria-checked="i.done"
                        :aria-label="i.title"
                        @click="toggle(i)"
                    >
                        <Icon :name="i.done ? 'done' : 'check'" :filled="i.done" :size="20" />
                    </button>
                    <span class="grow">
                        <span class="ellipsis t">{{ i.title }}</span>
                        <span class="muted small">Added {{ ago(i.created) }}</span>
                    </span>
                    <button v-tip="'Delete'" type="button" class="icon-btn st" aria-label="Delete" @click="remove(i)">
                        <Icon name="remove" />
                    </button>
                </div>
            </TransitionGroup>
        </section>
        <section v-else class="card empty">
            <AppMark :size="72" />
            <h2>Nothing here yet</h2>
            <p class="muted">Add a first item above.</p>
        </section>
    </div>
</template>

<style scoped>
.add {
    display: flex;
    gap: 10px;
    align-items: center;
    flex-wrap: wrap;
}
.add .field {
    flex: 1 1 240px;
}
.saved {
    display: flex;
    align-items: center;
    gap: 8px;
    margin: 0;
    padding: 10px 14px;
    border-radius: 12px;
    background: var(--ec);
    color: var(--on-ec);
}
.list {
    padding: 8px 14px;
}
.item {
    flex-wrap: nowrap;
}
.item .grow {
    display: flex;
    flex-direction: column;
}
.t {
    transition: color 0.2s var(--ease);
}
.done .t {
    color: var(--on-sv);
    text-decoration: line-through;
}
.tick {
    width: 40px;
    height: 40px;
    border-radius: 20px;
    border: none;
    display: grid;
    place-items: center;
    flex: none;
    background: var(--sch);
    color: var(--on-sv);
    transition:
        background 0.2s var(--ease),
        color 0.2s var(--ease),
        border-radius 0.3s var(--ease);
}
.done .tick {
    border-radius: 12px;
    background: var(--primary);
    color: var(--on-primary);
}
.list-move {
    transition: transform 0.38s cubic-bezier(0.2, 0, 0, 1);
}
.list-leave-active {
    transition: opacity 0.2s var(--ease);
    position: absolute;
}
.list-leave-to {
    opacity: 0;
}
</style>
