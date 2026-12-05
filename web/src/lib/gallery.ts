// Ready-made automations: "New automation" starts from one of these (or Blank). Each works as is
// once saved; the person changes what they like. No Vue here: node tests import it.
import type { IconName } from '@beedywool/kit/components/Icon.vue';
import { newAutomation, type Automation } from './actions.ts';
import { newStep, type Step, type StepType } from './steps.ts';

export interface Template {
    id: string;
    name: string;
    icon: IconName;
    hint: string;
    /** One list per tap (several: they take turns) */
    turns: () => Step[][];
}

const s = (type: StepType, fields: Partial<Step> = {}): Step => ({ ...newStep(type), ...fields });

export const TEMPLATES: Template[] = [
    {
        id: 'bedtime',
        name: 'Bedtime',
        icon: 'bedtime',
        hint: 'Quiet phone, dim lights',
        turns: () => [
            [
                s('dnd', { mode: 'on' }),
                s('lights', { mode: 'white', white: 10, level: 20 }),
                s('volume', { stream: 'media', level: 20 }),
                s('wait', { seconds: 5 }),
                s('popup', { title: 'Good night', text: 'Alarm set for {time}.', seconds: 4 }),
            ],
        ],
    },
    {
        id: 'morning',
        name: 'Morning',
        icon: 'morning',
        hint: 'Sound back on, bright lights',
        turns: () => [
            [
                s('dnd', { mode: 'off' }),
                s('ringer', { mode: 'normal' }),
                s('lights', { mode: 'white', white: 60, level: 100 }),
                s('speak', { text: 'Good morning. It is {time}.' }),
            ],
        ],
    },
    {
        id: 'car',
        name: 'Car',
        icon: 'car',
        hint: 'Maps and music on the road',
        turns: () => [
            [
                s('volume', { stream: 'media', level: 70 }),
                s('open_app', { package: 'com.google.android.apps.maps', label: 'Maps' }),
                s('media', { mode: 'play' }),
            ],
        ],
    },
    {
        id: 'desk',
        name: 'Desk focus',
        icon: 'focus',
        hint: 'Silence and Shield, tap again to stop',
        turns: () => [
            [
                s('dnd', { mode: 'on' }),
                s('shield', { mode: 'on' }),
                s('lights', { mode: 'white', white: 70, level: 100 }),
                s('toast', { text: 'Focus on.' }),
            ],
            [s('dnd', { mode: 'off' }), s('shield', { mode: 'off' }), s('toast', { text: 'Focus off.' })],
        ],
    },
    {
        id: 'leave',
        name: 'Leave home',
        icon: 'leave',
        hint: 'Lights off, ring on',
        turns: () => [
            [
                s('lights', { mode: 'off' }),
                s('ringer', { mode: 'normal' }),
                s('media', { mode: 'pause' }),
                s('toast', { text: 'See you later.' }),
            ],
        ],
    },
    {
        id: 'arrive',
        name: 'Arrive home',
        icon: 'arrive',
        hint: 'Warm lights, Wi-Fi panel',
        turns: () => [
            [
                s('lights', { mode: 'color', color: '#ff8a3d', level: 70 }),
                s('panel', { panel: 'wifi' }),
                s('toast', { text: 'Welcome home.' }),
            ],
        ],
    },
    {
        id: 'gym',
        name: 'Gym',
        icon: 'gym',
        hint: 'Music up, 60 s rest timer',
        turns: () => [
            [
                s('volume', { stream: 'media', level: 80 }),
                s('media', { mode: 'play' }),
                s('timer', { seconds: 60, text: 'Rest' }),
            ],
        ],
    },
    {
        id: 'movie',
        name: 'Movie night',
        icon: 'movie',
        hint: 'Dim blue lights, quiet phone',
        turns: () => [
            [s('lights', { mode: 'color', color: '#2a3cff', level: 20 }), s('dnd', { mode: 'on' })],
            [s('lights', { mode: 'white', white: 40, level: 80 }), s('dnd', { mode: 'off' })],
        ],
    },
    {
        id: 'plants',
        name: 'Plant watering',
        icon: 'plant',
        hint: 'Count the waterings',
        turns: () => [
            [
                s('set_var', { name: 'waterings', op: 'add', value: '1' }),
                s('notify', { title: 'Plants watered', text: '{waterings} times, last {date} {time}.' }),
            ],
        ],
    },
    {
        id: 'party',
        name: 'Party',
        icon: 'party',
        hint: 'Lights cycle colors',
        turns: () => [
            [s('lights', { mode: 'on' }), s('lights', { mode: 'effect', effect: 8, speed: 75, level: 100 })],
            [s('lights', { mode: 'effect', effect: 21, speed: 60, level: 100 })],
            [s('lights', { mode: 'white', white: 40, level: 70 })],
        ],
    },
    {
        id: 'info',
        name: 'Info tag',
        icon: 'info',
        hint: 'Shows what the tag holds',
        turns: () => [[s('read_tag', { copy: true })]],
    },
    {
        id: 'flashlight',
        name: 'Flashlight',
        icon: 'flashlight',
        hint: 'On, then off',
        turns: () => [[s('flashlight', { mode: 'toggle' })]],
    },
];

/** A new automation from a template (or Blank with null). */
export function fromTemplate(t: Template | null): Automation {
    const a = newAutomation();
    if (!t) return a;
    return { ...a, name: t.name, icon: t.icon, turns: t.turns() };
}
