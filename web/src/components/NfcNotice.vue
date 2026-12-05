<script setup lang="ts">
// One card when NFC can't be used: off (with Turn on, Android's NFC settings) or missing.
import Icon from '@beedywool/kit/components/Icon.vue';
import Collapse from '@beedywool/kit/components/Collapse.vue';
import { BeaconNfc } from '@/lib/nfc';
import { nfc } from '@/lib/nfcState';
</script>

<template>
    <Collapse>
        <section v-if="nfc.known && (!nfc.supported || !nfc.enabled)" class="card notice">
            <Icon name="nfc" />
            <div class="grow">
                <div>{{ nfc.supported ? 'NFC is off.' : 'This phone has no NFC.' }}</div>
                <div v-if="nfc.supported" class="muted small">Tags can't be read until it's on.</div>
            </div>
            <button v-if="nfc.supported" type="button" class="btn btn-filled st" @click="BeaconNfc.openNfcSettings()">
                Turn on
            </button>
        </section>
    </Collapse>
</template>

<style scoped>
.notice {
    display: flex;
    align-items: center;
    gap: 14px;
    flex-wrap: wrap;
    background: var(--tc);
    color: var(--on-tc);
}
.notice .muted {
    color: inherit;
    opacity: 0.8;
}
</style>
