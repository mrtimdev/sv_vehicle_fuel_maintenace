(() => {
    const form = document.getElementById('fs-setup-form');
    if (!form) return;
    const rows = document.getElementById('fs-user-rows');
    const picker = document.getElementById('fs-user-picker');
    const add = document.getElementById('fs-add-user');
    const template = document.getElementById('fs-user-row-template');
    const select2 = window.jQuery?.fn?.select2 ? window.jQuery(picker) : null;
    if (select2) select2.select2({
        width: '100%',
        placeholder: picker.options[0].text,
        allowClear: true,
        dropdownParent: select2.parent(),
        language: { noResults: () => picker.dataset.noResults, searching: () => picker.dataset.searching }
    });
    const users = new Map(fuelShiftSetupUsers.map(user => [String(user.userId), user]));
    const refreshCounts = () => {
        Array.from(rows.children).forEach(row => {
            const count = row.querySelector('.fs-selection-count');
            count.textContent = `${count.dataset.label} ${row.querySelectorAll('[data-row-field="cabinetNos"]:checked').length}`;
        });
    };
    const refresh = () => {
        const selected = new Set();
        Array.from(rows.children).forEach((row, index) => {
            selected.add(row.dataset.userId);
            row.querySelectorAll('[data-row-field]').forEach(input => {
                input.name = `rows[${index}].${input.dataset.rowField}`;
            });
        });
        Array.from(picker.options).forEach(option => { option.disabled = selected.has(option.value); });
        if (selected.has(picker.value)) picker.value = '';
        select2?.trigger('change.select2');
        add.disabled = !picker.value || selected.size >= 100;
        document.getElementById('fs-save-users').disabled = selected.size === 0;
        form.hidden = selected.size === 0;
        document.getElementById('fs-selected-count').textContent = selected.size;
        document.querySelectorAll('.fs-directory-row').forEach(row => {
            row.classList.toggle('fs-is-editing', selected.has(row.dataset.userId));
        });
        refreshCounts();
    };
    if (select2) select2.on('change.fuelShiftSetup', refresh);
    else picker.addEventListener('change', refresh);
    const editUser = id => {
        const user = users.get(id);
        if (!user) return;
        const existing = Array.from(rows.children).find(row => row.dataset.userId === id);
        if (existing) {
            existing.scrollIntoView({block: 'start'});
            existing.querySelector('input[type="checkbox"]')?.focus({preventScroll: true});
            return;
        }
        if (rows.children.length >= 100) return;
        const row = template.content.firstElementChild.cloneNode(true);
        row.dataset.userId = String(user.userId);
        row.querySelector('[data-row-field="userId"]').value = user.userId;
        row.querySelector('.fs-user-name').textContent = user.username;
        row.querySelectorAll('[data-row-field="cabinetNos"]').forEach(input => { input.checked = user.cabinetNos.includes(Number(input.value)); });
        row.querySelector('[data-row-field="allowPhotos"]').checked = user.allowPhotos;
        rows.appendChild(row);
        picker.value = '';
        refresh();
        row.scrollIntoView({block: 'start'});
        row.querySelector('input[type="checkbox"]')?.focus({preventScroll: true});
    };
    add.addEventListener('click', () => editUser(picker.value));
    document.getElementById('fs-user-directory').addEventListener('click', event => {
        const edit = event.target.closest('[data-edit-user]');
        if (edit) { event.preventDefault(); editUser(edit.dataset.editUser); }
    });
    document.getElementById('fs-user-search').addEventListener('input', event => {
        const query = event.target.value.trim().toLocaleLowerCase();
        let visible = 0;
        document.querySelectorAll('.fs-directory-row').forEach(row => {
            const text = row.querySelector('.fs-directory-identity').textContent + ' ' + row.querySelector('.fs-cabinet-badges').textContent;
            row.hidden = !text.toLocaleLowerCase().includes(query);
            if (!row.hidden) visible++;
        });
        const empty = document.getElementById('fs-directory-empty');
        empty.hidden = visible > 0;
        empty.textContent = query ? empty.dataset.noResults : empty.dataset.empty;
    });
    rows.addEventListener('click', event => {
        const remove = event.target.closest('.fs-remove-user');
        if (remove) { remove.closest('.fs-user-row').remove(); refresh(); }
    });
    rows.addEventListener('change', refreshCounts);
    document.getElementById('fs-cancel-editing').addEventListener('click', () => {
        rows.replaceChildren();
        refresh();
        picker.focus();
    });
    form.addEventListener('submit', () => {
        if (form.checkValidity()) document.getElementById('fs-save-users').disabled = true;
    });
    refresh();
})();
