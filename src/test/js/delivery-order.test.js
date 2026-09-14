const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const path = require('node:path');

// Exercise the production event handlers with the small DOM surface they use.
class Element {
    constructor() {
        this.listeners = {}; this.children = {}; this.ancestors = {}; this.dataset = {};
        this.hidden = false; this.files = []; this._value = ''; this.textContent = '';
        const classes = new Set();
        this.classList = { add: value => classes.add(value), remove: value => classes.delete(value), contains: value => classes.has(value) };
    }
    addEventListener(name, handler) { (this.listeners[name] ||= []).push(handler); }
    async dispatch(name, event = {}) {
        for (const handler of this.listeners[name] || []) await handler({ target: this, preventDefault() {}, ...event });
    }
    querySelector(selector) { return this.children[selector] || null; }
    querySelectorAll(selector) { return this.children[selector] || []; }
    closest(selector) { return this.ancestors[selector] || null; }
    set value(value) { this._value = value; if (this.isFile && !value) this.files = []; }
    get value() { return this._value; }
    setAttribute(name, value) { this[name] = value; }
    removeAttribute(name) { delete this[name]; }
    focus() { this.focused = true; }
    showModal() { this.open = true; }
    close() { this.open = false; this.dispatch('close'); }
}

function page() {
    const elements = new Map();
    const get = id => { if (!elements.has(id)) elements.set(id, new Element()); return elements.get(id); };
    const document = new Element(); document.getElementById = get; document.documentElement = new Element();
    document.children['meta[name="_csrf_header"]'] = { content: 'X-CSRF-TOKEN' };
    document.children['meta[name="_csrf"]'] = { content: 'csrf-token' };
    const modal = get('delivery-order-dialog'); modal.dataset.maxFileSize = '5242880';
    modal.children['.do-spinner'] = new Element();
    get('do-current-preview').children.img = new Element();
    const file = get('do-attachment'); file.isFile = true;
    const form = get('delivery-order-form');
    form.reset = () => { file.value = ''; get('do-number').value = ''; };
    form.reportValidity = () => !!get('do-number').value;
    const records = [7, 8].map(id => {
        const record = new Element(); const control = new Element(); const button = new Element(); const preview = new Element();
        control.dataset = { doEndpoint: '/company-trucks/user-record/report/' + id + '/delivery-order',
            doImage: '/report/' + id + '/image', doDownload: '/report/' + id + '/attachment',
            doNumber: 'DO-' + id, doFile: 'old.png', doHasImage: 'true', doTruck: 'TEST', doDate: 'Sep 14, 2026' };
        record.children = { '.do-record-control': control, '.do-record-number': new Element(), '.do-image-preview': preview,
            '.do-no-image': new Element(), '.do-record-file': new Element() };
        record.children['.do-record-number'].textContent = 'DO-' + id;
        control.ancestors['.do-record'] = record;
        control.children['.do-button-label'] = new Element();
        button.ancestors = { '[data-do-open]': button, '.do-record-control': control };
        preview.ancestors = { '[data-do-view]': preview, '.do-record': record };
        preview.dataset = { imageSrc: control.dataset.doImage, imageDownload: control.dataset.doDownload, imageName: 'old.png' };
        preview.children.img = new Element();
        return { record, control, button, preview };
    });
    document.children['.do-record-control'] = records.map(row => row.control);
    const requests = []; let result = { number: 'DO-NEW', attachmentName: 'new.png', imageAttachment: true }; let ok = true;
    vm.runInNewContext(fs.readFileSync(path.join(__dirname, '../../main/resources/static/js/delivery-order.js'), 'utf8'), {
        document, FormData: class {}, setTimeout() {}, clearTimeout() {},
        fetch: async (url, options) => { requests.push({ url, options }); return { ok, status: ok ? 200 : 400, json: async () => result }; }
    });
    document.dispatch('DOMContentLoaded');
    return { get, document, records, requests, click: target => document.dispatch('click', { target }),
        response(value, success = true) { result = value; ok = success; } };
}

test('opens an existing image and clears absent values for a new DO', async () => {
    const p = page(); await p.click(p.records[0].button);
    assert.equal(p.get('do-number').value, 'DO-7');
    assert.equal(p.get('do-current-preview').hidden, false);
    assert.equal(p.get('do-current-preview').querySelector('img').src, '/report/7/image');
    delete p.records[0].control.dataset.doNumber; delete p.records[0].control.dataset.doFile;
    p.records[0].control.dataset.doHasImage = 'false';
    await p.click(p.records[0].button);
    assert.equal(p.get('do-number').value, '');
    assert.equal(p.get('do-current-file').hidden, true);
    assert.equal(p.get('do-current-preview').querySelector('img').src, undefined);
});

test('rejects non-image extensions from both selection and drag/drop', async () => {
    const p = page(); const file = p.get('do-attachment');
    for (const name of ['document.pdf', 'script.svg', 'photo.png.html', 'png']) {
        file.files = [{ name, size: 100 }]; await file.dispatch('change');
        assert.equal(file.files.length, 0); assert.equal(p.get('do-error').hidden, false);
    }
    await p.get('do-upload-area').dispatch('drop', { dataTransfer: { files: [{ name: 'document.pdf', size: 100 }] } });
    assert.equal(file.files.length, 0);
    for (const name of ['photo.JPG', 'photo.jpeg', 'photo.png', 'photo.gif', 'photo.webp', 'photo.bmp']) {
        file.files = [{ name, size: 100 }]; await file.dispatch('change');
        assert.equal(file.files.length, 1); assert.equal(p.get('do-error').hidden, true);
    }
});

test('opens a full screen image, handles loading, and restores focus on close', async () => {
    const p = page(); await p.click(p.records[0].preview);
    assert.equal(p.get('delivery-order-viewer').open, true);
    assert.equal(p.document.documentElement.classList.contains('do-viewer-open'), true);
    assert.equal(p.get('do-viewer-number').textContent, 'DO-7');
    assert.equal(p.get('do-viewer-download').href, '/report/7/attachment');
    assert.equal(p.get('do-viewer-image').src, '/report/7/image');
    await p.get('do-viewer-image').dispatch('load');
    assert.equal(p.get('do-viewer-image').hidden, false);
    assert.equal(p.get('do-viewer-loading').hidden, true);
    await p.get('do-viewer-close').dispatch('click');
    assert.equal(p.get('delivery-order-viewer').open, false);
    assert.equal(p.document.documentElement.classList.contains('do-viewer-open'), false);
    assert.equal(p.records[0].preview.focused, true);
    assert.equal(p.get('do-viewer-image').src, undefined);
});

test('shows a recoverable error if the full screen image fails to load', async () => {
    const p = page(); await p.click(p.records[0].preview); await p.get('do-viewer-image').dispatch('error');
    assert.equal(p.get('do-viewer-loading').hidden, true);
    assert.equal(p.get('do-viewer-error').hidden, false);
    assert.equal(p.get('do-viewer-image').hidden, true);
});

test('saves with CSRF protection and refreshes only the matching DO and image columns', async () => {
    const p = page(); await p.click(p.records[0].button);
    await p.get('delivery-order-form').dispatch('submit');
    assert.equal(p.requests[0].options.headers['X-CSRF-TOKEN'], 'csrf-token');
    assert.equal(p.records[0].record.querySelector('.do-record-number').textContent, 'DO-NEW');
    assert.match(p.records[0].preview.querySelector('img').src, /^\/report\/7\/image\?v=\d+$/);
    assert.equal(p.records[0].preview.dataset.imageName, 'new.png');
    assert.equal(p.records[0].record.querySelector('.do-no-image').hidden, true);
    assert.equal(p.records[1].record.querySelector('.do-record-number').textContent, 'DO-8');
    assert.equal(p.get('delivery-order-dialog').open, false);
});

test('keeps the saved columns and modal intact after a server validation error', async () => {
    const p = page(); await p.click(p.records[0].button);
    p.response({ message: 'The file must be a valid image matching its extension' }, false);
    await p.get('delivery-order-form').dispatch('submit');
    assert.equal(p.records[0].record.querySelector('.do-record-number').textContent, 'DO-7');
    assert.equal(p.records[0].preview.dataset.imageName, 'old.png');
    assert.equal(p.get('delivery-order-dialog').open, true);
    assert.match(p.get('do-error').textContent, /valid image/);
});
