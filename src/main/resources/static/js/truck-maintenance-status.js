document.addEventListener('DOMContentLoaded', () => {
    const dialog = document.getElementById('maintenance-status-dialog');
    if (!dialog) return;
    const t = key => dialog.dataset[key];
    const body = document.getElementById('maintenance-status-body');
    const error = document.getElementById('maintenance-status-error');
    let loadingRequest;
    let submitting = false;
    let generation = 0;
    const showError = message => { error.textContent = message; error.hidden = false; };
    const checkResponse = async response => {
        const type = response.headers.get('content-type') || '';
        if (response.redirected && new URL(response.url).pathname.includes('/auth/login')) throw new Error(t('sessionError'));
        if (!response.ok) {
            let message = response.status === 403 ? t('permissionError') : t('loadError');
            if (type.includes('application/json')) {
                const data = await response.json();
                message = data.message || message;
            }
            throw new Error(message);
        }
        return response;
    };
    const close = () => { if (!submitting) dialog.close(); };
    dialog.addEventListener('cancel', event => { if (submitting) event.preventDefault(); });
    dialog.addEventListener('close', () => { generation++; if (loadingRequest) loadingRequest.abort(); });
    document.addEventListener('click', async event => {
        if (event.target.closest('[data-status-close]')) { close(); return; }
        const trigger = event.target.closest('.js-maintenance-status,.js-maintenance-details');
        if (!trigger || submitting) return;
        document.getElementById('maintenance-status-title').textContent = trigger.matches('.js-maintenance-details,.view-changed') ? t('detailsTitle') : t('changeTitle');
        const current = ++generation;
        if (loadingRequest) loadingRequest.abort();
        loadingRequest = new AbortController();
        error.hidden = true;
        body.innerHTML = '<div class="modal-loader"><span class="status-spinner" aria-hidden="true"></span><p></p></div>';
        body.querySelector('p').textContent = t('loading');
        dialog.showModal();
        try {
            const response = await checkResponse(await fetch(trigger.dataset.modalUrl, {signal:loadingRequest.signal, headers:{'X-Requested-With':'XMLHttpRequest'}}));
            const html = await response.text();
            if (current !== generation) return;
            const documentFragment = new DOMParser().parseFromString(html, 'text/html');
            if (!documentFragment.querySelector('#maintenance-status-form,.maintenance-opening-details')) throw new Error(t('formError'));
            body.replaceChildren(...Array.from(documentFragment.body.childNodes));
            if (window.MaintenanceDates) window.MaintenanceDates.init(body);
            const first = body.querySelector('select, input.maintenance-date, textarea, [data-status-close]');
            if (first) first.focus();
        } catch (failure) {
            if (failure.name === 'AbortError' || current !== generation) return;
            body.replaceChildren();
            showError(failure.message);
        }
    });
    dialog.addEventListener('change', event => {
        if (event.target.name !== 'status') return;
        const fields = dialog.querySelector('.status-opening-fields');
        const opening = event.target.value === 'OPENED';
        fields.hidden = !opening;
        fields.querySelectorAll('input, textarea').forEach(field => { field.required = opening; });
    });
    dialog.addEventListener('submit', async event => {
        const form = event.target.closest('#maintenance-status-form');
        if (!form) return;
        event.preventDefault();
        if (submitting || !form.reportValidity()) return;
        submitting = true;
        error.hidden = true;
        const submit = form.querySelector('[type="submit"]');
        submit.disabled = true;
        form.setAttribute('aria-busy', 'true');
        submit.querySelector('.submit-label').hidden = true;
        submit.querySelector('.submit-loading').hidden = false;
        dialog.querySelectorAll('[data-status-close]').forEach(button => { button.disabled = true; });
        let saved = false;
        try {
            const headers = {'X-Requested-With':'XMLHttpRequest'};
            const token = document.querySelector('meta[name="_csrf"]');
            const header = document.querySelector('meta[name="_csrf_header"]');
            if (token && header) headers[header.content] = token.content;
            const response = await checkResponse(await fetch(form.action, {method:'POST',headers,body:new FormData(form)}));
            const result = await response.json();
            saved = true;
            let refreshed = true;
            try {
                if (!window.MaintenanceRecords) throw new Error('Records view unavailable.');
                await window.MaintenanceRecords.refresh(result.recordId);
            } catch (_) { refreshed = false; }
            const success = document.createElement('div');
            success.className = 'modal-success';
            const icon = document.createElement('span'); icon.className = 'success-check'; icon.textContent = '✓';
            const title = document.createElement('h3'); title.textContent = t('updated');
            const message = document.createElement('p'); message.textContent = t('saved');
            const done = document.createElement('button'); done.type = 'button'; done.className = 'button'; done.dataset.statusClose = ''; done.textContent = t('done');
            success.append(icon, title, message);
            if (!refreshed) { const note = document.createElement('p'); note.textContent = t('refreshNote'); success.append(note); }
            success.append(done); body.replaceChildren(success); done.focus();
        } catch (failure) { showError(failure.message || t('confirmError')); }
        finally {
            submitting = false;
            dialog.querySelectorAll('[data-status-close]').forEach(button => { button.disabled = false; });
            if (!saved && submit.isConnected) {
                submit.disabled = false; form.removeAttribute('aria-busy');
                submit.querySelector('.submit-label').hidden = false;
                submit.querySelector('.submit-loading').hidden = true;
            }
        }
    });
});
