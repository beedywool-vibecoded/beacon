// The app's own icon names, on top of the kit's (BASE_ICONS in @beedywool/kit/lib/icons.ts), typed
// everywhere `<Icon name>` is used. Add a name here (`name: 'material_symbols_ligature',`, one per
// line) and run `npm run icons`: it builds the font subset from both lists into src/assets/fonts.
// A kit name can be remapped here too (`home: 'cottage'`). The template uses only the kit's.
import type { IconMap } from '@beedywool/kit';

export const ICONS = {} as const satisfies IconMap;

declare module '@beedywool/kit/lib/icons' {
    // eslint-disable-next-line @typescript-eslint/no-empty-object-type
    interface IconRegistry extends Record<keyof typeof ICONS, true> {}
}
