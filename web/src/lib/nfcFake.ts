// The browser's stand-in for the native plugin: a pretend tag, so every page works in development
// and in the screenshots without a phone. It is never used in the Android app (the native plugin
// answers there). The screenshot script drives it through `window.beaconFake`: which tag is held,
// whether it touches by itself, and a failure to show.
import { WebPlugin } from '@capacitor/core';
import type { BeaconNfcPlugin, InstalledApp, NfcState, Permissions, ScanOp, TagInfo } from './nfc';
import type { DecodedRecord, RecordSpec } from './records';

interface FakeControl {
    state: NfcState;
    tag: TagInfo;
    /** Milliseconds before the pretend tag touches by itself; null: wait for tap() */
    auto: number | null;
    /** The next scan fails with this */
    fail: { code: string; message: string } | null;
    permissions: Permissions;
    tap(): void;
}

declare global {
    interface Window {
        beaconFake?: FakeControl;
    }
}

export function sampleTag(): TagInfo {
    return {
        uid: '04:A2:3B:91:C2:5E:80',
        techs: ['NfcA', 'MifareUltralight', 'Ndef'],
        type: 'NTAG215',
        size: 496,
        used: 27,
        ndef: true,
        writable: true,
        canLock: true,
        formatable: false,
        password: 'yes',
        protected: false,
        records: [{ kind: 'url', fields: { url: 'https://beedywool.com' } }],
        raw: 'd1011755046265656479776f6f6c2e636f6d',
    };
}

function decode(r: RecordSpec): DecodedRecord {
    const fields: Record<string, string> = {};
    for (const [k, v] of Object.entries(r)) if (k !== 'type' && typeof v === 'string') fields[k] = v;
    return { kind: r.type, fields };
}

const size = (records: DecodedRecord[]) => records.reduce((n, r) => n + 6 + Object.values(r.fields).join('').length, 0);

class CodedError extends Error {
    constructor(
        message: string,
        public code: string
    ) {
        super(message);
    }
}

export class FakeNfc extends WebPlugin implements BeaconNfcPlugin {
    private pending: { resolve: () => void; reject: (e: Error) => void } | null = null;
    private ctl: FakeControl;

    constructor() {
        super();
        const tap = () => {
            const p = this.pending;
            this.pending = null;
            p?.resolve();
        };
        this.ctl = window.beaconFake ?? {
            state: { supported: true, enabled: true },
            tag: sampleTag(),
            auto: 1500,
            fail: null,
            permissions: { dnd: false },
            tap,
        };
        this.ctl.tap = tap;
        window.beaconFake = this.ctl;
    }

    async state() {
        return { ...this.ctl.state };
    }
    async openNfcSettings() {
        this.ctl.state.enabled = true;
    }

    async scan(op: ScanOp): Promise<{ tag: TagInfo }> {
        if (!this.ctl.state.enabled) throw new CodedError('NFC is off.', 'nfc_off');
        await new Promise<void>((resolve, reject) => {
            this.pending = { resolve, reject };
            if (this.ctl.auto !== null) setTimeout(() => this.pending && this.ctl.tap(), this.ctl.auto);
        });
        const fail = this.ctl.fail;
        if (fail) {
            this.ctl.fail = null;
            throw new CodedError(fail.message, fail.code);
        }
        const tag = this.ctl.tag;
        if (op.uid && op.uid !== tag.uid) throw new CodedError('This is another tag.', 'wrong_tag');
        if (op.notUid && op.notUid === tag.uid) throw new CodedError('Hold the other tag.', 'wrong_tag');
        switch (op.op) {
            case 'write':
                if (!tag.writable) throw new CodedError('This tag is read-only.', 'read_only');
                tag.records = op.records.map(decode);
                tag.used = size(tag.records);
                break;
            case 'writeRaw':
                if (!tag.writable) throw new CodedError('This tag is read-only.', 'read_only');
                tag.raw = op.raw;
                break;
            case 'erase':
                tag.records = [];
                tag.used = 3;
                break;
            case 'lock':
                tag.writable = false;
                tag.canLock = false;
                break;
            case 'setPassword':
                if (tag.password !== 'yes') throw new CodedError('This tag has no password feature.', 'unsupported');
                tag.protected = true;
                break;
            case 'removePassword':
                tag.protected = false;
                break;
        }
        return { tag: JSON.parse(JSON.stringify(tag)) as TagInfo };
    }

    async cancel() {
        const p = this.pending;
        this.pending = null;
        p?.reject(new CodedError('Cancelled.', 'cancelled'));
    }

    async apps(): Promise<{ apps: InstalledApp[] }> {
        return {
            apps: [
                { package: 'com.android.chrome', label: 'Chrome' },
                { package: 'com.google.android.deskclock', label: 'Clock' },
                { package: 'com.google.android.apps.maps', label: 'Maps' },
                { package: 'com.spotify.music', label: 'Spotify' },
                { package: 'com.google.android.youtube', label: 'YouTube' },
            ],
        };
    }
    async permissions() {
        return { ...this.ctl.permissions };
    }
    async requestDnd() {
        this.ctl.permissions.dnd = true;
    }
    async run(o: { actions: { type: string }[] }) {
        return { done: o.actions.map((a) => a.type) };
    }
    async saveFile(o: { name: string; text: string }) {
        const a = document.createElement('a');
        a.href = URL.createObjectURL(new Blob([o.text], { type: 'application/json' }));
        a.download = o.name;
        a.click();
        URL.revokeObjectURL(a.href);
        return { saved: true };
    }
    async openFile(): Promise<{ text: string | null }> {
        return new Promise((resolve) => {
            const input = document.createElement('input');
            input.type = 'file';
            input.accept = 'application/json,.json';
            input.onchange = async () => resolve({ text: (await input.files?.[0]?.text()) ?? null });
            input.click();
        });
    }
    async openUrl(o: { url: string }) {
        window.open(o.url, '_blank', 'noopener');
    }
    async installApk(o: { url: string }) {
        window.open(o.url, '_blank', 'noopener');
    }
}
