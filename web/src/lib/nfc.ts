// The bridge to Beacon's native plugin (android/…/BeaconNfcPlugin.kt). In a browser (development,
// screenshots) the fake in nfcFake.ts stands in, so every page can be shown without a phone.
import { registerPlugin, type PluginListenerHandle } from '@capacitor/core';
import type { DecodedRecord, RecordSpec } from './records';
import type { Automation } from './actions';

export interface NfcState {
    /** The phone has NFC */
    supported: boolean;
    /** NFC is on */
    enabled: boolean;
}

export interface TagInfo {
    /** "04:A2:3B:…" */
    uid: string;
    /** Android's technologies, short ("NfcA", "Ndef", "MifareUltralight") */
    techs: string[];
    /** The chip as far as it can be told ("NTAG215", "MIFARE Classic 1K", "NFC Forum Type 2") */
    type: string;
    /** Bytes for NDEF data, null when the tag has no NDEF */
    size: number | null;
    /** Bytes the current message takes */
    used: number | null;
    ndef: boolean;
    writable: boolean;
    /** Can be made read-only for good */
    canLock: boolean;
    /** Has no NDEF yet but can be formatted */
    formatable: boolean;
    /** Supports a password (NTAG21x PWD_AUTH): 'yes', 'no' or 'unknown' */
    password: 'yes' | 'no' | 'unknown';
    /** A password protects writing (or reading) */
    protected: boolean;
    records: DecodedRecord[];
    /** The whole NDEF message in hex, to copy it to another tag as it is */
    raw: string;
}

/** `uid`: only this tag (another one is refused); `notUid`: any tag but this one (a copy's target). */
interface Target {
    uid?: string;
    notUid?: string;
}

export type ScanOp = Target &
    (
        | { op: 'read' }
        | { op: 'write'; records: RecordSpec[]; password?: string }
        | { op: 'writeRaw'; raw: string; password?: string }
        | { op: 'erase'; password?: string }
        | { op: 'lock' }
        | { op: 'setPassword'; password: string }
        | { op: 'removePassword'; password: string }
    );

/** Why a scan failed: `code` for the app's logic, `message` written for people. */
export type ScanErrorCode =
    | 'cancelled'
    | 'no_nfc'
    | 'nfc_off'
    | 'lost'
    | 'unsupported'
    | 'read_only'
    | 'too_big'
    | 'auth'
    | 'wrong_tag'
    | 'io';

export interface InstalledApp {
    package: string;
    label: string;
}

/** What Android allows Beacon (the names of steps.ts `Need`, plus exact alarms) */
export interface Permissions {
    /** Do Not Disturb access (notification policy): DND and silent ring mode need it */
    dnd: boolean;
    writeSettings: boolean;
    notifications: boolean;
    location: boolean;
    bluetooth: boolean;
    localNetwork: boolean;
    callPhone: boolean;
    sendSms: boolean;
    /** Long waits and chores on time; without it Android may run them a few minutes late */
    exactAlarm: boolean;
    /** Installing APKs (the update in About): Android's "Install unknown apps" for Beacon */
    installApps: boolean;
    /** The ringing alarm over the lock screen (Android 14+ asks for it) */
    fullScreen: boolean;
    /** Show over other apps: the ringing alarm fills the screen even while the phone is in use */
    overlay: boolean;
}

export type PermissionName = keyof Permissions;

/** One step's outcome in the run log (written by the native engine) */
export interface StepResult {
    id: string;
    type: string;
    result: 'ok' | 'skipped' | 'failed';
    note?: string;
}

/** One run of an automation (Preferences RUNS_KEY, the last 50, newest first) */
export interface RunEntry {
    at: number;
    id: string;
    name: string;
    /** tag, try (Try it now), button (a notification's button), confirm, resume (after a long wait) */
    source: string;
    turn: number;
    ok: boolean;
    steps: StepResult[];
}

export interface BleDevice {
    address: string;
    name: string;
    rssi: number;
}

/** One of Shield's modes (docs/shield-intent.md, LIST_MODES) */
export interface ShieldMode {
    id: string;
    name: string;
    icon: string;
    /** Its switch */
    on: boolean;
    /** Blocking now (switch or schedule) */
    active: boolean;
}

export interface ShortcutApp {
    /** package/class of the app's shortcut maker */
    component: string;
    label: string;
}

export interface BeaconNfcPlugin {
    state(): Promise<NfcState>;
    openNfcSettings(): Promise<void>;
    /** Waits for a tag, does `op` on it, resolves with what the tag holds afterwards */
    scan(op: ScanOp): Promise<{ tag: TagInfo }>;
    /** Stops waiting: the pending scan rejects with 'cancelled' */
    cancel(): Promise<void>;
    apps(): Promise<{ apps: InstalledApp[] }>;
    permissions(): Promise<Permissions>;
    /** Opens the system page where Do Not Disturb access is given */
    requestDnd(): Promise<void>;
    /** Asks Android for one permission (a dialog, or its settings page) */
    request(o: { name: PermissionName }): Promise<Permissions>;
    /** Runs an automation now, as a tag would (Try it now): resolves with its run log entry */
    run(o: { automation: Automation; turn?: number }): Promise<{ run: RunEntry }>;
    /** Looks for light strips over Bluetooth for a few seconds (read only) */
    lightsScan(): Promise<{ devices: BleDevice[] }>;
    /** Chores changed: the native side re-arms its one alarm and refreshes notifications */
    syncChores(): Promise<void>;
    /** Marks a chore done now */
    choreDone(o: { id: string }): Promise<void>;
    /** Alarms changed: the native side arms its one alarm clock again */
    syncAlarms(): Promise<void>;
    /** The ringing alarm's native screen, in front (its tag only stops it there) */
    openAlarm(): Promise<void>;
    /** Android's alarm sound picker: '' = the phone's alarm sound; null uri when cancelled */
    pickRingtone(o: { uri: string }): Promise<{ uri: string | null; name?: string }>;
    /** Apps that offer shortcuts to pick from */
    shortcutApps(): Promise<{ apps: ShortcutApp[] }>;
    /** Opens an app's shortcut maker; null when cancelled or when the app keeps them for launchers */
    makeShortcut(o: { component: string }): Promise<{ shortcut: string | null; label: string }>;
    /** Shield, the sibling app: installed, and Beacon allowed to switch it (same signing key) */
    shieldStatus(): Promise<{ installed: boolean; linked: boolean }>;
    /** Shield's modes; `answered` false: Shield missing, older than 0.2.0, or not linked */
    shieldModes(): Promise<{ installed: boolean; answered: boolean; modes: ShieldMode[] }>;
    /** The page a notification opened Beacon at ("/chores"), once; null otherwise */
    pendingPath(): Promise<{ path: string | null }>;
    /** Saves a text file where the person chooses (system file picker) */
    saveFile(o: { name: string; text: string }): Promise<{ saved: boolean }>;
    /** Opens a text file the person picks */
    openFile(): Promise<{ text: string | null }>;
    /** Opens a page in the phone's browser */
    openUrl(o: { url: string }): Promise<void>;
    /** Downloads an APK and opens Android's installer */
    installApk(o: { url: string }): Promise<void>;
    /** While a scan waits: a tag that was the wrong one or moved away too early (the wait goes on) */
    addListener(event: 'scanNote', fn: (e: { message: string }) => void): Promise<PluginListenerHandle>;
}

export const BeaconNfc = registerPlugin<BeaconNfcPlugin>('BeaconNfc', {
    web: () => import('./nfcFake').then((m) => new m.FakeNfc()),
});

/** The code and message of a rejected bridge call. */
export function scanError(e: unknown): { code: ScanErrorCode; message: string } {
    const err = e as { code?: string; message?: string };
    const code = (err?.code ?? 'io') as ScanErrorCode;
    return { code, message: err?.message || 'Something went wrong. Try again.' };
}
