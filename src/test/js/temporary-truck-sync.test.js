const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

test('sync updates status while preserving permission-controlled company truck actions', () => {
    const source = fs.readFileSync(path.join(__dirname, '../../main/resources/static/js/temporary-truck-sync.js'), 'utf8');
    const script = source.slice(source.indexOf('        function updatePageRow'), source.indexOf('        async function deduct'));
    for (const allowed of [true, false]) {
        const buttons = [{ label: 'Edit', disabled: !allowed }, { label: 'Delete', disabled: !allowed }];
        const actions = {
            dataset: { preserveActions: 'true' }, children: buttons,
            replaceChildren(...children) { this.children = children; }
        };
        const status = { textContent: 'PENDING' };
        const row = { querySelector: selector => selector === '[data-sync-status]' ? status : actions };
        const context = { document: { querySelector: () => row }, element: () => ({ setAttribute() {} }) };
        vm.runInNewContext(script + '\nupdatePageRow(7);', context);
        assert.equal(status.textContent, 'DEDUCTED');
        assert.equal(actions.children, buttons);
        assert.equal(buttons[0].disabled, !allowed);
        assert.equal(buttons[1].disabled, !allowed);
    }
});
