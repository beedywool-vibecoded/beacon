// Extension points for steps that come from elsewhere, later. Nothing is registered yet: the "Your
// apps" category of "Add a step" shows an empty state, and no fake entries.
//
// 1. "Your apps" presets: the owner's servers (Lock, Frames, Lights…) will publish ready-made steps
//    (an HTTP call with its token, a page to open). A source registers with `registerPresetSource`;
//    its presets appear under Your apps; picking one adds a step `{ type: 'preset', preset: id }`
//    resolved by `resolvePreset` into ordinary steps at save time (the native engine never sees a
//    'preset': it only runs plain steps, see `expandPresets`).
// 2. Lights scenes: Lights keeps scenes on its server, per account (needs an API token). A scene
//    source registers with `registerSceneSource`; the Lights color editor then lists its scenes and
//    picking one copies the scene's look (color / white / effect, brightness) into the step.
import type { IconName } from '@beedywool/kit/components/Icon.vue';
import type { Step } from './steps.ts';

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

export function registerPresetSource(s: PresetSource) {
    if (!sources.some((x) => x.id === s.id)) sources.push(s);
}

export async function listPresets(): Promise<Preset[]> {
    const all = await Promise.all(sources.map((s) => s.list().catch(() => [] as Preset[])));
    return all.flat();
}

export const hasPresetSources = () => sources.length > 0;

/** Replaces 'preset' steps by what they stand for (before saving); unknown ones are dropped. */
export async function expandPresets(list: Step[]): Promise<Step[]> {
    if (!list.some((s) => s.type === 'preset')) return list;
    const presets = await listPresets();
    const out: Step[] = [];
    for (const s of list) {
        if (s.type !== 'preset') {
            out.push(s);
            continue;
        }
        const p = presets.find((x) => x.id === s.preset);
        if (p) out.push(...(await p.steps()));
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
export const registerSceneSource = (s: SceneSource) => (sceneSource = s);
export const scenes = () => sceneSource;

/** The fields of a lights step that show a scene's look. */
export function lookToStep(look: SceneLook): Partial<Step> {
    if (look.kind === 'white') return { mode: 'white', white: look.white, level: look.brightness };
    if (look.kind === 'effect')
        return { mode: 'effect', effect: look.effect, speed: look.speed, level: look.brightness };
    return { mode: 'color', color: look.color, level: look.brightness };
}
