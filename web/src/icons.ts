// Beacon's own icon names, on top of the kit's (BASE_ICONS in @beedywool/kit/lib/icons.ts). Add a
// name here (one `name: 'ligature',` per line) and run `npm run icons` in web/.
import type { IconMap } from '@beedywool/kit';

export const ICONS = {
    // The app and its sections
    contactless: 'contactless',
    nfc: 'nfc',
    write: 'edit_note',
    // Records
    wifi: 'wifi',
    contact: 'contact_page',
    call: 'call',
    sms: 'sms',
    mail: 'mail',
    apps: 'apps',
    // Automation actions
    bluetooth: 'bluetooth',
    flashlight: 'flashlight_on',
    dnd: 'do_not_disturb_on',
    ringer: 'ring_volume',
    deepLink: 'send_to_mobile',
    // Tag tools
    erase: 'ink_eraser',
    password: 'password',
    memory: 'memory',
    place: 'location_on',
    backup: 'backup',
    restore: 'settings_backup_restore',
    // Tag icons in the library (lib/tagIcons.ts)
    bed: 'bed',
    kitchen: 'kitchen',
    door: 'door_front',
    car: 'directions_car',
    work: 'work',
    desk: 'desk',
    tv: 'tv',
    bathtub: 'bathtub',
    garage: 'garage_home',
    bike: 'pedal_bike',
    gym: 'fitness_center',
    coffee: 'coffee',
    plant: 'potted_plant',
    pets: 'pets',
    alarm: 'alarm',
    lightbulb: 'lightbulb',
    music: 'music_note',
    shopping: 'shopping_cart',
    medication: 'medication',
    luggage: 'luggage',
    laptop: 'laptop',
} as const satisfies IconMap;

declare module '@beedywool/kit/lib/icons' {
    // eslint-disable-next-line @typescript-eslint/no-empty-object-type
    interface IconRegistry extends Record<keyof typeof ICONS, true> {}
}
