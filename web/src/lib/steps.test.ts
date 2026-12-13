import { test } from 'node:test';
import assert from 'node:assert/strict';
import {
    CATEGORIES,
    STEP_ENTRIES,
    allSteps,
    cloneStep,
    conditionSentence,
    duration,
    entryOf,
    isGone,
    isLocalUrl,
    riskyOnCopiedTag,
    stepNeeds,
    newStep,
    stepProblem,
    stepSentence,
    type Step,
} from './steps.ts';

test('every entry makes a step with a sentence and a known category', () => {
    const cats = new Set(CATEGORIES.map((c) => c.id));
    const keys = new Set<string>();
    for (const e of STEP_ENTRIES) {
        assert.ok(cats.has(e.cat), e.key);
        assert.ok(!keys.has(e.key), `duplicate ${e.key}`);
        keys.add(e.key);
        const s = newStep(e);
        assert.match(s.id, /^[0-9a-f]{8}$/);
        assert.ok(stepSentence(s).length > 2, e.key);
        assert.equal(entryOf(s).type, e.type);
    }
});

test('steps read like sentences', () => {
    assert.equal(stepSentence({ ...newStep('dnd'), mode: 'on' }), 'Turn on Do Not Disturb');
    assert.equal(stepSentence({ ...newStep('wait'), seconds: 5 }), 'Wait 5 seconds');
    assert.equal(
        stepSentence({ ...newStep('lights'), mode: 'white', white: 10, level: 20 }),
        'Lights: warm white, 20\u00a0%'
    );
    assert.equal(stepSentence({ ...newStep('popup'), title: 'Good night' }), 'Show ‘Good night’');
    assert.equal(stepSentence({ ...newStep('alarm'), hour: 7, minute: 5 }), 'Set an alarm for 07:05');
    assert.equal(stepSentence({ ...newStep('set_var'), name: 'n', op: 'add', value: '2' }), 'Add 2 to n');
    assert.equal(stepSentence({ ...newStep('shield'), mode: 'pause', minutes: 5 }), 'Pause Shield for 5 minutes');
    const m = { ...newStep('shield'), mode: 'mode', modeId: 'm1', label: 'Work' };
    assert.equal(stepSentence(m), 'Turn the Shield mode ‘Work’ on');
    assert.equal(stepSentence({ ...m, state: 'off' }), 'Turn the Shield mode ‘Work’ off');
    assert.equal(stepSentence({ ...m, state: 'toggle' }), 'Switch the Shield mode ‘Work’ on or off');
    assert.equal(stepProblem({ ...newStep('shield'), mode: 'mode' }), 'Choose a Shield mode.');
    assert.equal(stepProblem(m), null);
    assert.equal(
        stepSentence({ ...newStep('lights'), mode: 'color', color: '#fe2222', level: 50 }),
        'Lights: red, 50\u00a0%'
    );
});

test('entries with presets are told apart', () => {
    assert.equal(entryOf({ ...newStep('lights'), mode: 'off' }).key, 'lights_off');
    assert.equal(entryOf({ ...newStep('panel'), panel: 'nfc' }).key, 'nfc');
    assert.equal(entryOf({ ...newStep('media'), mode: 'next' }).key, 'next');
});

test('durations', () => {
    assert.equal(duration(1), '1 second');
    assert.equal(duration(90), '1 min 30 s');
    assert.equal(duration(3600), '1 hour');
    assert.equal(duration(5400), '1 h 30 min');
});

test('problems: nested steps and conditions are checked', () => {
    assert.equal(stepProblem({ ...newStep('open_url'), url: 'spotify:track:1' }), null);
    assert.ok(stepProblem({ ...newStep('open_url'), url: 'x' }));
    assert.equal(stepProblem({ ...newStep('http'), url: 'ftp://x' }), 'Type the address (https://…).');
    const iff = { ...newStep('if'), then: [{ ...newStep('call'), number: '' }] };
    assert.equal(stepProblem(iff), 'Type a number.');
    assert.equal(stepProblem({ ...newStep('if'), conds: [{ type: 'time', from: '25:00', to: '07:00' }] }), 'Times look like 22:30.'); // prettier-ignore
    assert.equal(stepProblem({ ...newStep('set_var'), name: 'two words' }), 'Name it with letters, digits or _.');
    const withWhen = { ...newStep('toast'), text: 'hi', when: [{ type: 'days' as const, days: [] }] };
    assert.equal(stepProblem(withWhen), 'Choose at least one day.');
});

test('conditions in words', () => {
    assert.equal(conditionSentence({ type: 'days', days: [1, 2, 3, 4, 5] }), 'It is a weekday');
    assert.equal(conditionSentence({ type: 'charging', is: false }), 'Not charging');
    assert.equal(conditionSentence({ type: 'battery', op: 'below', level: 15 }), 'Battery below 15\u00a0%');
    assert.equal(conditionSentence({ type: 'var', name: 'n', op: '>', value: '3' }), 'n is above 3');
});

test('a clone with fresh ids changes every nested id', () => {
    const r = { ...newStep('repeat'), steps: [newStep('vibrate')] };
    const c = cloneStep(r, true);
    assert.notEqual(c.id, r.id);
    assert.notEqual(c.steps![0]!.id, r.steps![0]!.id);
    assert.equal(allSteps([r]).length, 2);
});

test('a step type Beacon no longer has (printing) reads as gone, with no problem', () => {
    const old = { id: 'p1', type: 'print_page', title: 'List' } as unknown as Step;
    assert.ok(isGone(old));
    assert.equal(stepSentence(old), 'This step isn’t available anymore');
    assert.equal(stepProblem(old), null);
    assert.ok(!isGone(newStep('toast')));
});

test('web requests to the home network need local network access', () => {
    for (const u of [
        'http://192.168.1.20/on',
        'http://10.0.0.5:8080',
        'https://172.20.1.1',
        'http://hub.local/x',
        'http://[fd00::1]/',
    ])
        assert.ok(isLocalUrl(u), u);
    for (const u of [
        'https://example.com',
        'https://fdroid.org',
        'http://172.32.0.1',
        'https://{host}/x',
        'ftp://10.0.0.1',
    ])
        assert.ok(!isLocalUrl(u), u);
    assert.deepEqual(stepNeeds([{ ...newStep('http'), url: 'http://192.168.1.9/' }]), ['localNetwork']);
    assert.deepEqual(stepNeeds([{ ...newStep('http'), url: 'https://example.com' }]), []);
});

test('steps a copied tag could run for a stranger', () => {
    const step = (type: Step['type'], more: Partial<Step> = {}) => ({ id: type, type, ...more }) as Step;
    assert.equal(riskyOnCopiedTag([step('flashlight'), step('call')]), false);
    assert.equal(riskyOnCopiedTag([step('call', { direct: true })]), true);
    assert.equal(riskyOnCopiedTag([step('sms', { direct: true })]), true);
    assert.equal(riskyOnCopiedTag([step('http')]), true);
    assert.equal(riskyOnCopiedTag([step('shield', { mode: 'on' })]), false);
    assert.equal(riskyOnCopiedTag([step('shield', { mode: 'off' })]), true);
    assert.equal(riskyOnCopiedTag([step('if', { then: [step('tasker')] })]), true);
});
