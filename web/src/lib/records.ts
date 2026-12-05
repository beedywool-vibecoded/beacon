// What can be written on a tag: one entry per kind of NDEF record Beacon makes. The same shapes go to
// the native side (BeaconNfc.scan({ op: 'write', records })), which encodes them (android/…/nfc/
// Records.kt); the tag's records come back decoded with the same field names (DecodedRecord).
// No Vue here: node tests import it.
import type { IconName } from '@beedywool/kit/components/Icon.vue';

export type WifiAuth = 'WPA' | 'OPEN';

export type RecordSpec =
    | { type: 'url'; url: string }
    | { type: 'text'; text: string }
    | { type: 'wifi'; ssid: string; password: string; auth: WifiAuth }
    | { type: 'contact'; name: string; phone: string; email: string; org: string }
    | { type: 'phone'; number: string }
    | { type: 'sms'; number: string; body: string }
    | { type: 'email'; to: string; subject: string; body: string }
    | { type: 'app'; package: string; label?: string }
    | { type: 'beacon'; id: string; key: string }
    | { type: 'chore'; id: string; key: string };

export type RecordType = RecordSpec['type'];

/** What the native side read off a tag: a kind and its fields (all strings). */
export interface DecodedRecord {
    kind: RecordType | 'mime' | 'external' | 'empty' | 'unknown';
    fields: Record<string, string>;
}

export interface RecordKind {
    type: Exclude<RecordType, 'beacon' | 'chore'>;
    label: string;
    hint: string;
    icon: IconName;
}

/** The kinds offered on the Write page, in this order. */
export const RECORD_KINDS: RecordKind[] = [
    { type: 'url', label: 'Link', hint: 'Opens a web page', icon: 'link' },
    { type: 'wifi', label: 'Wi-Fi', hint: 'Joins a network', icon: 'wifi' },
    { type: 'text', label: 'Text', hint: 'Shows a note', icon: 'textFields' },
    { type: 'contact', label: 'Contact', hint: 'Adds a contact card', icon: 'contact' },
    { type: 'phone', label: 'Call', hint: 'Calls a number', icon: 'call' },
    { type: 'sms', label: 'Message', hint: 'Starts a text message', icon: 'sms' },
    { type: 'email', label: 'E-mail', hint: 'Starts an e-mail', icon: 'mail' },
    { type: 'app', label: 'Open an app', hint: 'Any app on the phone', icon: 'apps' },
];

export function kindOf(type: string): RecordKind | undefined {
    return RECORD_KINDS.find((k) => k.type === type);
}

export function emptyRecord(type: RecordKind['type']): RecordSpec {
    switch (type) {
        case 'url':
            return { type, url: '' };
        case 'text':
            return { type, text: '' };
        case 'wifi':
            return { type, ssid: '', password: '', auth: 'WPA' };
        case 'contact':
            return { type, name: '', phone: '', email: '', org: '' };
        case 'phone':
            return { type, number: '' };
        case 'sms':
            return { type, number: '', body: '' };
        case 'email':
            return { type, to: '', subject: '', body: '' };
        case 'app':
            return { type, package: '' };
    }
}

/** A bare address ("example.com") becomes https; anything with a scheme stays as typed. */
export function normalizeUrl(url: string): string {
    const u = url.trim();
    if (!u) return u;
    return /^[a-z][a-z0-9+.-]*:/i.test(u) ? u : `https://${u}`;
}

const PHONE = /^\+?[0-9 ().-]{3,}$/;
const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const PACKAGE = /^[a-zA-Z][a-zA-Z0-9_]*(\.[a-zA-Z][a-zA-Z0-9_]*)+$/;

/** What is wrong with a record, in the interface's words, or null when it can be written. */
export function recordProblem(r: RecordSpec): string | null {
    switch (r.type) {
        case 'url':
            if (!r.url.trim()) return 'Type a link.';
            try {
                new URL(normalizeUrl(r.url));
            } catch {
                return 'This link is not valid.';
            }
            return null;
        case 'text':
            return r.text.trim() ? null : 'Type some text.';
        case 'wifi':
            if (!r.ssid.trim()) return 'Type the network name.';
            if (r.auth === 'WPA' && r.password.length < 8) return 'The password needs 8 characters or more.';
            return null;
        case 'contact':
            if (!r.name.trim()) return 'Type a name.';
            if (r.phone && !PHONE.test(r.phone.trim())) return 'This phone number is not valid.';
            if (r.email && !EMAIL.test(r.email.trim())) return 'This e-mail address is not valid.';
            return null;
        case 'phone':
        case 'sms':
            return PHONE.test(r.number.trim()) ? null : 'Type a phone number.';
        case 'email':
            return EMAIL.test(r.to.trim()) ? null : 'Type an e-mail address.';
        case 'app':
            return PACKAGE.test(r.package.trim()) ? null : 'Choose an app.';
        case 'beacon':
            return r.id && r.key ? null : 'This automation is not saved.';
        case 'chore':
            return r.id && r.key ? null : 'This chore is not saved.';
    }
}

/** The record as it goes to the native side: trimmed, links completed. */
export function cleanRecord(r: RecordSpec): RecordSpec {
    switch (r.type) {
        case 'url':
            return { type: 'url', url: normalizeUrl(r.url) };
        case 'phone':
            return { type: 'phone', number: r.number.trim() };
        case 'sms':
            return { type: 'sms', number: r.number.trim(), body: r.body };
        case 'email':
            return { type: 'email', to: r.to.trim(), subject: r.subject, body: r.body };
        case 'wifi':
            return { type: 'wifi', ssid: r.ssid.trim(), password: r.auth === 'OPEN' ? '' : r.password, auth: r.auth };
        case 'contact':
            return {
                type: 'contact',
                name: r.name.trim(),
                phone: r.phone.trim(),
                email: r.email.trim(),
                org: r.org.trim(),
            };
        case 'app':
            return { type: 'app', package: r.package.trim() };
        default:
            return r;
    }
}

/** One line saying what a record does, for lists. */
export function recordSummary(r: RecordSpec): string {
    switch (r.type) {
        case 'url':
            return normalizeUrl(r.url);
        case 'text':
            return r.text;
        case 'wifi':
            return r.ssid;
        case 'contact':
            return r.name;
        case 'phone':
        case 'sms':
            return r.number;
        case 'email':
            return r.to;
        case 'app':
            return r.label || r.package;
        case 'beacon':
            return 'Beacon automation';
        case 'chore':
            return 'Beacon chore';
    }
}

/** How a record read off a tag is shown: an icon, a title and the value. */
export function describeDecoded(d: DecodedRecord): { icon: IconName; title: string; value: string } {
    const f = d.fields;
    switch (d.kind) {
        case 'url':
            return { icon: 'link', title: 'Link', value: f.url ?? '' };
        case 'text':
            return { icon: 'textFields', title: 'Text', value: f.text ?? '' };
        case 'wifi':
            return {
                icon: 'wifi',
                title: 'Wi-Fi',
                value: f.auth === 'OPEN' ? `${f.ssid ?? ''}, open` : (f.ssid ?? ''),
            };
        case 'contact':
            return { icon: 'contact', title: 'Contact', value: [f.name, f.phone, f.email].filter(Boolean).join(', ') };
        case 'phone':
            return { icon: 'call', title: 'Call', value: f.number ?? '' };
        case 'sms':
            return { icon: 'sms', title: 'Message', value: [f.number, f.body].filter(Boolean).join(': ') };
        case 'email':
            return { icon: 'mail', title: 'E-mail', value: [f.to, f.subject].filter(Boolean).join(': ') };
        case 'app':
            return { icon: 'apps', title: 'Opens an app', value: f.label || f.package || '' };
        case 'beacon':
            return { icon: 'bolt', title: 'Beacon automation', value: f.name || 'Runs on this phone' };
        case 'chore':
            return { icon: 'chores', title: 'Beacon chore', value: f.name || 'Marks a chore done' };
        case 'mime':
            return { icon: 'info', title: 'Data', value: f.mime ?? '' };
        case 'external':
            return { icon: 'info', title: 'App data', value: f.type ?? '' };
        case 'empty':
            return { icon: 'erase', title: 'Empty', value: 'Nothing written' };
        default:
            return { icon: 'info', title: 'Unknown record', value: f.type ?? '' };
    }
}

/** Turns a decoded record back into something the Write page can edit, when Beacon can make it. */
export function editable(d: DecodedRecord): RecordSpec | null {
    const f = d.fields;
    switch (d.kind) {
        case 'url':
            return { type: 'url', url: f.url ?? '' };
        case 'text':
            return { type: 'text', text: f.text ?? '' };
        case 'wifi':
            return {
                type: 'wifi',
                ssid: f.ssid ?? '',
                password: f.password ?? '',
                auth: f.auth === 'OPEN' ? 'OPEN' : 'WPA',
            };
        case 'contact':
            return {
                type: 'contact',
                name: f.name ?? '',
                phone: f.phone ?? '',
                email: f.email ?? '',
                org: f.org ?? '',
            };
        case 'phone':
            return { type: 'phone', number: f.number ?? '' };
        case 'sms':
            return { type: 'sms', number: f.number ?? '', body: f.body ?? '' };
        case 'email':
            return { type: 'email', to: f.to ?? '', subject: f.subject ?? '', body: f.body ?? '' };
        case 'app':
            return { type: 'app', package: f.package ?? '' };
        default:
            return null;
    }
}
