// "Your web apps": the web apps the person added in Settings → Apps (a name and an address), for the
// step that opens one at a page. None ship with Beacon (the repository is public): they live on the
// phone only, in Preferences (`beacon.webapps`), and in the backup file. No Vue here: node tests
// import it; lib/appStore.ts keeps them.

export const WEBAPPS_KEY = 'beacon.webapps';
/** The step's choice "Another address": the address is typed in the step itself */
export const OTHER = 'other';

export interface WebApp {
    id: string;
    name: string;
    url: string;
}

const str = (v: unknown) => (typeof v === 'string' ? v : '');

/** A saved or restored list, without the broken entries. */
export function readWebApps(v: unknown): WebApp[] {
    if (!Array.isArray(v)) return [];
    return v
        .filter((w): w is Record<string, unknown> => typeof w === 'object' && w !== null)
        .map((w) => ({ id: str(w.id), name: str(w.name).trim(), url: str(w.url).trim() }))
        .filter((w) => w.id && w.name && w.url);
}

/** The full link a step opens: the address (the web app's, or the step's own) plus the page. */
export function pwaLink(base: string, path: string | undefined): string {
    const b = base.replace(/\/+$/, '');
    const p = (path ?? '').trim();
    if (!p) return b;
    return p.startsWith('/') ? b + p : `${b}/${p}`;
}
