const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

function revisionModal() {
    const fields = new Map();
    const handlers = new Map();
    const document = {};
    let response;
    function $(selector) {
        if (typeof selector === 'object' && selector !== document) return selector;
        if (!fields.has(selector)) fields.set(selector, { value: '', text: '', classes: new Set(['hidden']) });
        const field = fields.get(selector);
        const query = {
            val(value) {
                if (value === undefined) return field.value;
                field.value = value == null ? '' : String(value);
                return query;
            },
            text(value) { field.text = value; return query; },
            on(events, target, handler) {
                for (const event of events.split(' ')) {
                    handlers.set(event + ':' + (handler ? target : selector), handler || target);
                }
                return query;
            },
            addClass(name) { field.classes.add(name); return query; },
            removeClass(name) { field.classes.delete(name); return query; },
            trigger() { return query; }
        };
        return query;
    }
    $.getJSON = () => ({
        done(callback) { callback(response); return { fail() {} }; }
    });
    const source = fs.readFileSync(path.join(__dirname, '../../main/resources/templates/truck-revisions/index.html'), 'utf8');
    const script = source.slice(source.indexOf('            let originalRevision'), source.indexOf("            $('#pending-load').on"));
    vm.runInNewContext(script, {
        $, document,
        numberValue(selector) { const value = $(selector).val(); return value === '' ? null : Number(value); }
    });
    return {
        open(record) {
            response = record;
            handlers.get('click:.revise-record').call({ data: key => key === 'type' ? record.truckType : record.id });
        },
        changeDistance(value) {
            $('#total-km').val(value);
            handlers.get('input:#total-destination, #total-km')();
        },
        text: selector => fields.get(selector).text,
        visible: () => fields.get('#revision-modal').classes.has('flex')
    };
}

for (const truckType of ['BIG', 'SMALL']) {
    test(`${truckType}: opening Revise calculates fuel and distance edits update it`, () => {
        const modal = revisionModal();
        modal.open({ id: 1, truckType, totalDestination: 'Depot', totalKm: 100, average: 0.5, otherOils: '15' });
        assert.equal(modal.visible(), true);
        assert.equal(modal.text('#display-litre-quantity'), '50.00');
        assert.equal(modal.text('#display-total-fuel-filling'), '65.00');
        assert.equal(modal.text('#revision-change-status'), 'No changes yet.');
        modal.changeDistance(120.25);
        assert.equal(modal.text('#display-litre-quantity'), '60.13');
        assert.equal(modal.text('#display-total-fuel-filling'), '75.13');
        assert.equal(modal.text('#revision-change-status'), 'Changed: Total KM');
    });

    test(`${truckType}: reopening uses the selected record's signed Other Oils`, () => {
        const modal = revisionModal();
        for (const [otherOils, expected] of [['15', '65.00'], ['-10', '40.00'], ['0', '50.00'], ['', '50.00'], [null, '50.00']]) {
            modal.open({ id: 2, truckType, totalDestination: 'Depot', totalKm: 100, average: 0.5, otherOils });
            assert.equal(modal.text('#display-litre-quantity'), '50.00');
            assert.equal(modal.text('#display-total-fuel-filling'), expected);
        }
        modal.open({ id: 3, truckType, totalDestination: 'Depot', totalKm: 0, average: 0.5, otherOils: null });
        assert.equal(modal.text('#display-total-fuel-filling'), '0.00');
    });
}
