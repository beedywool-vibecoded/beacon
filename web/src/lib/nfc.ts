// The bridge to Beacon's native plugin (android/…/BeaconNfcPlugin.kt). In a browser (development,
// screenshots) the fake in nfcFake.ts stands in, so every page can be shown without a phone.
import { registerPlugin, type PluginListenerHandle } from '@capacitor/core';
import type { DecodedRecord, RecordSpec } from './records';
import type { Action } from './actions';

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
    'cancelled' | 'no_nfc' | 'nfc_off' | 'lost' | 'unsupported' | 'read_only' | 'too_big' | 'auth' | 'wrong_tag' | 'io';

export interface InstalledApp {
    package: string;
    label: string;
}

export interface Permissions {
    /** Do Not Disturb access (notification policy): DND and silent ring mode need it */
    dnd: boolean;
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
    /** Runs actions now, as a tag would (Try it) */
    run(o: { actions: Action[] }): Promise<{ done: string[] }>;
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
