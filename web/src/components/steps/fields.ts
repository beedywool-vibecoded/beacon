// Which steps open an editor, and which one is big enough for the full-screen dialog.
import type { Step, StepType } from '@/lib/steps';

const NO_FIELDS: StepType[] = ['stop', 'read_tag'];
const BIG: StepType[] = [
    'if',
    'repeat',
    'http',
    'intent',
    'notify',
    'popup',
    'print_page',
    'print_file',
    'lights',
    'sms',
    'shortcut',
];

/** A step with nothing to choose is added straight away (Play, Next track, Stop here…). */
export function hasFields(s: Step): boolean {
    if (NO_FIELDS.includes(s.type)) return false;
    if (s.type === 'media' || s.type === 'panel') return false;
    if (s.type === 'lights' && (s.mode === 'on' || s.mode === 'off')) return false;
    if (s.type === 'shield' && s.mode !== 'pause') return false;
    return true;
}

export const isBig = (s: Step) => BIG.includes(s.type);
