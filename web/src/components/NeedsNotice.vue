<script setup lang="ts">
// What Android still has to allow for some steps: one tertiary note with a row per need (what it is
// for in one line, and Allow). Folds away once everything is allowed.
import { computed, onMounted, onUnmounted, ref } from 'vue';
import Icon from '@beedywool/kit/components/Icon.vue';
import Collapse from '@beedywool/kit/components/Collapse.vue';
import { NEED_TEXT, type Need } from '@/lib/steps';
import { BeaconNfc, type Permissions } from '@/lib/nfc';
import { store } from '@/lib/store';

const props = defineProps<{ needs: Need[] }>();
const perms = ref<Permissions | null>(null);
async function read() {
    try {
        perms.value = await BeaconNfc.permissions();
    } catch {
        perms.value = null;
    }
}
const onVis = () => document.visibilityState === 'visible' && read();
onMounted(() => {
    void read();
    document.addEventListener('visibilitychange', onVis);
});
onUnmounted(() => document.removeEventListener('visibilitychange', onVis));

const missing = computed(() =>
    props.needs.filter((n) =>
        n === 'light' ? !store.light : perms.value ? !perms.value[n as keyof Permissions] : false
    )
);
async function allow(n: Need) {
    if (n === 'light') return void import('@/router').then((m) => m.router.push('/settings'));
    try {
        perms.value = await BeaconNfc.request({ name: n as keyof Permissions });
    } catch {
        void read();
    }
}
</script>

<template>
    <Collapse>
        <section v-if="missing.length" class="card notice">
            <div v-for="n in missing" :key="n" class="need">
                <Icon :name="NEED_TEXT[n].icon" :size="20" />
                <div class="grow">
                    <div>{{ NEED_TEXT[n].label }}</div>
                    <div class="small">{{ NEED_TEXT[n].hint }}</div>
                </div>
                <button type="button" class="btn btn-filled st" @click="allow(n)">
                    {{ n === 'light' ? 'Pick' : 'Allow' }}
                </button>
            </div>
        </section>
    </Collapse>
</template>

<style scoped>
.notice {
    display: flex;
    flex-direction: column;
    gap: 12px;
    background: var(--tc);
    color: var(--on-tc);
}
.need {
    display: flex;
    align-items: center;
    gap: 14px;
}
</style>
