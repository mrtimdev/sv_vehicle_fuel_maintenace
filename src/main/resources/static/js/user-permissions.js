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
    update();
});
