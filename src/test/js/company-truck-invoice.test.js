const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const path = require('node:path');

// Run the page's actual verification handlers against the DOM surface they use.
function page(fields) {
    const handlers = new Map();
    const requests = [];
    const alerts = [];
    const document = {};
    const window = { location: { href: '' } };
    let promptResult = 'Missing receipt';
    function element(attrs = {}) {
        return { attrs, props: {}, classes: new Set(), children: {}, ancestors: {}, value: '' };
    }
    function $(value) {
        if (value === document) return { on: (event, selector, handler) => handlers.set(event + ':' + selector, handler) };
        const elements = Array.isArray(value) ? value : value ? [value] : [];
        const first = elements[0];
        const query = {
            length: elements.length,
            each(fn) { elements.forEach(item => fn.call(item)); return query; },
            find(selector) { return $(first?.children[selector]); },
            closest(selector) { return $(first?.ancestors[selector]); },
            attr(key, value) {
                if (value === undefined) return first?.attrs[key];
                elements.forEach(item => item.attrs[key] = value); return query;
            },
            data(key) { return first?.attrs['data-' + key]; },
            prop(key, value) {
                if (value === undefined) return first?.props[key];
                elements.forEach(item => item.props[key] = value); return query;
            },
            val() { return first.value; },
            is() { return first.props.checked; },
            addClass(names) { elements.forEach(item => names.split(' ').forEach(name => item.classes.add(name))); return query; },
            removeClass(names) { elements.forEach(item => names.split(' ').forEach(name => item.classes.delete(name))); return query; },
            toggleClass(name, on) { return on ? query.addClass(name) : query.removeClass(name); },
            css(key, value) { elements.forEach(item => item[key] = value); return query; },
            text(value) { elements.forEach(item => item.text = value); return query; },
            html(value) { elements.forEach(item => item.html = value); return query; }
        };
        return query;
    }
    $.ajax = options => requests.push(options);
    const row = element();
    const section = element();
    section.ancestors['tr, .mobile-view-row'] = row;
    row.children['.invoice-verify-section'] = section;
    for (const selector of ['.invoice-progress-bar', '.invoice-action-counter', '.invoice-status-complete',
        '.invoice-status-pending', '.invoice-lock-msg', '.invoice-gated', '.mark-deducted-submit']) {
        row.children[selector] = element();
    }
    const button = row.children['.mark-deducted-submit'];
    button.attrs = { 'data-invoice-id': 12, 'data-deduction-url': '/company-trucks/status/update?id=1' };
    button.ancestors['tr, .mobile-view-row'] = row;
    button.props.disabled = true;
    const cards = fields.map(field => {
        const card = element({ 'data-field': field, 'data-verified': '', 'data-reason': '' });
        card.ancestors['.invoice-verify-section'] = section;
        for (const action of ['approve', 'reject']) {
            const check = element({ 'data-action': action });
            check.ancestors['.invoice-field-card'] = card;
            check.ancestors['.invoice-check-label'] = element();
            card.children['.invoice-verify-check[data-action="' + action + '"]'] = check;
        }
        card.children['.reject-label'] = element();
        return card;
    });
    section.children['.invoice-field-card'] = cards;
    const source = fs.readFileSync(path.join(__dirname, '../../main/resources/templates/company-trucks/trucks_for_users_mark.html'), 'utf8');
    const script = source.slice(source.indexOf('            function updateFieldCardVisual'), source.lastIndexOf('        })'));
    vm.runInNewContext(script, { $, document, window, alert: message => alerts.push(message), prompt: () => promptResult });
    function choose(index, action) {
        const check = cards[index].children['.invoice-verify-check[data-action="' + action + '"]'];
        check.props.checked = true;
        handlers.get('change:.invoice-verify-check').call(check);
    }
    function reason(value) {
        cards[0].attrs['data-reason-only'] = 'true';
        const input = element(); input.value = value; input.ancestors['.invoice-field-card'] = cards[0];
        handlers.get('input:.invoice-zero-reason').call(input);
    }
    return { cards, button, requests, alerts, window, choose, reason,
        prompt(value) { promptResult = value; },
        counter: () => row.children['.invoice-action-counter'].text,
        locked: () => row.children['.invoice-gated'].classes.has('hidden'),
        submit: () => handlers.get('click:.mark-deducted-submit').call(button) };
}

test('all-zero reason unlocks the next step and clearing it locks again', () => {
    const p = page(['other']);
    p.reason('  ');
    assert.equal(p.button.props.disabled, true);
    assert.equal(p.locked(), true);
    assert.equal(p.counter(), '0/1');
    p.reason('  No slips issued  ');
    assert.equal(p.button.props.disabled, false);
    assert.equal(p.locked(), false);
    assert.equal(p.counter(), '1/1');
    p.reason('');
    assert.equal(p.button.props.disabled, true);
    p.submit();
    assert.equal(p.requests.length, 0);
});

test('all-zero submission saves the reason only in Other Invoice before advancing', () => {
    const p = page(['other']); p.reason('No slips issued'); p.submit();
    assert.deepEqual(JSON.parse(p.requests[0].data), {
        invoiceId: 12, fields: [{ field: 'other', verified: false, reason: 'No slips issued' }]
    });
    p.requests[0].success({ success: true, allActioned: false });
    assert.equal(p.window.location.href, '');
    p.requests[0].success({ success: true, allActioned: true });
    assert.equal(p.window.location.href, '/company-trucks/status/update?id=1');
});

test('only the positive invoices need actions; rejection still requires a reason', () => {
    const p = page(['khb', 'receipt']);
    p.choose(0, 'approve');
    assert.equal(p.counter(), '1/2');
    assert.equal(p.button.props.disabled, true);
    p.prompt('  '); p.choose(1, 'reject');
    assert.equal(p.button.props.disabled, true);
    p.prompt('Missing receipt'); p.choose(1, 'reject');
    assert.equal(p.counter(), '2/2');
    assert.equal(p.locked(), false);
    assert.equal(p.button.props.disabled, false);
    p.submit();
    assert.deepEqual(JSON.parse(p.requests[0].data).fields, [
        { field: 'khb', verified: true, reason: null },
        { field: 'receipt', verified: false, reason: 'Missing receipt' }
    ]);
});
