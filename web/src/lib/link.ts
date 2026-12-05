// What a tag does: the automation or chore written on it. Writing one is the same everywhere (the
// Automations and Chores menus, a tag's own page): one hold-the-tag step, then the library remembers
// the link, so the tag page and the Automations cards can say which tag runs what.
import type { IconName } from '@beedywool/kit/components/Icon.vue';
import { holdTag } from './scan';
import { findTag, putTag, reads, store } from './store';
import type { TagInfo } from './nfc';
import type { SavedTag } from './library';

export interface LinkTarget {
    kind: 'automation' | 'chore';
    id: string;
}

export interface LinkInfo extends LinkTarget {
    name: string;
    icon: IconName;
    /** Written by another phone (or deleted here): Beacon doesn't know it */
    unknown: boolean;
}

/** What a tag runs: from this session's read of it when there is one, else from the library. */
export function linkOf(uid: string): LinkInfo | null {
    const read = reads[uid];
    let target: LinkTarget | null = null;
    if (read) {
        const r = read.records.find((x) => x.kind === 'beacon' || x.kind === 'chore');
        if (r) target = { kind: r.kind === 'beacon' ? 'automation' : 'chore', id: r.fields.id ?? '' };
    } else {
        const t = findTag(uid);
        if (t?.automation) target = { kind: 'automation', id: t.automation };
        else if (t?.chore) target = { kind: 'chore', id: t.chore };
    }
    return target ? describe(target) : null;
}

export function describe(t: LinkTarget): LinkInfo {
    const found =
        t.kind === 'automation'
            ? store.automations.find((a) => a.id === t.id)
            : store.chores.find((c) => c.id === t.id);
    return {
        ...t,
        name: found?.name || (found ? 'No name' : 'From another phone'),
        icon: (found?.icon as IconName | undefined) ?? (t.kind === 'automation' ? 'bolt' : 'chores'),
        unknown: !found,
    };
}

/** A tag that was read and holds things other than Beacon's record (a link, text…): writing replaces them. */
export const holdsOther = (t: TagInfo | undefined) =>
    !!t && t.records.some((r) => r.kind !== 'beacon' && r.kind !== 'chore');

/** The library's names of the tags an automation or chore is on. */
export function tagsWith(t: LinkTarget): SavedTag[] {
    return store.tags.filter((x) => (t.kind === 'automation' ? x.automation : x.chore) === t.id);
}

/**
 * Writes an automation or chore on a tag (`uid`: only that tag; another one keeps the wait going with
 * the wrong-tag note). Resolves with the tag, or null when it didn't happen.
 */
export async function writeLink(t: LinkTarget, uid?: string): Promise<TagInfo | null> {
    const item =
        t.kind === 'automation'
            ? store.automations.find((a) => a.id === t.id)
            : store.chores.find((c) => c.id === t.id);
    if (!item) return null;
    const record =
        t.kind === 'automation'
            ? { type: 'beacon' as const, id: item.id, key: item.key }
            : { type: 'chore' as const, id: item.id, key: item.key };
    const tag = await holdTag(
        { op: 'write', records: [record], ...(uid ? { uid } : {}) },
        `Write ${item.name}`,
        uid ? 'Hold this tag to the back of your phone.' : undefined
    );
    if (!tag) return null;
    reads[tag.uid] = tag;
    const known = findTag(tag.uid);
    const link =
        t.kind === 'automation' ? { automation: item.id, chore: undefined } : { chore: item.id, automation: undefined };
    const next: SavedTag = known
        ? { ...known, ...link, lastScanned: Date.now(), type: tag.type }
        : {
              uid: tag.uid,
              name: item.name,
              place: '',
              icon: t.kind === 'chore' ? item.icon : 'nfc',
              type: tag.type,
              lastScanned: Date.now(),
              ...link,
          };
    if (!next.automation) delete next.automation;
    if (!next.chore) delete next.chore;
    await putTag(next);
    return tag;
}
