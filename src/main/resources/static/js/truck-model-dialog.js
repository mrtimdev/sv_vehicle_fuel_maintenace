document.addEventListener('DOMContentLoaded', () => {
    const dialog = document.getElementById('truck-model-dialog');
    const form = document.getElementById('truck-model-dialog-form');
    if (!dialog || !form) return;
    const input = document.getElementById('new-model-name');
    const error = document.getElementById('new-model-error');
    const save = document.getElementById('save-model-dialog');
    document.getElementById('open-model-dialog').addEventListener('click', () => {
        error.hidden = true;
        dialog.showModal();
        input.focus();
    });
    document.getElementById('close-model-dialog').addEventListener('click', () => dialog.close());
    form.addEventListener('submit', async event => {
        event.preventDefault();
        save.disabled = true;
        error.hidden = true;
        try {
            const headers = {'Content-Type': 'application/json'};
            const csrf = document.querySelector('meta[name="_csrf"]');
            const csrfHeader = document.querySelector('meta[name="_csrf_header"]');
            if (csrf && csrfHeader) headers[csrfHeader.content] = csrf.content;
            const response = await fetch('/admin/truck-models/quick-add', {
                method: 'POST', headers, body: JSON.stringify({name: input.value.trim()})
            });
            const data = await response.json();
            if (!response.ok) throw new Error(data.message || 'Unable to save model.');
            const select = document.getElementById('modelId');
            select.add(new Option(data.name, data.id, true, true));
            if (window.jQuery) window.jQuery(select).trigger('change');
            dialog.close();
            form.reset();
        } catch (failure) {
            error.textContent = failure.message || 'Unable to save model. Please try again.';
            error.hidden = false;
        } finally {
            save.disabled = false;
        }
    });
});
