'use strict';

const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const source = fs.readFileSync(path.join(__dirname, '../www/share.js'), 'utf8');

function bridge(native) {
    const api = {};
    vm.runInNewContext(source, {
        exports: api,
        URL,
        require(name) {
            assert.equal(name, 'cordova/exec');
            return native;
        }
    });
    return api.share;
}

function capture(calls) {
    return bridge((resolve, reject, service, action, args) => {
        assert.equal(service, 'DavatarShare');
        assert.equal(action, 'share');
        assert.equal(args.length, 1);
        calls.push(JSON.parse(JSON.stringify(args[0])));
        resolve({ status: 'opened' });
    });
}

test('text, URL, files and their combinations use the same native action', async () => {
    const calls = [];
    const share = capture(calls);
    const uri = 'file:///private/tmp/bill%20of%20sale.pdf';
    const url = 'https://example.com/bai-viet?x=1&sort=asc';
    await share({ text: ' tiếng Việt\n' });
    await share({ url });
    assert.deepEqual(await share({ text: 'PDF', url, files: [
        { uri, name: 'Hóa đơn.pdf', mimeType: 'Application/PDF' },
        { uri: 'content://media/external/images/7' }
    ] }), { status: 'opened' });
    assert.deepEqual(calls, [
        { text: ' tiếng Việt\n', files: [] },
        { url, files: [] },
        { text: 'PDF', url, files: [
            { uri, name: 'Hóa đơn.pdf', mimeType: 'application/pdf' },
            { uri: 'content://media/external/images/7' }
        ] }
    ]);
});

test('malformed options reject before opening the sheet', async () => {
    const calls = [];
    const share = capture(calls);
    for (const bad of [null, {}, [], { text: '   ' }, { text: 7 }, { files: [] },
        { url: 'https://' }, { url: 'javascript:alert(1)' }, { url: '/relative' },
        { files: 'file:///cache/a.png' }, { files: [null] }, { files: Array(1) }]) {
        await assert.rejects(share(bad), { code: 'INVALID_ARGUMENT' });
    }
    const uri = 'file:///cache/ok';
    for (const bad of [{ uri: 'https://example.com/a.pdf' }, { uri, name: '../x' },
        { uri, name: 'x\\y' }, { uri, name: '..' }, { uri, mimeType: 'image' }]) {
        await assert.rejects(share({ files: [{ uri }, bad] }), { code: 'INVALID_ARGUMENT', index: 1 });
    }
    assert.equal(calls.length, 0);
});

test('converts the button to viewport coordinates without passing DOM objects', async () => {
    const calls = [];
    const share = capture(calls);
    const view = { innerWidth: 1024, innerHeight: 768 };
    const anchor = { ownerDocument: { defaultView: view },
        getBoundingClientRect: () => ({ left: 150, top: 80, width: 28, height: 44 }) };
    await share({ text: 'A', anchor });
    view.visualViewport = { width: 512, height: 384, offsetLeft: 45, offsetTop: 25 };
    await share({ text: 'B', anchor });
    anchor.isConnected = false;
    await share({ text: 'C', anchor });
    assert.deepEqual(calls[0].anchor, { x: 150, y: 80, width: 28, height: 44, viewportWidth: 1024, viewportHeight: 768 });
    assert.deepEqual(calls[1].anchor, { x: 105, y: 55, width: 28, height: 44, viewportWidth: 512, viewportHeight: 384 });
    assert.equal(calls[2].anchor, undefined);
});

test('native failures preserve zero-based attachment index and allow another call', async () => {
    let count = 0;
    const share = bridge((resolve, reject) => {
        if (++count === 1) {
            reject({ code: 'FILE_UNREADABLE', message: 'Missing attachment', index: 0 });
            return;
        }
        resolve({ status: 'opened' });
        reject('late callback');
    });
    await assert.rejects(share({ text: 'A' }), { code: 'FILE_UNREADABLE', index: 0, message: 'Missing attachment' });
    assert.deepEqual(await share({ text: 'B' }), { status: 'opened' });
});

test('Cordova bridge failures reject as UNAVAILABLE', async () => {
    const thrown = bridge(() => { throw new Error('Missing bridge'); });
    const missing = bridge((resolve, reject) => reject('Class not found'));
    await assert.rejects(thrown({ text: 'Hi' }), { code: 'UNAVAILABLE', message: 'Missing bridge' });
    await assert.rejects(missing({ text: 'Hi' }), { code: 'UNAVAILABLE', message: 'Class not found' });
});
