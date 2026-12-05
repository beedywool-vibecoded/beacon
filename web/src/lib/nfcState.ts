// Whether the phone has NFC and whether it is on, read when a page opens and when Beacon comes back
// to the front (NFC may have been turned on in the meantime).
import { reactive } from 'vue';
import { BeaconNfc } from './nfc';

export const nfc = reactive({ known: false, supported: true, enabled: true });

export async function readNfcState() {
    try {
        const s = await BeaconNfc.state();
        Object.assign(nfc, s, { known: true });
    } catch {
        Object.assign(nfc, { known: true, supported: false, enabled: false });
    }
}

document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'visible') void readNfcState();
});
