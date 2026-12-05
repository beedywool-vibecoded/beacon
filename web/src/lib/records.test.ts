import { test } from 'node:test';
import assert from 'node:assert/strict';
import {
    RECORD_KINDS,
    cleanRecord,
    describeDecoded,
    editable,
    emptyRecord,
    normalizeUrl,
    recordProblem,
} from './records.ts';

test('every kind starts empty and is not writable yet', () => {
    for (const k of RECORD_KINDS) assert.ok(recordProblem(emptyRecord(k.type)), k.type);
});

test('links get https when typed bare', () => {
    assert.equal(normalizeUrl('example.com/a'), 'https://example.com/a');
    assert.equal(normalizeUrl('tel:+331'), 'tel:+331');
    assert.deepEqual(cleanRecord({ type: 'url', url: ' beedywool.com ' }), {
        type: 'url',
        url: 'https://beedywool.com',
    });
});

test('wifi needs 8 characters with a password, none when open', () => {
    assert.ok(recordProblem({ type: 'wifi', ssid: 'Home', password: 'short', auth: 'WPA' }));
    assert.equal(recordProblem({ type: 'wifi', ssid: 'Home', password: 'longenough', auth: 'WPA' }), null);
    assert.equal(recordProblem({ type: 'wifi', ssid: 'Cafe', password: '', auth: 'OPEN' }), null);
    assert.equal(cleanRecord({ type: 'wifi', ssid: 'Cafe', password: 'x', auth: 'OPEN' }).type, 'wifi');
});

test('phone, e-mail and app checks', () => {
    assert.equal(recordProblem({ type: 'phone', number: '+33 6 12 34 56 78' }), null);
    assert.ok(recordProblem({ type: 'phone', number: 'abc' }));
    assert.ok(recordProblem({ type: 'email', to: 'nobody', subject: '', body: '' }));
    assert.equal(recordProblem({ type: 'app', package: 'com.spotify.music' }), null);
    assert.ok(recordProblem({ type: 'app', package: 'spotify' }));
});

test('decoded records read back for display and editing', () => {
    const d = { kind: 'wifi' as const, fields: { ssid: 'Home', auth: 'WPA', password: 'secret12' } };
    assert.equal(describeDecoded(d).value, 'Home');
    assert.deepEqual(editable(d), { type: 'wifi', ssid: 'Home', password: 'secret12', auth: 'WPA' });
    assert.equal(editable({ kind: 'beacon', fields: { id: 'a' } }), null);
    assert.equal(describeDecoded({ kind: 'unknown', fields: { type: 'x' } }).title, 'Unknown record');
});
