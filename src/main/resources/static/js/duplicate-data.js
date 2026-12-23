document.addEventListener('DOMContentLoaded', () => {
    const root = document.getElementById('duplicate-data');
    if (!root) return;
    const form = document.getElementById('dup-filters');
    const body = document.getElementById('dup-body');
    const state = document.getElementById('dup-state');
    const wrap = document.getElementById('dup-table-wrap');
    const panel = document.getElementById('dup-results');
    const pager = document.getElementById('dup-pagination');
    const notice = document.getElementById('dup-notice');
    const dialog = document.getElementById('dup-clear-dialog');
    const tabs = [...root.querySelectorAll('[role="tab"]')];
    const admin = root.dataset.admin === 'true';
    let mode = 1, page = 0, request, generation = 0, saving = false, selected, debounce;
    const descriptions = {
        1: 'Same record date + truck + full destination. Only groups with at least two matching records are shown.',
        2: 'Same record date + truck + first three route segments. For example, “ការ៉ាស់ថ្មី - KHB - KRG7” matches longer routes with that prefix.',
        3: 'Same truck + first three route segments across all dates. The date is not compared.',
        4: 'Same record date + same license plate, whatever the destination. Use it to find a truck recorded more than once on one day.'
    };
    const element = (tag, className, text) => {
        const el = document.createElement(tag); if (className) el.className = className;
        if (text !== undefined) el.textContent = text == null || text === '' ? '—' : text;
        return el;
    };
    const tag = (text, kind) => element('span', 'dup-tag' + (kind ? ' ' + kind : ''), text);
    const source = value => value === 'DUPLICATE_CHECKED' ? 'Duplicate checked' : value === 'FUEL_DEDUCTION' ? 'Fuel deduction' : '—';
    const fields = new Set(['fleet', 'licensePlate', 'query', 'startDate', 'endDate', 'status', 'checkStatus', 'clearStatus', 'size']);
    const initial = new URLSearchParams(location.search);
    for (const [key, value] of initial) if (fields.has(key) && form.elements.namedItem(key)) form.elements.namedItem(key).value = value;
    const calendars = typeof window.flatpickr === 'function'
        ? [...form.querySelectorAll('.dup-date')].map(input => window.flatpickr(input, {
            dateFormat: 'Y-m-d', altInput: true, altFormat: 'M d, Y', allowInput: true,
            disableMobile: true, defaultDate: input.value || null,
            onReady: (_dates, _text, instance) => instance.calendarContainer.classList.add('dup-calendar')
        })) : [];
    mode = [1, 2, 3, 4].includes(Number(initial.get('mode'))) ? Number(initial.get('mode')) : 1;
    page = Math.max(0, Number.parseInt(initial.get('page'), 10) || 0);
    function params() { const p = new URLSearchParams(new FormData(form)); p.set('mode', mode); p.set('page', page); return p; }
    function showNotice(text, error = false) { notice.hidden = false; notice.textContent = text; notice.classList.toggle('error', error); }
    function setTabs() {
        tabs.forEach(tab => { const active = Number(tab.dataset.mode) === mode; tab.setAttribute('aria-selected', String(active)); tab.tabIndex = active ? 0 : -1; });
        panel.setAttribute('aria-labelledby', 'dup-tab-' + mode);
        document.getElementById('dup-description').textContent = descriptions[mode];
    }
    async function readJson(response) {
        if (response.redirected) throw new Error('Your session may have expired. Reload the page and sign in.');
        let data; try { data = await response.json(); } catch (_) { throw new Error('Unexpected response. Reload the page and try again.'); }
        if (!response.ok) {
            const fallback = response.status === 403 ? 'You do not have permission for this action.' : response.status === 409 ? 'This duplicate group changed. Refresh the list; at least one uncleared record must remain.' : response.status === 400 ? 'Check the filters and date range, then try again.' : 'Unable to load or save records. Please try again.';
            throw new Error(data.message || data.detail || fallback);
        }
        return data;
    }
    function button(text, handler, className = '', icon = '') {
        const b = element('button', 'dup-button ' + className, text); b.type = 'button';
        if (icon) { const glyph = element('i', 'fas ' + icon); glyph.setAttribute('aria-hidden', 'true'); b.prepend(glyph); }
        b.addEventListener('click', handler); return b;
    }
    function shared(row, text, span, className = '') { const td = element('td', 'dup-shared ' + className, text); td.rowSpan = span; row.append(td); }
    function formatAuditTime(value) {
        if (!value) return '';
        const date = new Date(value);
        if (Number.isNaN(date.getTime())) return value;
        return new Intl.DateTimeFormat('en-US', {year: 'numeric', month: 'short', day: '2-digit',
            hour: '2-digit', minute: '2-digit', hour12: true}).format(date);
    }
    // The big truck report parses dates as "MMM dd, yyyy".
    function reportDate(value) {
        const [year, month, day] = String(value || '').split('-').map(Number);
        if (!year || !month || !day) return '';
        return new Intl.DateTimeFormat('en-US', {year: 'numeric', month: 'short', day: '2-digit', timeZone: 'UTC'}).format(new Date(Date.UTC(year, month - 1, day)));
    }
    function audit(cell, who, when) { if (who || when) cell.append(element('small', 'dup-meta', [who, formatAuditTime(when)].filter(Boolean).join(' · '))); }
    function render(data, small) {
        const reportPath = small ? '/company-small-trucks' : '/company-trucks';
        const fleetLabel = small ? 'Small Truck' : 'Big Truck';
        document.querySelector('#truck-record-details-dialog .truck-details-eyebrow').textContent = 'Company ' + fleetLabel + 's';
        body.replaceChildren();
        data.groups.forEach((group, index) => {
            group.records.forEach((record, position) => {
                const action = {id: record.id, small, mode};
                const tr = element('tr', position === 0 ? 'dup-group-start' : '');
                if (position === 0) shared(tr, `${page * data.size + index + 1} · ${group.records.length} records`, group.records.length);
                if (mode !== 3) { if (position === 0) shared(tr, group.date, group.records.length, 'dup-sticky-date'); }
                else tr.append(element('td', 'dup-sticky-date', record.date));
                if (position === 0) {
                    shared(tr, group.licensePlate, group.records.length, 'dup-sticky-truck');
                    shared(tr, mode === 4 ? 'Any route' : group.route, group.records.length, 'dup-route');
                }
                const destination = element('td', 'dup-full-route');
                destination.append(element('span', 'dup-record-id', `#${record.id} · ${record.status || '—'} · Deduction: ${record.deductionDate || '—'}`));
                const report = element('a', 'dup-report-link');
                report.href = reportPath + '?' + new URLSearchParams({startDate: mode === 4 ? reportDate(group.date) : '', endDate: mode === 4 ? reportDate(group.date) : '', query: mode === 4 ? '' : group.route, licensePlate: group.licensePlate || '', status: ''});
                report.target = '_blank'; report.rel = 'noopener noreferrer';
                report.setAttribute('aria-label', 'Open ' + fleetLabel + ' report for ' + (mode === 4 ? group.licensePlate + ' on ' + group.date : group.route) + ' in a new tab');
                const route = record.destination || '';
                if ((mode === 2 || mode === 3) && route.trim().startsWith(group.route)) {
                    const trimmed = route.trim(); report.append(element('mark', '', group.route), document.createTextNode(trimmed.slice(group.route.length)));
                } else report.append(document.createTextNode(route || '—'));
                destination.append(report);
                tr.append(destination, element('td', '', record.fuel == null ? '—' : `${new Intl.NumberFormat().format(record.fuel)} L`));
                const checked = element('td'); checked.append(tag(record.checkStatus === 'CHECKED' ? 'Checked' : 'Pending', record.checkStatus === 'CHECKED' ? 'done' : ''));
                audit(checked, record.checkedBy, record.checkedAt); tr.append(checked);
                const cleared = element('td'); cleared.append(tag(record.clearStatus === 'CLEARED' ? 'Cleared' : 'Pending', record.clearStatus === 'CLEARED' ? 'cleared' : ''));
                if (record.clearSource) cleared.append(element('small', 'dup-meta', source(record.clearSource)));
                audit(cleared, record.clearedBy, record.clearedAt); tr.append(cleared);
                const actions = element('td', 'dup-sticky-actions'); const stack = element('div', 'dup-actions');
                const details = button('View details', () => {}, 'dup-action-view', 'fa-eye'); details.classList.add('truck-details-open'); details.dataset.detailsUrl = `${reportPath}/${record.id}/details`;
                details.setAttribute('aria-haspopup', 'dialog'); details.setAttribute('aria-controls', 'truck-record-details-dialog'); stack.append(details);
                if (admin && record.checkStatus !== 'CHECKED') stack.append(button('Mark checked', () => mutate(action, false), 'dup-action-admin dup-action-check', 'fa-check-circle'));
                if (admin && record.clearStatus !== 'CLEARED') {
                    const clearButton = button('Clear', () => {
                    selected = action;
                    document.getElementById('dup-clear-text').textContent = `${fleetLabel} #${record.id} · ${group.licensePlate} · ${record.date} · ${record.destination}`;
                    document.getElementById('dup-clear-error').textContent = '';
                    dialog.showModal();
                }, 'dup-danger dup-action-admin', 'fa-eraser');
                    clearButton.title = 'Clear this record from fuel report';
                    stack.append(clearButton);
                }
                actions.append(stack); tr.append(actions); body.append(tr);
            });
        });
        document.getElementById('dup-summary').textContent = `${data.totalGroups.toLocaleString()} duplicate groups · ${data.totalRecords.toLocaleString()} records · ${data.totalPages ? 'Page ' + (page + 1) + ' of ' + data.totalPages : 'No matches'}`;
        const empty = data.groups.length === 0; state.hidden = !empty; wrap.hidden = empty;
        if (empty) state.textContent = 'No duplicate groups match these filters.';
        pagination(data.totalPages);
    }
    function pagination(total) {
        pager.replaceChildren(); if (total <= 1) return;
        const add = (label, target, disabled = false) => { const b = button(label, () => { page = target; load(); }); b.disabled = disabled; if (target === page && /^\d+$/.test(label)) b.setAttribute('aria-current', 'page'); pager.append(b); };
        add('Prev', page - 1, page === 0);
        const first = Math.floor(page / 10) * 10; const last = Math.min(total - 1, first + 9);
        if (first > 0) { add('1', 0); pager.append(element('span', '', '…')); }
        for (let i = first; i <= last; i++) add(String(i + 1), i);
        if (last < total - 1) pager.append(element('span', '', '…'));
        add('Next', page + 1, page >= total - 1);
    }
    async function load() {
        request?.abort(); const current = new AbortController(); request = current; const version = ++generation;
        setTabs(); panel.setAttribute('aria-busy', 'true'); wrap.hidden = true; state.hidden = false; state.textContent = 'Loading duplicate groups…'; pager.replaceChildren();
        try {
            const p = params(); history.replaceState(null, '', location.pathname + '?' + p);
            const data = await readJson(await fetch('/duplicate-data/data?' + p, {signal: current.signal, headers: {'X-Requested-With': 'XMLHttpRequest'}}));
            if (version !== generation) return;
            if (page > 0 && page >= data.totalPages) { page = Math.max(0, data.totalPages - 1); return load(); }
            render(data, p.get('fleet') === 'SMALL');
        } catch (error) {
            if (error.name === 'AbortError' || version !== generation) return;
            state.replaceChildren(element('p', '', error.message), button('Try again', () => load()));
            document.getElementById('dup-summary').textContent = '';
        } finally { if (version === generation) panel.setAttribute('aria-busy', 'false'); }
    }
    async function mutate(record, clear) {
        if (saving) return;
        saving = true;
        root.querySelectorAll('.dup-action-admin').forEach(b => { b.disabled = true; });
        const confirm = document.getElementById('dup-clear-confirm'); const cancel = document.getElementById('dup-clear-cancel'); confirm.disabled = cancel.disabled = true;
        try {
            const headers = {'Content-Type': 'application/x-www-form-urlencoded'};
            const token = document.querySelector('meta[name="_csrf"]')?.content; const header = document.querySelector('meta[name="_csrf_header"]')?.content;
            if (token && header) headers[header] = token;
            await readJson(await fetch(`/duplicate-data/${record.small ? 'small/' : ''}${record.id}/${clear ? 'clear' : 'check'}`, {method: 'POST', headers, body: new URLSearchParams({mode: record.mode})}));
            if (clear) dialog.close();
            showNotice(`Record #${record.id} ${clear ? 'cleared from Duplicate checked' : 'marked checked'}.`);
            await load();
        } catch (error) {
            if (clear) document.getElementById('dup-clear-error').textContent = error.message;
            else showNotice(error.message, true);
        } finally {
            saving = false; confirm.disabled = cancel.disabled = false;
            root.querySelectorAll('.dup-action-admin').forEach(b => { b.disabled = false; });
        }
    }
    document.getElementById('dup-export').addEventListener('click', async event => {
        const trigger = event.currentTarget;
        const scope = document.getElementById('dup-export-scope');
        trigger.disabled = scope.disabled = true;
        trigger.setAttribute('aria-busy', 'true');
        showNotice('Preparing Excel export…');
        try {
            const p = params(); p.set('scope', scope.value);
            const response = await fetch('/duplicate-data/export?' + p, {headers: {'X-Requested-With': 'XMLHttpRequest'}});
            if (response.redirected) throw new Error('Your session may have expired. Reload the page and sign in.');
            if (!response.ok) await readJson(response);
            if (!response.headers.get('Content-Type')?.includes('spreadsheetml')) throw new Error('Unexpected export response. Please reload and try again.');
            const url = URL.createObjectURL(await response.blob());
            const link = document.createElement('a'); link.href = url;
            link.download = 'duplicate-data-' + new Date().toISOString().slice(0, 10) + '.xlsx';
            document.body.append(link); link.click(); link.remove();
            setTimeout(() => URL.revokeObjectURL(url), 1000);
            showNotice('Excel export downloaded.');
        } catch (error) { showNotice(error.message, true); }
        finally { trigger.disabled = scope.disabled = false; trigger.removeAttribute('aria-busy'); }
    });
    form.elements.namedItem('fleet').addEventListener('change', () => { page = 0; load(); });
    form.addEventListener('submit', event => { event.preventDefault(); clearTimeout(debounce); page = 0; load(); });
    form.querySelector('[name="query"]').addEventListener('input', () => { clearTimeout(debounce); debounce = setTimeout(() => { page = 0; load(); }, 350); });
    document.getElementById('dup-refresh').addEventListener('click', () => load());
    document.getElementById('dup-reset').addEventListener('click', () => { form.reset(); calendars.forEach(calendar => calendar.clear()); page = 0; load(); });
    tabs.forEach((tab, index) => {
        tab.addEventListener('click', () => { mode = Number(tab.dataset.mode); page = 0; load(); });
        tab.addEventListener('keydown', event => {
            let target;
            if (event.key === 'ArrowRight') target = (index + 1) % tabs.length;
            if (event.key === 'ArrowLeft') target = (index + tabs.length - 1) % tabs.length;
            if (event.key === 'Home') target = 0;
            if (event.key === 'End') target = tabs.length - 1;
            if (target === undefined) return;
            event.preventDefault(); tabs[target].focus(); tabs[target].click();
        });
    });
    document.getElementById('dup-clear-form').addEventListener('submit', event => { event.preventDefault(); if (selected) mutate(selected, true); });
    document.getElementById('dup-clear-cancel').addEventListener('click', () => dialog.close());
    dialog.addEventListener('cancel', event => { if (saving) event.preventDefault(); });
    load();
});
