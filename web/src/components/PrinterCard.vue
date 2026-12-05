<script setup lang="ts">
// Settings → Printer: where print steps send their pages (the Dell C1660w's address on the home
// network). Nothing is sent from here: a test would print a page.
import { ref, watch } from 'vue';
import Icon from '@beedywool/kit/components/Icon.vue';
import { toast } from '@beedywool/kit/lib/ui';
import { DEFAULT_PRINTER, setPrinter, store } from '@/lib/store';

const host = ref(store.printer.host);
watch(
    () => store.printer.host,
    (h) => (host.value = h)
);
const IP = /^(\d{1,3}\.){3}\d{1,3}$|^[a-z0-9.-]+$/i;
async function save() {
    const h = host.value.trim() || DEFAULT_PRINTER;
    if (!IP.test(h)) return toast('Type an address like 192.168.1.66.', true);
    await setPrinter({ host: h, port: 9100 });
    toast('Saved.');
}
</script>

<template>
    <section class="card">
        <div class="card-head">
            <Icon name="print" />
            <h2>Printer</h2>
        </div>
        <div class="setting">
            <div class="grow col">
                <label class="tf">
                    <span class="lbl">Dell C1660w address</span>
                    <input
                        v-model="host"
                        inputmode="decimal"
                        autocapitalize="off"
                        :placeholder="DEFAULT_PRINTER"
                        @change="save"
                    />
                </label>
                <span class="muted small">On the home Wi-Fi, port 9100.</span>
            </div>
        </div>
    </section>
</template>

<style scoped src="@beedywool/kit/components/settingRows.css"></style>
<style scoped>
.col {
    display: flex;
    flex-direction: column;
    gap: 6px;
}
</style>
