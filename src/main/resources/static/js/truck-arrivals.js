(() => {
    const root = document.getElementById('arrival-workflow');
    const qs = (node, selector) => node.querySelector(selector);
    const now = () => new Date(Date.now() + 7 * 3600000).toISOString().slice(0, 19);
    const duration = seconds => {
        const n = Math.abs(seconds);
        return [Math.floor(n / 3600), Math.floor(n / 60) % 60, n % 60].map(v => String(v).padStart(2, '0')).join(':');
    };
    const khmerNumber = value => String(value).replace(/\d/g, digit => '០១២៣៤៥៦៧៨៩'[digit]);
    function updateReminder(form) {
        const button = qs(form, '[type=submit]');
        if (form.dataset.busy) return;
        const count = Number(form.dataset.count);
        if (!form.dataset.until) {
            qs(form, '[data-count-label]').textContent = khmerNumber(count);
            form.dataset.until = Date.now() + Number(form.dataset.wait) * 1000;
        }
        const wait = Math.ceil((Number(form.dataset.until) - Date.now()) / 1000);
        button.disabled = wait > 0;
        qs(button, 'span').textContent = wait > 0 ? 'ផ្ញើម្ដងទៀតក្នុង ' + duration(wait).slice(wait < 3600 ? 3 : 0)
            : count ? 'ជូនដំណឹងលើកទី ' + khmerNumber(count + 1)
            : form.dataset.report ? 'ផ្ញើម្ដងទៀត' : 'ជូនដំណឹង';
    }
    function tick() {
        document.querySelectorAll('[data-arrival-form]').forEach(form => {
            if (form.dataset.arrived) {
                const start = Date.parse(form.dataset.arrived.slice(0,19) + '+07:00');
                const seconds = Math.max(0, Math.floor((Date.now() - start) / 1000));
                qs(form, '[data-elapsed]').textContent = 'រង់ចាំ ' + duration(seconds);
            }
            updateReminder(form);
        });
    }
    if (!root) {
        const results = document.getElementById('user-record-results');
        if (!results) return;
        new MutationObserver(tick).observe(results, {childList:true});
        tick();
        setInterval(tick, 1000);
        results.addEventListener('submit', async e => {
            const form = e.target;
            if (!form.matches('[data-arrival-form]')) return;
            e.preventDefault();
            const button = qs(form, '[type=submit]');
            if (button.disabled) return;
            const feedback = qs(form, '[role=status]');
            form.dataset.busy = '1';
            button.disabled = true;
            feedback.textContent = 'កំពុងផ្ញើ…';
            try {
                const response = await fetch('/truck-arrivals/notify', {
                    method: 'POST',
                    headers: {...window.UserRecordAjax.csrfHeaders(), 'Content-Type':'application/json'},
                    body: JSON.stringify({
                        truckId: Number(form.dataset.id), fleet: form.dataset.fleet,
                        heading: form.elements.heading.value,
                        retryId: form.dataset.report ? Number(form.dataset.report) : null
                    })
                });
                const result = await response.json();
                feedback.textContent = result.message || 'សូមពិនិត្យម៉ោង និងការចូលប្រើ។';
                if (!response.ok) return;
                form.dataset.report = result.id;
                form.dataset.count = result.notifications.length;
                form.dataset.until = Date.now() + result.waitSeconds * 1000;
                const history = qs(form, '[data-reminders]');
                history.hidden = !result.notifications.length;
                qs(history, '[data-count-label]').textContent = khmerNumber(result.notifications.length);
                qs(history, 'ol').replaceChildren(...result.reminderHistory.map(line => {
                    const li = document.createElement('li');
                    li.textContent = line;
                    return li;
                }));
                form.dataset.arrived = result.arrival;
                form.elements.heading.readOnly = true;
            } catch {
                feedback.textContent = 'សូមផ្ទុកឡើងវិញ មុនផ្ញើម្ដងទៀត។';
            } finally {
                delete form.dataset.busy;
                updateReminder(form);
            }
        });
        return;
    }

    const el = (tag, text, cls) => {
        const node = document.createElement(tag);
        if (cls) node.className = cls;
        if (text) node.textContent = text;
        return node;
    };
    const format = value => value ? new Date(value + '+07:00').toLocaleString('en-GB', {
        timeZone:'Asia/Phnom_Penh', day:'2-digit', month:'short', year:'numeric',
        hour:'2-digit', minute:'2-digit', second:'2-digit'
    }) : '';
    const sources = {BIG:'Big truck', SMALL:'Small truck', DESTINATION:'Destination'};
    const actions = {ADD:'Added', EDIT:'Edited', DELETE:'Deleted', IMPORT:'Imported'};
    function fuelButton(label,source,id,showIcon = true) {
        const button = el('button',label,'truck-details-open ar-fuel-link');
        button.type = 'button';
        button.dataset.detailsUrl = (source === 'SMALL' ? '/company-small-trucks/' : '/company-trucks/') + id + '/details';
        button.setAttribute('aria-haspopup','dialog');
        button.setAttribute('aria-controls','truck-record-details-dialog');
        button.setAttribute('aria-label','View fuel record · ' + sources[source] + ' #' + id);
        if (showIcon) button.append(' ',el('i','','fas fa-eye'));
        return button;
    }
    function eventRow(event) {
        const row = el('div','','ar-event');
        const plate = (event.previousPlate ? event.previousPlate + ' → ' : '') + (event.plate || 'Unassigned');
        const label = el('div',plate + ' · ');
        const reference = sources[event.source] + ' #' + event.recordId;
        label.append(event.source === 'DESTINATION' || event.action === 'DELETE' ? reference :
            fuelButton(reference,event.source,event.recordId));
        label.append(el('small',[event.description,event.status].filter(Boolean).join(' · ')));
        const actor = el('div',event.actor);
        actor.append(el('time',format(event.time)));
        row.append(el('span',actions[event.action],'ar-badge ar-' + event.action),label,actor);
        return row;
    }
    const hours = seconds => duration(seconds) + ' h';
    const expanded = new Set();
    const clock = value => value.slice(11,19);
    function reminderTime(value, withDate = false) {
        const hour = Number(value.slice(11,13));
        const time = String(hour % 12 || 12).padStart(2,'0') + value.slice(13,19) + (hour < 12 ? ' AM' : ' PM');
        return withDate ? format(value).slice(0,11) + ', ' + time : time;
    }
    const columns = ['Unit','Gate In','Bay / Dest','Fuel Receipt','Deduction','Cycle Time','State'];
    function journey({id,plate,fleet,arrival,creator,logged,notifications=[],notificationSenders={},destination,trip,timing,activity}) {
        const group = el('tbody');
        const row = group.insertRow();
        const cells = columns.map(label => {
            const cell = row.insertCell();
            cell.dataset.label = label;
            return cell;
        });
        const [unit,gate,bay,fuel,deduction,cycle,state] = cells;
        const done = !!trip?.deductedAt;
        const active = !done && !timing.closed;
        const toggle = el('button',plate,'ar-unit');
        toggle.type = 'button';
        toggle.setAttribute('aria-controls','visit-' + id);
        toggle.setAttribute('aria-label',plate + ' · Visit details and entry activity');
        unit.append(toggle,el('small',sources[fleet] + ' · ' + format(arrival).slice(0,11)));
        function step(cell,time,seconds,from,waiting) {
            const label = time ? clock(time) : active ? waiting : '—';
            const link = cell === fuel && trip;
            const line = link ? fuelButton(label,trip.source,trip.id,false) : el(time ? 'time' : 'span',label);
            if (time) line.title = format(time);
            if (seconds != null) {
                const elapsed = duration(seconds);
                const delta = el('span',' (+' + (seconds < 3600 ? elapsed.slice(3) : elapsed) + ')','ar-delta');
                delta.title = hours(seconds) + ' from ' + from + (!time && active ? ' · running' : '');
                line.append(delta);
            }
            if (!time && active) line.classList.add('ar-pending');
            cell.append(line);
        }
        step(gate,arrival);
        gate.append(el('small','#' + id + ' · ' + creator));
        step(bay,destination?.createdAt,timing.destination,'arrival',trip ? '—' : 'Waiting');
        if (destination) bay.append(el('small','#' + destination.id + ' · ' + destination.name));
        else if (trip) bay.append(el('small','No linked destination'));
        step(fuel,trip?.createdAt,timing.fuel,timing.destination == null ? 'arrival' : 'destination','Waiting');
        if (trip) fuel.append(el('small','Receipt #' + trip.id));
        step(deduction,trip?.deductedAt,timing.deduction,'fuel record',trip ? 'Pending' : '—');
        const latest = notifications.at(-1);
        const telegram = el('small',latest ? 'Telegram ×' + notifications.length + ' · ' : 'Telegram unconfirmed','ar-telegram');
        if (latest) {
            const sender = notificationSenders[notifications.length] || 'មិនមានទិន្នន័យ';
            telegram.append(el('time',reminderTime(latest)), ' ', el('span','· អ្នកជូនដំណឹង៖ ' + sender));
            telegram.title = reminderTime(latest,true);
        }
        deduction.append(telegram);
        cycle.textContent = timing.invalid ? 'Check time' : hours(timing.total);
        cycle.className = 'ar-cycle' + (active || timing.invalid ? ' ar-pending' : '');
        cycle.title = timing.invalid ? 'Check deduction time' : done ? 'Final total hours' : active ? 'Total hours so far' : 'Hours before next arrival';
        const badge = el('span',done ? 'Deducted' : active ? 'Active' : 'Closed',
            'ar-badge' + (done ? ' ar-good' : active ? ' ar-warn' : ''));
        state.append(badge);

        const detail = group.insertRow();
        detail.id = 'visit-' + id;
        const panel = detail.insertCell();
        panel.colSpan = columns.length + 1;
        panel.append(el('div','Logged ' + format(logged) + ' · Entry activity (' + activity.length + ')'));
        notifications.forEach((time, index) => panel.append(el('small',
            'ជូនដំណឹងលើកទី ' + khmerNumber(index + 1) + ' · ' + reminderTime(time,true)
            + ' · អ្នកជូនដំណឹង៖ ' + (notificationSenders[index + 1] || 'មិនមានទិន្នន័យ'))));
        if (destination && timing.destination == null)
            panel.append(el('small','Destination outside this visit’s sequence. Fuel time starts at arrival.'));
        panel.append(...activity.map(eventRow));
        function show(open) {
            detail.hidden = !open;
            toggle.setAttribute('aria-expanded',String(open));
        }
        show(expanded.has(id));
        toggle.onclick = () => {
            if (detail.hidden) expanded.add(id);
            else expanded.delete(id);
            show(expanded.has(id));
        };
        return group;
    }
    function workflow(items, loading = false) {
        const container = el('div','','ar-grid');
        const table = el('table');
        table.setAttribute('aria-label','Truck arrival workflows');
        const header = table.createTHead().insertRow();
        header.append(...columns.map(label => el('th',label)));
        if (loading) {
            for (let i = 0; i < 5; i++) {
                const row = table.createTBody().insertRow();
                const widths = [[8,17],[8,12],[14,15],[15,13],[14,16],[10],[9]];
                widths.forEach(([first,second],index) => {
                    const cell = row.insertCell();
                    cell.dataset.label = columns[index];
                    cell.append(bars(first,second));
                });
            }
        } else table.append(...items.map(journey));
        const footer = el('div','','ar-top');
        if (loading) footer.append(bar(20),bar(16));
        else footer.append(el('span','Cycle time in HH:MM:SS'),el('span','Last polled ' + clock(now())));
        container.append(table,footer);
        return container;
    }
    const size = qs(root,'#ar-size'), range = qs(root,'#ar-range'), excel = qs(root,'#ar-export');
    const excelAll = qs(root,'#ar-export-all'), clear = qs(root,'#ar-clear');
    const selected = new Map();
    let exporting = false, resultCount = 0;
    function activityTable(items) {
        const grid = el('div','','ar-grid ar-activity');
        const table = el('table');
        table.setAttribute('aria-label','All entry activity');
        const labels = ['Action','Record','User / Time'];
        table.createTHead().insertRow().append(...labels.map(label => el('th',label)));
        for (const event of items) {
            const row = table.createTBody().insertRow();
            Array.from(eventRow(event).children).forEach((content,index) => {
                const cell = row.insertCell();
                cell.dataset.label = labels[index];
                cell.append(content);
            });
        }
        grid.append(table);
        return grid;
    }
    function checkBox(label) {
        const input = el('input');
        input.type = 'checkbox';
        input.setAttribute('aria-label',label);
        return input;
    }
    const checkedRows = () => [...list.querySelectorAll('tbody input[type=checkbox]:checked')];
    function updateSelection() {
        const count = checkedRows().length;
        const all = qs(list,'thead input');
        if (all) {
            all.checked = count > 0 && count === list.querySelectorAll('tbody input[type=checkbox]').length;
            all.indeterminate = count > 0 && !all.checked;
        }
        qs(root,'#ar-selected').textContent = '(' + selected.size + ')';
        clear.hidden = !selected.size;
        excel.disabled = !selected.size || exporting;
        const disabled = !resultCount || exporting;
        excelAll.setAttribute('aria-disabled',String(disabled));
        if (disabled) excelAll.removeAttribute('href');
        else excelAll.href = '/truck-arrivals/' + view.value + '/excel?' + new URLSearchParams(new FormData(form));
    }
    clear.onclick = () => {
        selected.clear();
        checkedRows().forEach(box => box.checked = false);
        updateSelection();
    };
    function remember(box) {
        if (box.checked) selected.set(box.value,Array.from(box.closest('tr').cells).slice(1).map(exportText));
        else selected.delete(box.value);
    }
    function selectable(grid,items) {
        const table = qs(grid,'table');
        const header = el('th','','ar-check');
        const all = checkBox('Select all rows on this page');
        header.append(all,el('span','Select page'));
        table.tHead.rows[0].prepend(header);
        const boxes = items.map((item,index) => {
            const box = checkBox('Select ' + (item.plate || 'record') + ' #' + item.id);
            box.value = String(item.id);
            box.checked = selected.has(box.value);
            box.onchange = () => { remember(box); updateSelection(); };
            const cell = table.tBodies[index].rows[0].insertCell(0);
            cell.className = 'ar-check';
            cell.append(box);
            if (box.checked) remember(box);
            return box;
        });
        all.onchange = () => {
            boxes.forEach(box => { box.checked = all.checked; remember(box); });
            updateSelection();
        };
        return grid;
    }
    function exportText(cell) {
        const copy = cell.cloneNode(true);
        copy.querySelectorAll('small, time').forEach(node => {
            if (node.previousSibling) node.before('\n');
        });
        return copy.textContent.trim().replace(/ +\n/g,'\n');
    }
    excelAll.onclick = event => {
        if (!window.showSaveFilePicker || !excelAll.hasAttribute('href')) return;
        event.preventDefault();
        return saveWorkbook('all',excelAll.href,{cache:'no-store'});
    };
    excel.onclick = () => {
        if (exporting || !selected.size) return;
        const headers = {'Content-Type':'application/json'};
        const token = qs(document,'meta[name="_csrf"]')?.content;
        if (token) headers[qs(document,'meta[name="_csrf_header"]').content] = token;
        const dates = new URLSearchParams({fromDate:form.elements.fromDate.value,toDate:form.elements.toDate.value});
        return saveWorkbook('selected','/truck-arrivals/' + view.value + '/excel?' + dates,{
            method:'POST', headers, body:JSON.stringify(Array.from(selected,([id,cells]) => ({id,cells})))
        });
    };
    // Capture the request and open the picker before the first network wait.
    async function saveWorkbook(scope,url,options) {
        const mime = 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet';
        const suggestedName = ['truck-arrivals',view.value,scope,now().slice(0,10)].join('-') + '.xlsx';
        exporting = true;
        updateSelection();
        try {
            const file = window.showSaveFilePicker ? await window.showSaveFilePicker({
                suggestedName, startIn:'downloads',
                types:[{description:'Excel workbook',accept:{[mime]:['.xlsx']}}]
            }) : null;
            message.textContent = 'Preparing Excel workbook…';
            const response = await fetch(url,options);
            if (!response.ok || !response.headers.get('content-type')?.includes(mime)) throw Error();
            if (file) {
                await response.body.pipeTo(await file.createWritable());
                message.textContent = 'Saved ' + file.name;
            } else {
                const link = el('a');
                link.href = URL.createObjectURL(await response.blob());
                link.download = suggestedName;
                link.click();
                setTimeout(() => URL.revokeObjectURL(link.href),30000);
                message.textContent = 'Download requested for ' + suggestedName;
            }
        } catch (error) {
            message.textContent = error.name === 'AbortError' ? 'Export cancelled.' :
                'Could not save the workbook. Check your session and the save location.';
        } finally {
            exporting = false;
            updateSelection();
        }
    }
    excelAll.onkeydown = event => {
        if (event.key === ' ' && excelAll.hasAttribute('href')) {
            event.preventDefault();
            excelAll.click();
        }
    };
    const form = qs(root,'form');
    const view = qs(root,'#ar-view');
    const pages = qs(root,'.ar-pages'), message = qs(root,'#ar-update');
    const list = qs(root,'#ar-list'), total = qs(root,'#ar-total'), summary = qs(root,'#ar-hours');
    let current = 0, request, debounce;
    function bar(width) {
        const span = el('span','','ar-shimmer');
        span.style.width = width + 'ch';
        return span;
    }
    function bars(first,second) {
        const lines = el('div');
        lines.append(bar(first));
        if (second) lines.append(bar(second));
        return lines;
    }
    function loadingRows(activity) {
        const skeleton = el('div','','ar-skeleton');
        skeleton.setAttribute('aria-hidden','true');
        if (activity) {
            for (let i = 0; i < 6; i++) {
                const row = el('div','','ar-event');
                row.append(bar(7),bars(22,35),bars(10,20));
                skeleton.append(row);
            }
        } else skeleton.append(workflow([],true));
        total.replaceChildren(bar(8));
        summary.replaceChildren(bar(activity ? 28 : 44));
        resultCount = 0;
        list.replaceChildren(skeleton);
        updateSelection();
        range.replaceChildren(bar(26));
        list.setAttribute('aria-busy','true');
        message.textContent = '';
        pages.inert = true;
    }
    function pagination(count) {
        pages.hidden = !count;
        pages.replaceChildren();
        if (!count) return;
        function add(label,index) {
            const button = el('button',label);
            button.type = 'button';
            button.disabled = index < 0 || index >= count;
            if (index === current) button.setAttribute('aria-current','page');
            button.onclick = () => {
                if (index !== current) load(index,false,true);
            };
            pages.append(button);
        }
        add('← Prev',current-1);
        const start = Math.max(0,Math.min(current-4,count-10));
        const end = Math.min(count,start+10);
        if (start) {
            add('1',0);
            if (start > 1) pages.append(el('span','…'));
        }
        for (let i = start; i < end; i++) add(String(i+1),i);
        if (end < count) {
            if (end < count-1) pages.append(el('span','…'));
            add(String(count),count-1);
        }
        add('Next →',current+1);
    }
    async function load(page,background = false,navigate = false) {
        request?.abort();
        const activity = view.value === 'activity';
        for (const name of ['fleet','source','action']) {
            const field = form.elements.namedItem(name);
            field.hidden = field.disabled = name === 'fleet' ? activity : !activity;
        }
        const {fromDate,toDate} = form.elements;
        const reversed = fromDate.value && toDate.value && fromDate.value > toDate.value;
        if (reversed || !fromDate.validity.valid || !toDate.validity.valid) {
            request = null;
            resultCount = 0;
            list.replaceChildren();
            list.removeAttribute('aria-busy');
            total.textContent = range.textContent = summary.textContent = '';
            pagination(0);
            updateSelection();
            message.textContent = reversed ? 'From Date must be on or before To Date.' : 'Enter a valid date.';
            return;
        }
        const controller = new AbortController();
        request = controller;
        const params = new URLSearchParams(new FormData(form));
        params.set('page',page);
        const limit = Number(size.value);
        params.set('size',limit);
        if (!background) loadingRows(activity);
        try {
            const response = await fetch('/truck-arrivals/' + view.value + '?' + params, {signal:controller.signal, cache:'no-store'});
            if (!response.ok) throw Error();
            const data = await response.json();
            if (controller.signal.aborted) return;
            if (page && page >= data.pages) return load(Math.max(0,data.pages-1),background,navigate);
            current = data.page;
            summary.textContent = activity || !data.total ? '' :
                'Final total hours · ' + hours(data.totals.seconds) + ' across ' + data.totals.completed +
                (data.totals.completed === 1 ? ' completed visit' : ' completed visits');
            resultCount = data.total;
            const render = activity ? activityTable : workflow;
            list.replaceChildren(...(data.items.length ? [selectable(render(data.items),data.items)] : []));
            updateSelection();
            const offset = current * limit;
            range.textContent = 'Showing ' + (data.total ? offset + 1 : 0) + ' to ' + (offset + data.items.length) +
                ' of ' + data.total + ' records';
            message.textContent = activity ? (data.total ? 'Includes entries without an arrival.' : 'No matching entry activity.') :
                (data.total ? '' : 'No arrivals found.');
            total.textContent = data.total + (activity ? ' event' : ' arrival') + (data.total === 1 ? '' : 's');
            pagination(data.pages);
            if (navigate && root.getBoundingClientRect().top < 0) root.scrollIntoView({block:'start'});
        } catch (error) {
            if (controller.signal.aborted) return;
            if (!background) {
                list.replaceChildren();
                summary.textContent = total.textContent = range.textContent = '';
                pagination(0);
            }
            message.textContent = 'Unable to refresh arrivals. Check your session and try again.';
        } finally {
            if (request === controller) {
                request = null;
                pages.inert = false;
                list.inert = false;
                list.removeAttribute('aria-busy');
            }
        }
    }
    size.onchange = () => { clearTimeout(debounce); debounce = null; load(0); };
    form.addEventListener('submit', e => {
        e.preventDefault();
        size.onchange();
    });
    const dates = [form.elements.fromDate,form.elements.toDate];
    const pickers = dates.map(input => window.flatpickr?.(input, {
        dateFormat:'Y-m-d', disableMobile:true, maxDate:'9999-12-31'
    }));
    const presets = root.querySelectorAll('[data-range]');
    const clearDates = form.querySelectorAll('[data-clear-date]');
    let activePreset = '', presetDay;
    function quickRange(key,day) {
        // The ISO date comes from the Phnom Penh clock. Use UTC only for calendar arithmetic.
        const date = new Date(day + 'T00:00:00Z');
        const iso = () => date.toISOString().slice(0,10);
        if (key === 'today') return [day,day];
        if (key === 'yesterday') {
            date.setUTCDate(date.getUTCDate()-1);
            return [iso(),iso()];
        }
        if (key === 'week') {
            date.setUTCDate(date.getUTCDate()-6);
            return [iso(),day];
        }
        if (key === 'month') {
            date.setUTCMonth(date.getUTCMonth()+1,0);
            return [day.slice(0,8)+'01',iso()];
        }
        return ['',''];
    }
    function setDate(index,value) {
        if (pickers[index]) pickers[index].setDate(value,false);
        else dates[index].value = value;
    }
    function applyPreset(key) {
        activePreset = key;
        presetDay = now().slice(0,10);
        quickRange(key,presetDay).forEach((value,index) => setDate(index,value));
        filtersChanged();
    }
    function filtersChanged(target) {
        if (dates.includes(target)) activePreset = '';
        presets.forEach(button => button.setAttribute('aria-pressed',String(button.dataset.range === activePreset)));
        clearDates.forEach(button => button.hidden = !form.elements[button.dataset.clearDate].value);
        selected.clear();
        resultCount = 0;
        checkedRows().forEach(box => box.checked = false);
        list.inert = true;
        updateSelection();
        clearTimeout(debounce);
        request?.abort();
        if (target !== form.elements.plate) { debounce = null; load(0); }
        else debounce = setTimeout(() => { debounce = null; load(0); },300);
    }
    presets.forEach(button => button.onclick = () => applyPreset(button.dataset.range));
    clearDates.forEach(button => button.onclick = () => {
        const input = form.elements[button.dataset.clearDate];
        setDate(dates.indexOf(input),'');
        filtersChanged(input);
    });
    qs(root,'#ar-reset').onclick = () => {
        for (const name of ['plate','fleet','source','action']) form.elements[name].value = '';
        applyPreset('');
    };
    form.addEventListener('input', e => filtersChanged(e.target));
    load(0);
    setInterval(() => {
        if (!exporting && !request && !debounce && !document.hidden && !document.querySelector('#truck-record-details-dialog[open]')
            && document.activeElement !== form.elements.plate) {
            if (activePreset && presetDay !== now().slice(0,10)) applyPreset(activePreset);
            else load(current,true);
        }
    },30000);
})();
