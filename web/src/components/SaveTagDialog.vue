<script setup lang="ts">
// Keeping a tag in the library, or changing how it is kept: a name, a place, an icon.
import { ref, watch } from 'vue';
import M3Dialog from '@beedywool/kit/components/M3Dialog.vue';
import Icon from '@beedywool/kit/components/Icon.vue';
import { toast } from '@beedywool/kit/lib/ui';
import { TAG_ICONS, type SavedTag } from '@/lib/library';
import { putTag } from '@/lib/store';

const open = defineModel<boolean>({ required: true });
const props = defineProps<{ tag: SavedTag; isNew: boolean }>();

const name = ref('');
const place = ref('');
const icon = ref('nfc');
watch(
    open,
    (v) => {
        if (!v) return;
        name.value = props.tag.name;
        place.value = props.tag.place;
        icon.value = props.tag.icon || 'nfc';
    },
    { immediate: true }
);

async function save() {
    if (!name.value.trim()) return;
    // Read before saving: once kept, the tag is no longer new
    const done = props.isNew ? 'Saved.' : 'Changes saved.';
    await putTag({ ...props.tag, name: name.value.trim(), place: place.value.trim(), icon: icon.value });
    open.value = false;
    toast(done);
}
</script>

<template>
    <M3Dialog v-model="open" :title="isNew ? 'Save this tag' : 'Edit tag'">
        <form class="form" @submit.prevent="save">
            <label class="tf">
                <span class="lbl">Name</span>
                <input v-model="name" maxlength="60" placeholder="Front door" />
            </label>
            <label class="tf">
                <span class="lbl">Place</span>
                <input v-model="place" maxlength="60" placeholder="Hallway" />
            </label>
            <div class="sec-label"><Icon name="icon" :size="18" /> Icon</div>
            <div class="icons" role="radiogroup" aria-label="Icon">
                <button
                    v-for="n in TAG_ICONS"
                    :key="n"
                    v-tip="n"
                    type="button"
                    role="radio"
                    class="pick"
                    :class="{ on: icon === n }"
                    :aria-checked="icon === n"
                    :aria-label="n"
                    @click="icon = n"
                >
                    <Icon :name="n" :filled="icon === n" />
                </button>
            </div>
        </form>
        <template #actions>
            <button type="button" class="btn btn-text" @click="open = false">Cancel</button>
            <button type="button" class="btn btn-filled" :disabled="!name.trim()" @click="save">Save</button>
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
.icons {
    display: grid;
    grid-template-columns: repeat(auto-fill, minmax(44px, 1fr));
    gap: 6px;
}
.pick {
    display: grid;
    place-items: center;
    height: 44px;
    border: none;
    border-radius: 12px;
    background: var(--schh);
    color: var(--on-sv);
    cursor: pointer;
    transition:
        background 0.2s var(--ease),
        color 0.2s var(--ease),
        border-radius 0.2s var(--ease);
}
.pick.on {
    background: var(--secc);
    color: var(--on-secc);
    border-radius: 22px;
}
</style>
