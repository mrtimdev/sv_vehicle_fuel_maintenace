document.addEventListener('DOMContentLoaded', () => {
    const root = document.getElementById('permission-catalog');
    const dialog = document.getElementById('permission-dialog');
    if (!root || !dialog) return;
    const body = document.getElementById('permission-dialog-body');
    let opener, loading, saving = false;
    const parse = html => new DOMParser().parseFromString(html, 'text/html');
    const error = message => {
        const p = document.createElement('p'); p.className = 'permission-load-error'; p.setAttribute('role', 'alert'); p.textContent = message; body.replaceChildren(p);
    };
    function install(html) {
        const form = parse(html).querySelector('#permission-editor');
        if (!form) throw new Error('Your session may have expired. Reload the page and sign in.');
        body.replaceChildren(form); form.querySelector('input:not([readonly])')?.focus();
    }
    async function refreshCatalog(message) {
        // Refresh the current filtered page without navigating away or resubmitting.
        const refreshed = await fetch(window.location.href, {headers:{'X-Requested-With':'XMLHttpRequest'}});
        if(!refreshed.ok) throw new Error('Saved, but the list could not refresh. Reload the page.');
        const updated = parse(await refreshed.text()).querySelector('#permission-catalog');
        if(!updated) throw new Error('Saved. Reload the page to refresh the list.');
        root.querySelector('.users-table-wrap').replaceWith(updated.querySelector('.users-table-wrap'));
        root.querySelector('.users-summary').replaceWith(updated.querySelector('.users-summary'));
        const nav = root.querySelector('.users-pagination'), next = updated.querySelector('.users-pagination');
        if(nav) { if(next) nav.replaceWith(next); else nav.remove(); } else if(next) root.append(next);
        const feedback = document.getElementById('permission-feedback'); feedback.textContent = message; feedback.hidden = false;
    }
    document.addEventListener('click', async event => {
        const remove = event.target.closest('[data-permission-delete]');
        if (remove) {
            if(remove.disabled || !window.confirm('Delete permission "' + remove.dataset.name + '"? This cannot be undone.')) return;
            remove.disabled = true;
            const feedback = document.getElementById('permission-feedback');
            try {
                const headers = {'X-Requested-With':'XMLHttpRequest'};
                const token = document.querySelector('meta[name="_csrf"]')?.content;
                const header = document.querySelector('meta[name="_csrf_header"]')?.content;
                if(token && header) headers[header] = token;
                const response = await fetch(remove.dataset.url,{method:'POST',headers});
                if(!response.ok) throw new Error(response.status === 409 ? 'This permission is assigned to users and cannot be deleted.' : 'Unable to delete. Reload the page and try again.');
                await refreshCatalog('Permission deleted successfully.');
            } catch(e) { feedback.textContent=e.message; feedback.hidden=false; remove.disabled=false; }
            return;
        }
        const close = event.target.closest('[data-permission-close]');
        if (close) { if (!saving) dialog.close(); return; }
        const button = event.target.closest('[data-permission-open]');
        if (!button) return;
        event.preventDefault(); opener = button; loading?.abort(); loading = new AbortController();
        document.getElementById('permission-dialog-title').textContent = button.dataset.modalTitle;
        const placeholder = document.createElement('p'); placeholder.className = 'permission-loading'; placeholder.textContent = 'Loading permission form…';
        body.replaceChildren(placeholder); body.setAttribute('aria-busy','true'); dialog.showModal();
        try {
            const response = await fetch(button.href, {signal: loading.signal, headers:{'X-Requested-With':'XMLHttpRequest'}});
            if (!response.ok) throw new Error('Unable to load the form. Please close and try again.');
            const html = await response.text(); if (dialog.open) install(html);
        } catch (e) { if(e.name !== 'AbortError') error(e.message); }
        finally { body.setAttribute('aria-busy','false'); }
    });
    dialog.addEventListener('cancel', event => { if(saving) event.preventDefault(); });
    dialog.addEventListener('close', () => { loading?.abort(); opener?.focus(); });
    document.addEventListener('submit', async event => {
        const form = event.target;
        if (form.id !== 'permission-editor' || !dialog.contains(form)) return;
        event.preventDefault(); if(saving || !form.reportValidity()) return;
        saving = true; const submit = form.querySelector('[type="submit"]'); submit.disabled = true;
        form.querySelector('[data-save-error]')?.remove();
        try {
            const headers = {'X-Requested-With':'XMLHttpRequest'};
            const token = document.querySelector('meta[name="_csrf"]')?.content;
            const header = document.querySelector('meta[name="_csrf_header"]')?.content;
            if(token && header) headers[header] = token;
            const response = await fetch(form.action, {method:'POST',body:new FormData(form),headers});
            if(!response.ok) throw new Error('Unable to save. Check your session and try again.');
            const doc = parse(await response.text());
            if(!doc.querySelector('#permission-saved')) { install(doc.documentElement.outerHTML); return; }
            await refreshCatalog('Permission saved successfully.');
            dialog.close();
        } catch(e) {
            const p = document.createElement('p'); p.dataset.saveError = ''; p.className = 'permission-field-error'; p.setAttribute('role','alert'); p.textContent = e.message; form.append(p);
        } finally { saving = false; submit.disabled = false; }
    });
});
