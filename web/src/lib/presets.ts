// Extension points for steps that come from elsewhere. lib/appStore.ts registers one source per
// app connected in Settings → Apps; with none, "Your apps" in "Add a step" says where to connect.
//
// 1. "Your apps" presets: the owner's servers (Lock, Parcel, Lights…) publish ready-made steps
//    (an HTTP call with its token, a page to open). A source registers with `registerPresetSource`;
//    its presets appear under Your apps; picking one adds a step `{ type: 'preset', preset: id }`
//    replaced by its ordinary steps at save time (the native engine never sees a
//    'preset': it only runs plain steps, see `expandPresets`).
// 2. Lights scenes: Lights keeps scenes on its server, per account (needs an API token). A scene
//    source registers with `registerSceneSource`; the Lights color editor then lists its scenes and
//    picking one copies the scene's look (color / white / effect, brightness) into the step.
import type { IconName } from '@beedywool/kit/components/Icon.vue';
import { randomHex, type Step } from './steps.ts';

export interface Preset {
    id: string;
    label: string;
    icon: IconName;
    /** The app it comes from ("Lock") */
    source: string;
    /** The plain steps it stands for (an HTTP request, an open link…), ids may be empty */
    steps: () => Promise<Step[]> | Step[];
}

export interface PresetSource {
    id: string;
    name: string;
    list: () => Promise<Preset[]>;
}

const sources: PresetSource[] = [];

/** Adds a source, or replaces the one with the same id (a connection changed). */
export function registerPresetSource(s: PresetSource) {
    const i = sources.findIndex((x) => x.id === s.id);
    if (i >= 0) sources[i] = s;
    else sources.push(s);
}

export function unregisterPresetSource(id: string) {
    const i = sources.findIndex((x) => x.id === id);
    if (i >= 0) sources.splice(i, 1);
}

export async function listPresets(): Promise<Preset[]> {
    const all = await Promise.all(sources.map((s) => s.list().catch(() => [] as Preset[])));
    return all.flat();
}

export const hasPresetSources = () => sources.length > 0;

/**
 * Replaces 'preset' steps by what they stand for (before saving), in nested lists too. A preset
 * picked in "Add a step" carries its steps already (`steps`, filled when picked), so saving needs
 * no network; one without them is looked up, and dropped when its app doesn't list it anymore.
 */
export async function expandPresets(list: Step[]): Promise<Step[]> {
    const nested = (s: Step) => s.steps?.length || s.then?.length || s.else?.length;
    if (!list.some((s) => s.type === 'preset' || nested(s))) return list;
    let presets: Preset[] | null = null;
    const out: Step[] = [];
    for (const s of list) {
        if (s.type !== 'preset') {
            if (!nested(s)) {
                out.push(s);
                continue;
            }
            const x = { ...s };
            if (s.steps) x.steps = await expandPresets(s.steps);
            if (s.then) x.then = await expandPresets(s.then);
            if (s.else) x.else = await expandPresets(s.else);
            out.push(x);
            continue;
        }
        let steps = s.steps;
        if (!steps?.length) {
            presets ??= await listPresets();
            const p = presets.find((x) => x.id === s.preset);
            steps = p ? await p.steps() : [];
        }
        for (const x of steps) out.push({ ...x, id: x.id || randomHex(4) });
    }
    return out;
}

/** A Lights scene's look, as Lights stores it (lights/web/src/types.ts `Scene.state`). */
export interface SceneLook {
    kind: 'color' | 'white' | 'effect' | 'music';
    color: string;
    brightness: number;
    white: number;
    effect: number;
    speed: number;
}

export interface SceneSource {
    name: string;
    list: () => Promise<{ id: string; name: string; icon: IconName; look: SceneLook }[]>;
}

let sceneSource: SceneSource | null = null;
export const registerSceneSource = (s: SceneSource | null) => (sceneSource = s);
export const scenes = () => sceneSource;

/** The fields of a lights step that show a scene's look. */
export function lookToStep(look: SceneLook): Partial<Step> {
    if (look.kind === 'white') return { mode: 'white', white: look.white, level: look.brightness };
    if (look.kind === 'effect')
        return { mode: 'effect', effect: look.effect, speed: look.speed, level: look.brightness };
    return { mode: 'color', color: look.color, level: look.brightness };
}
