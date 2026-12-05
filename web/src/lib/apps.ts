// The phone's launchable apps, asked once from the native side when a picker needs them.
import { ref } from 'vue';
import { BeaconNfc, type InstalledApp } from './nfc';

export const apps = ref<InstalledApp[] | null>(null);

export async function loadApps() {
    if (apps.value) return apps.value;
    try {
        apps.value = (await BeaconNfc.apps()).apps.sort((a, b) => a.label.localeCompare(b.label));
    } catch {
        apps.value = [];
    }
    return apps.value;
}
