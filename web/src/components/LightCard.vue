<script setup lang="ts">
// Settings → Light strip: the ELK-BLEDOM strip automations drive over Bluetooth. Picked once from
// a short scan (read only: nothing is sent to it here).
import { ref } from 'vue';
import Icon from '@beedywool/kit/components/Icon.vue';
import M3Dialog from '@beedywool/kit/components/M3Dialog.vue';
import ShapeLoader from '@beedywool/kit/components/ShapeLoader.vue';
import { toast } from '@beedywool/kit/lib/ui';
import { BeaconNfc, type BleDevice } from '@/lib/nfc';
import { setLight, store } from '@/lib/store';

const open = ref(false);
const scanning = ref(false);
const found = ref<BleDevice[]>([]);

async function scan() {
    open.value = true;
    scanning.value = true;
    found.value = [];
    try {
        const p = await BeaconNfc.permissions();
        if (!p.bluetooth && !(await BeaconNfc.request({ name: 'bluetooth' })).bluetooth) {
            open.value = false;
            return toast('Beacon needs Nearby devices to find the strip.', true);
        }
        found.value = (await BeaconNfc.lightsScan()).devices;
    } catch (e) {
        toast(e instanceof Error ? e.message : 'Bluetooth is off.', true);
        open.value = false;
    } finally {
        scanning.value = false;
    }
}
async function pick(d: BleDevice) {
    await setLight({ address: d.address, name: d.name });
    open.value = false;
    toast('Light strip saved.');
}
const signal = (rssi: number) => (rssi > -65 ? 'Close' : rssi > -80 ? 'Near' : 'Far');
</script>

<template>
    <section class="card">
        <div class="card-head">
            <Icon name="lightbulb" />
            <h2>Light strip</h2>
        </div>
        <div class="setting">
            <Icon name="bluetooth" :size="20" class="muted" />
            <div class="grow">
                <div>{{ store.light ? store.light.name || 'Light strip' : 'No strip yet' }}</div>
                <div class="muted small">
                    {{ store.light ? store.light.address : 'Lights steps need it. Stand near it to look.' }}
                </div>
            </div>
            <div class="acts">
                <button type="button" class="btn st" :class="store.light ? 'btn-tonal' : 'btn-filled'" @click="scan">
                    <Icon name="scanBle" :size="18" /> {{ store.light ? 'Change' : 'Find' }}
                </button>
                <button
                    v-if="store.light"
                    v-tip="'Forget'"
                    type="button"
                    class="icon-btn st"
                    aria-label="Forget"
                    @click="setLight(null)"
                >
                    <Icon name="close" />
                </button>
            </div>
        </div>
        <M3Dialog v-model="open" title="Find the strip">
            <div v-if="scanning" class="wait">
                <ShapeLoader contained />
                <span class="muted">Looking for strips nearby…</span>
            </div>
            <p v-else-if="!found.length" class="muted none">No strip found. Turn it on and try again.</p>
            <div v-else class="linked">
                <button v-for="d in found" :key="d.address" type="button" class="dev st" @click="pick(d)">
                    <Icon name="lightbulb" :size="20" />
                    <span class="grow txt">
                        <span>{{ d.name || 'Unnamed' }}</span>
                        <span class="muted small">{{ d.address }}</span>
                    </span>
                    <span class="muted small">{{ signal(d.rssi) }}</span>
                </button>
            </div>
            <template #actions>
                <button type="button" class="btn btn-text st" :disabled="scanning" @click="scan">Look again</button>
            </template>
        </M3Dialog>
    </section>
</template>

<style scoped src="@beedywool/kit/components/settingRows.css"></style>
<style scoped>
.wait {
    display: flex;
    flex-direction: column;
    align-items: center;
    gap: 12px;
    padding: 16px 0;
}
.none {
    margin: 0;
}
.dev {
    display: flex;
    align-items: center;
    gap: 14px;
    min-height: 60px;
    padding: 8px 16px;
    border: none;
    background: var(--sch);
    color: var(--on-surface);
    font: inherit;
    text-align: left;
    cursor: pointer;
}
.txt {
    display: flex;
    flex-direction: column;
}
</style>
