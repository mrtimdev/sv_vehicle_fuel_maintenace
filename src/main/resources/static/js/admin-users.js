document.addEventListener('DOMContentLoaded', () => {
    const root = document.getElementById('admin-users');
    if (!root) return;
    function renderAccessList(cell, items, label, emptyText, iconClass) {
        if (!cell) return;
        cell.replaceChildren();
        if (!items.length) {
            const empty = document.createElement('span'); empty.className = 'users-muted'; empty.textContent = emptyText; cell.append(empty); return;
        }
        const details = document.createElement('details'); details.className = 'users-access-list';
        const summary = document.createElement('summary');
        const icon = document.createElement('i'); icon.className = iconClass; icon.setAttribute('aria-hidden','true');
        const count = document.createElement('span'); count.textContent = items.length + ' ' + label;
        const chevron = document.createElement('i'); chevron.className = 'fas fa-chevron-down'; chevron.setAttribute('aria-hidden','true');
        summary.append(icon,count,chevron);
        const list = document.createElement('ul');
        items.forEach(item => { const li = document.createElement('li'); li.textContent = item.label; if (item.name) li.title = item.name; list.append(li); });
        details.append(summary,list); cell.append(details);
    }
    const dialog = document.getElementById('users-permissions-dialog');
    const body = document.getElementById('users-permissions-body');
    const feedback = document.getElementById('users-feedback');
    const $ = window.jQuery;
    let request, sequence = 0, saving = false, opener, url;
    function state(message, retry) {
        body.replaceChildren();
        const wrapper = document.createElement('div'); wrapper.className = 'users-dialog-state';
        const text = document.createElement('p'); text.textContent = message; wrapper.append(text);
        if (retry) { const button = document.createElement('button'); button.type = 'button'; button.className = 'users-button'; button.textContent = 'Try again'; button.addEventListener('click', () => load(url)); wrapper.append(button); }
        body.append(wrapper);
    }
    function failure(xhr) {
        const fallback = xhr.status === 403 ? 'You do not have permission, or your session expired. Reload the page and sign in.'
            : xhr.status === 409 ? 'Permissions changed since this modal opened. Reload permissions before saving.'
            : xhr.status === 400 ? 'Invalid permission selection. Reload permissions and try again.'
            : xhr.status === 404 ? 'This user no longer exists.' : 'Unable to load or save permissions. Please try again.';
        return xhr.responseJSON?.detail || xhr.responseJSON?.message || fallback;
    }
    function load(target) {
        if (saving) return;
        request?.abort(); const current = ++sequence; url = target;
        state('Loading permissions…'); body.setAttribute('aria-busy', 'true');
        request = $.ajax({url, method: 'GET', dataType: 'html', cache: false});
        request.done(html => {
            if (current !== sequence || !dialog.open) return;
            // Insert only the expected same-origin remote form; omit executable scripts.
            const container = document.createElement('div'); container.append(...$.parseHTML(html, document, false));
            const form = container.querySelector('#users-permissions-form');
            if (!form) { state('Your session may have expired. Reload the page and sign in.'); return; }
            body.replaceChildren(form); bind(form); form.querySelector('input[type="search"]')?.focus();
        }).fail((xhr, status) => { if (status !== 'abort' && current === sequence) state(failure(xhr), true); })
          .always(() => { if (current === sequence) body.setAttribute('aria-busy', 'false'); });
    }
    function bind(form) {
        const boxes = [...form.querySelectorAll('input[name="permissionIds"]')];
        const options = [...form.querySelectorAll('.users-permission-option')];
        const search = form.querySelector('#users-permission-query');
        const count = form.querySelector('#users-selection-count');
        const error = form.querySelector('#users-permissions-error');
        const update = () => { count.textContent = `${boxes.filter(box => box.checked).length} selected · ${options.filter(option => !option.hidden).length} visible of ${options.length}`; };
        search.addEventListener('input', () => {
            const term = search.value.trim().toLocaleLowerCase();
            options.forEach(option => { option.hidden = !option.textContent.toLocaleLowerCase().includes(term); });
            form.querySelector('#users-no-permissions').hidden = options.some(option => !option.hidden); update();
        });
        form.addEventListener('change', update);
        const selectVisible = checked => { options.filter(option => !option.hidden).forEach(option => { option.querySelector('input').checked = checked; }); update(); };
        form.querySelector('#users-permission-select').addEventListener('click', () => selectVisible(true));
        form.querySelector('#users-permission-clear').addEventListener('click', () => selectVisible(false));
        form.querySelector('#users-permission-reload').addEventListener('click', () => load(url));
        const source = form.querySelector('#users-permission-source');
        const copy = form.querySelector('#users-permission-source-load');
        const undo = form.querySelector('#users-permission-source-undo');
        const copyStatus = form.querySelector('#users-permission-copy-status');
        let copying = false, undoIds;
        const copyMessage = (text, failed = false) => { copyStatus.hidden = false; copyStatus.textContent = text; copyStatus.classList.toggle('users-error', failed); };
        const setSelection = ids => { const chosen = new Set(ids.map(String)); boxes.forEach(box => { box.checked = chosen.has(box.value); }); update(); };
        if ($.fn.select2) {
            $(source).select2({placeholder:'Search by name, username, email, or phone', allowClear:true, width:'100%',
                dropdownParent:$(source).closest('.permission-copy-panel'),
                ajax:{url:'/admin/users/permission-sources', dataType:'json', delay:250,
                    data:params => ({query:params.term || '', page:(params.page || 1)-1}),
                    processResults:data => ({results:data.results, pagination:{more:data.more}})}});
            $(source).on('change', () => { copy.disabled = copying || saving || !source.value; });
            copy.addEventListener('click', () => {
                if (copying || saving || !source.value) return;
                copying = true; const generation = sequence;
                const controls = [...form.querySelectorAll('button,input,select')]; const disabled = controls.map(control => control.disabled);
                controls.forEach(control => { control.disabled = true; }); copyMessage('Loading permissions…');
                request = $.ajax({url:'/admin/users/' + encodeURIComponent(source.value) + '/permission-selection', method:'GET', dataType:'json', cache:false});
                request.done(data => {
                    if (!dialog.open || generation !== sequence) return;
                    const available = new Set(boxes.map(box => box.value));
                    if (!Array.isArray(data.permissionIds) || data.permissionIds.some(id => !available.has(String(id)))) { copyMessage('The permission list changed. Reload permissions before copying.', true); return; }
                    undoIds = boxes.filter(box => box.checked).map(box => box.value);
                    setSelection(data.permissionIds); undo.hidden = false;
                    copyMessage(`Loaded ${data.permissionIds.length} ${data.permissionIds.length === 1 ? 'permission' : 'permissions'} from @${data.username}. Review and save to apply.`);
                }).fail((xhr,status) => { if (status !== 'abort' && generation === sequence) copyMessage(failure(xhr), true); })
                  .always(() => { copying = false; controls.forEach((control,index) => { control.disabled = disabled[index]; }); copy.disabled = !source.value; });
            });
            undo.addEventListener('click', () => { if (copying || saving || !undoIds) return; setSelection(undoIds); undoIds = null; undo.hidden = true; copyMessage('Restored your previous permission selections.'); });
        } else copyMessage('User picker unavailable. Reload the page, or select permissions manually below.', true);
        update();
        form.addEventListener('submit', event => {
            event.preventDefault(); if (saving || copying) return;
            const token = document.querySelector('meta[name="_csrf"]')?.content;
            const header = document.querySelector('meta[name="_csrf_header"]')?.content;
            if (!token || !header) { error.hidden = false; error.textContent = 'Security token missing. Reload the page before saving.'; return; }
            const payload = {
                permissionIds: boxes.filter(box => box.checked).map(box => Number(box.value)),
                expectedPermissionIds: [...form.querySelectorAll('[name="expectedPermissionIds"]')].map(input => Number(input.value))
            };
            saving = true; error.hidden = true; form.setAttribute('aria-busy', 'true');
            form.querySelectorAll('button,input,select').forEach(control => { control.disabled = true; });
            dialog.querySelector('[data-users-dialog-close]').disabled = true;
            const save = form.querySelector('#users-permission-save'); const label = [...save.childNodes]; save.textContent = 'Saving…';
            request = $.ajax({url, method: 'POST', contentType: 'application/json', dataType: 'json', headers: {[header]: token}, data: JSON.stringify(payload)});
            request.done(data => {
                feedback.textContent = `Permissions saved for ${data.username}. If permissions changed, all sessions have been ended and the user must sign in again.`; feedback.hidden = false;
                const row = document.querySelector('[data-user-id="' + data.id + '"]');
                if (row && Array.isArray(data.permissions)) {
                    renderAccessList(row.querySelector('.users-access-cell'), data.permissions, 'assigned', data.role === 'ADMIN' ? 'Admin role access' : 'No assigned permissions', 'fas fa-shield-alt');
                }
                dialog.close();
            }).fail(xhr => { error.textContent = failure(xhr); error.hidden = false; })
              .always(() => {
                  saving = false; form.removeAttribute('aria-busy');
                  form.querySelectorAll('button,input,select').forEach(control => { control.disabled = false; });
                  dialog.querySelector('[data-users-dialog-close]').disabled = false; save.replaceChildren(...label); copy.disabled = !source.value;
              });
        });
    }
    root.addEventListener('click', event => {
        const trigger = event.target.closest('.users-permissions-open');
        if (trigger) {
            opener = trigger;
            if (!$) { feedback.textContent = 'Unable to load the permissions editor. Reload the page to load jQuery.'; feedback.hidden = false; return; }
            dialog.showModal(); load(trigger.dataset.url);
        }
        if (event.target.closest('[data-users-dialog-close]') && !saving) dialog.close();
    });
    dialog.addEventListener('cancel', event => { if (saving) event.preventDefault(); });
    dialog.addEventListener('close', () => { if (!saving) request?.abort(); ++sequence; opener?.focus(); });
});
