(() => {
    const results = document.getElementById('ds-results');
    if (!results) return;
    const modal = document.getElementById('ds-editor-modal');
    const editor = document.getElementById('ds-editor-content');
    const feedback = document.getElementById('ds-feedback');
    const root = '/destination-settings';
    let listRequest, editorRequest, codeRequest, resizeObserver;
    let current = new URL(location.href);
    let codeOffset = 0;
    let nextCode = '';
    let saving = false;
    const selected = () => [...results.querySelectorAll('.item-checkbox:checked, .mobile-item-checkbox:checked')];
    const headers = () => ({ 'X-Requested-With': 'XMLHttpRequest' });
    function csrf() {
        const token = document.querySelector('meta[name="_csrf"]')?.content || document.querySelector('input[name="_csrf"]')?.value;
        const name = document.querySelector('meta[name="_csrf_header"]')?.content || 'X-CSRF-TOKEN';
        return token ? { [name]: token } : {};
    }
    async function responseBody(response) {
        if (response.redirected) throw new Error('Your session has expired. Please sign in again.');
        if (!response.ok) {
            const body = await response.json().catch(() => null);
            throw new Error(body?.message || `Request failed (${response.status}). Please try again.`);
        }
        return response;
    }
    function message(text, error = false) {
        feedback.textContent = text;
        feedback.className = error ? 'ds-feedback ds-error' : 'ds-feedback';
    }
    function selection() {
        const boxes = results.querySelectorAll('.item-checkbox, .mobile-item-checkbox');
        const count = selected().length;
        results.querySelectorAll('#selectedCount, #mobileSelectedCount').forEach(el => el.textContent = `${count} selected`);
        results.querySelectorAll('#selectAll, #selectAllHeader, #mobileSelectAll').forEach(el => {
            el.checked = count > 0 && count === boxes.length;
            el.indeterminate = count > 0 && count < boxes.length;
        });
        document.getElementById('exportBtn').disabled = !count;
    }
    function sticky() {
        resizeObserver?.disconnect();
        const table = results.querySelector('.ds-table');
        const actions = table?.querySelector('thead .ds-actions');
        const scroll = table?.closest('.ds-table-scroll');
        if (actions && scroll) {
            const update = () => scroll.style.setProperty('--ds-actions-width', `${actions.getBoundingClientRect().width}px`);
            resizeObserver = new ResizeObserver(update);
            resizeObserver.observe(actions);
            update();
        }
    }
    async function load(url = current, push = true) {
        listRequest?.abort();
        const request = new AbortController(); listRequest = request;
        const target = new URL(url, location.origin);
        target.searchParams.delete('export');
        results.setAttribute('aria-busy', 'true');
        results.innerHTML = '<div class="ds-skeleton" role="status"><span>Loading destination settings…</span>' + '<div></div>'.repeat(6) + '</div>';
        document.getElementById('exportBtn').disabled = true;
        try {
            const response = await responseBody(await fetch(target, { headers: headers(), signal: request.signal }));
            const html = await response.text();
            if (request !== listRequest) return;
            results.innerHTML = html;
            // The server returns the results fragment; retain one outer container.
            const nested = results.querySelector('#ds-results');
            if (nested) results.replaceChildren(...nested.childNodes);
            current = target;
            if (push) history.replaceState(null, '', target.pathname + target.search);
            selection(); sticky();
        } catch (error) {
            if (error.name !== 'AbortError' && request === listRequest) {
                results.replaceChildren();
                const p = document.createElement('p'); p.textContent = error.message;
                const retry = document.createElement('button'); retry.type = 'button'; retry.textContent = 'Retry'; retry.className = 'ds-action ds-action-edit'; retry.addEventListener('click', () => load(target));
                results.append(p, retry);
            }
        } finally { if (request === listRequest) results.setAttribute('aria-busy', 'false'); }
    }
    async function codes(offset = 0) {
        codeRequest?.abort(); const request = new AbortController(); codeRequest = request;
        const container = editor.querySelector('#ds-missing-codes');
        if (!container) return;
        const status = editor.querySelector('#ds-next-code');
        status.textContent = 'Loading available codes…';
        try {
            const response = await responseBody(await fetch(`${root}/ajax/codes?offset=${offset}`, { headers: headers(), signal: request.signal }));
            const data = await response.json();
            if (codeRequest !== request) return;
            nextCode = data.nextCode;
            status.textContent = `Next code: ${nextCode} · ${data.missingCount} missing codes`;
            const input = editor.querySelector('[name="code"]');
            const automatic = editor.querySelector('[name="automatic"]');
            if (automatic.checked) { input.value = nextCode; input.readOnly = true; }
            if (!offset) container.replaceChildren();
            data.availableCodes.forEach(code => {
                const button = document.createElement('button'); button.type = 'button'; button.textContent = code; button.className = 'ds-code-chip';
                button.addEventListener('click', () => { automatic.checked = false; input.readOnly = false; input.value = code; });
                container.append(button);
            });
            if (!data.missingCount) container.textContent = 'No missing codes in the existing range.';
            codeOffset = offset + data.availableCodes.length;
            editor.querySelector('#ds-code-more').hidden = !data.more;
        } catch (error) { if (error.name !== 'AbortError') status.textContent = error.message; }
    }
    async function openEditor(id, importing = false, details = false) {
        editorRequest?.abort(); codeRequest?.abort();
        const request = new AbortController(); editorRequest = request;
        editor.textContent = 'Loading…';
        document.getElementById('ds-editor-title').textContent = details ? 'Destination setting details' : importing ? 'Import destination settings' : id ? 'Edit destination setting' : 'New destination setting';
        if (!modal.open) modal.showModal();
        try {
            const path = details ? `/ajax/details/${encodeURIComponent(id)}` : importing ? '/ajax/import' : '/ajax/editor' + (id ? `?id=${encodeURIComponent(id)}` : '');
            const response = await responseBody(await fetch(root + path, { headers: headers(), signal: request.signal }));
            const html = await response.text();
            if (request !== editorRequest) return;
            editor.innerHTML = html;
            if (!id && !importing && !details) codes();
        } catch (error) { if (error.name !== 'AbortError') editor.textContent = error.message; }
    }
    function closeEditor() {
        if (saving) return;
        editorRequest?.abort(); codeRequest?.abort(); modal.close();
    }
    document.addEventListener('click', async event => {
        const close = event.target.closest('[data-ds-close]');
        if (close) { closeEditor(); return; }
        if (event.target.closest('#ds-code-more')) { codes(codeOffset); return; }
        if (event.target.closest('#ds-code-refresh')) { codes(); return; }
        const link = event.target.closest('a, [data-ds-export]');
        if (!link) return;
        const href = link.getAttribute('href');
        const url = href ? new URL(href, location.origin) : null;
        if (link.dataset.dsExport || link.hasAttribute('data-ds-template')) {
            event.preventDefault();
            const scope = link.dataset.dsExport;
            const ids = selected().map(el => el.value);
            if (scope === 'selected' && !ids.length) return;
            try {
                link.setAttribute('aria-busy', 'true');
                const path = scope === 'selected' ? `${root}/export-selected` : url.href;
                const options = scope === 'selected' ? { method: 'POST', headers: { ...headers(), ...csrf(), 'Content-Type': 'application/x-www-form-urlencoded' }, body: new URLSearchParams({ selectedIds: ids.join(',') }) } : { headers: headers() };
                const response = await responseBody(await fetch(path, options));
                const blob = await response.blob();
                const download = document.createElement('a'); download.href = URL.createObjectURL(blob); download.download = scope === 'selected' ? 'selected_destinations.xlsx' : scope === 'all' ? 'all_destinations.xlsx' : 'destination_import_template.xlsx';
                document.body.append(download); download.click(); download.remove(); setTimeout(() => URL.revokeObjectURL(download.href), 1000);
            } catch (error) { message(error.message, true); }
            finally { link.removeAttribute('aria-busy'); }
            return;
        }
        if (!url || url.origin !== location.origin || !url.pathname.startsWith(root)) return;
        if (url.pathname.startsWith(root + '/ajax/details/')) { event.preventDefault(); openEditor(url.pathname.split('/').pop(), false, true); return; }
        if (url.pathname === root + '/form' || url.pathname.startsWith(root + '/edit/')) {
            event.preventDefault(); openEditor(url.pathname.startsWith(root + '/edit/') ? url.pathname.split('/').pop() : null); return;
        }
        if (url.pathname === root + '/import') { event.preventDefault(); openEditor(null, true); return; }
        if (url.pathname.startsWith(root + '/delete/')) {
            event.preventDefault();
            if (!confirm('Delete this destination setting?')) return;
            try {
                const response = await responseBody(await fetch(`${root}/ajax/delete/${encodeURIComponent(url.pathname.split('/').pop())}`, { method: 'POST', headers: { ...headers(), ...csrf() } }));
                message((await response.json()).message); load();
            } catch (error) { message(error.message, true); }
            return;
        }
        if (url.pathname === root && results.contains(link)) { event.preventDefault(); load(url); }
    });
    document.addEventListener('change', event => {
        const el = event.target;
        if (el.matches('[data-ds-size]')) { const url = new URL(root, location.origin); url.search = new URLSearchParams(new FormData(el.form)); url.searchParams.set('page', '0'); load(url); }
        if (el.matches('#selectAll, #selectAllHeader, #mobileSelectAll')) results.querySelectorAll('.item-checkbox, .mobile-item-checkbox').forEach(box => box.checked = el.checked);
        if (el.matches('input[type="checkbox"]') && results.contains(el)) selection();
        if (el.matches('[name="automatic"]')) { const input = editor.querySelector('[name="code"]'); input.readOnly = el.checked; if (el.checked) input.value = nextCode; }
    });
    document.addEventListener('submit', async event => {
        const form = event.target;
        if (results.contains(form)) { event.preventDefault(); const url = new URL(root, location.origin); url.search = new URLSearchParams(new FormData(form)); url.searchParams.set('page', '0'); load(url); return; }
        if (!form.matches('#ds-editor-form, #ds-import-form')) return;
        event.preventDefault(); if (saving) return;
        const data = new FormData(form);
        if (form.id === 'ds-editor-form') data.set('automatic', String(form.querySelector('[name="automatic"]')?.checked ?? false));
        saving = true; const button = form.querySelector('[type="submit"]'); button.disabled = true;
        const output = form.querySelector('#ds-editor-message'); output.textContent = 'Saving…';
        try {
            const response = await responseBody(await fetch(form.action, { method: 'POST', body: data, headers: { ...headers(), ...csrf() } }));
            const body = await response.json(); message(body.message);
            if (body.errors?.length) { output.textContent = body.message + '\n' + body.errors.join('\n'); load(); }
            else { saving = false; closeEditor(); load(); }
        } catch (error) { output.textContent = error.message; }
        finally { saving = false; button.disabled = false; }
    });
    modal.addEventListener('cancel', event => { if (saving) event.preventDefault(); else { editorRequest?.abort(); codeRequest?.abort(); } });
    window.addEventListener('popstate', () => load(new URL(location.href), false));
    const initialCreate = current.searchParams.has('create');
    const initialEdit = current.searchParams.get('edit');
    const initialImport = current.searchParams.has('import');
    ['create', 'edit', 'import'].forEach(key => current.searchParams.delete(key));
    load();
    if (initialCreate || initialEdit || initialImport) openEditor(initialEdit, initialImport);
})();
