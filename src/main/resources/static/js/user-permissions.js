document.addEventListener('DOMContentLoaded', () => {
    const select = document.getElementById('permissions');
    const toggle = document.getElementById('toggleAllPermissions');
    if (!select || !toggle) return;
    const allSelected = () => select.options.length > 0 && Array.from(select.options).every(option => option.selected);
    const update = () => { toggle.textContent = allSelected() ? 'Uncheck All' : 'Check All'; };
    const jq = window.jQuery;
    if (jq?.fn?.select2) {
        jq(select).select2({ placeholder: 'Select permissions', allowClear: true, width: '100%' });
        jq(select).on('change', update);
    }
    select.addEventListener('change', update);
    toggle.addEventListener('click', () => {
        const checked = !allSelected();
        Array.from(select.options).forEach(option => { option.selected = checked; });
        if (jq?.fn?.select2) jq(select).trigger('change');
        else select.dispatchEvent(new Event('change', { bubbles: true }));
        update();
    });
    const source = document.getElementById('permission-source');
    const load = document.getElementById('permission-source-load');
    const undo = document.getElementById('permission-source-undo');
    const status = document.getElementById('permission-copy-status');
    let previousSelection, loading = false;
    const selectedIds = () => [...select.options].filter(option => option.selected).map(option => option.value);
    const setSelected = ids => {
        const chosen = new Set(ids.map(String));
        [...select.options].forEach(option => { option.selected = chosen.has(option.value); });
        if (jq?.fn?.select2) jq(select).trigger('change');
        else select.dispatchEvent(new Event('change', {bubbles:true}));
        update();
    };
    const message = (text, error = false) => { status.hidden = false; status.textContent = text; status.classList.toggle('permission-copy-error', error); };
    select.closest('form')?.addEventListener('submit', event => { if (loading) event.preventDefault(); });
    if (source && load && jq?.fn?.select2) {
        jq(source).select2({
            placeholder: 'Search by name, username, email, or phone', allowClear:true, width:'100%', dropdownParent:jq(source).closest('.permission-copy-panel'),
            ajax: {
                url:'/admin/users/permission-sources', dataType:'json', delay:250,
                data: params => ({query:params.term || '', page:(params.page || 1) - 1}),
                processResults: data => ({results:data.results, pagination:{more:data.more}})
            }
        });
        jq(source).on('change', () => { load.disabled = loading || !source.value; });
        load.addEventListener('click', () => {
            if (!source.value || loading) return;
            loading = true; load.disabled = true; undo.disabled = true;
            const form = select.closest('form');
            const controls = [select, toggle, source, ...form.querySelectorAll('[type="submit"]')];
            const disabled = controls.map(control => control.disabled);
            controls.forEach(control => { control.disabled = true; });
            message('Loading permissions…');
            jq.ajax({url:'/admin/users/' + encodeURIComponent(source.value) + '/permission-selection', method:'GET', dataType:'json', cache:false})
                .done(data => {
                    const available = new Set([...select.options].map(option => option.value));
                    if (!Array.isArray(data.permissionIds) || data.permissionIds.some(id => !available.has(String(id)))) {
                        message('The permission list has changed. Reload this form before copying permissions.', true); return;
                    }
                    previousSelection = selectedIds(); setSelected(data.permissionIds); undo.hidden = false;
                    message(`Loaded ${data.permissionIds.length} ${data.permissionIds.length === 1 ? 'permission' : 'permissions'} from @${data.username}. Review the selections, then save the user.`);
                })
                .fail(xhr => { message(xhr.status === 403 ? 'Access denied or session expired. Reload the page and sign in.' : xhr.status === 404 ? 'This user is no longer available. Choose another user.' : 'Unable to load permissions. Your existing selections are unchanged.', true); })
                .always(() => { loading = false; controls.forEach((control,index) => { control.disabled = disabled[index]; }); undo.disabled = false; load.disabled = !source.value; });
        });
        undo.addEventListener('click', () => {
            if (!previousSelection || loading) return;
            setSelected(previousSelection); previousSelection = null; undo.hidden = true;
            message('Restored your previous permission selections.');
        });
    } else if (source && load) message('The user picker could not load. Reload the page, or select permissions manually below.', true);
    update();
});
