document.addEventListener('DOMContentLoaded', () => {
    const firstHeader = document.querySelector('.sticky-table thead tr');
    if (firstHeader) {
        const updateHeaderOffset = () => firstHeader.closest('table').style.setProperty(
            '--invoice-header-height', `${firstHeader.getBoundingClientRect().height}px`);
        new ResizeObserver(updateHeaderOffset).observe(firstHeader);
        updateHeaderOffset();
    }
    const dialog = document.getElementById('smallInvoiceDialog');
    if (!dialog) return;
    const action = document.getElementById('smallInvoiceAction');
    const reason = document.getElementById('smallInvoiceReason');
    const error = document.getElementById('smallInvoiceError');
    let selected;
    document.querySelectorAll('.small-invoice-review').forEach(button => button.addEventListener('click', () => {
        selected = button;
        action.disabled = button.dataset.reasonOnly === 'true';
        action.value = action.disabled ? 'false' : 'true';
        reason.value = '';
        error.textContent = '';
        dialog.showModal();
    }));
    document.getElementById('smallInvoiceReviewForm').addEventListener('submit', async event => {
        event.preventDefault();
        if (action.value === 'false' && !reason.value.trim()) {
            error.textContent = 'Enter a reason for missing invoices.';
            return;
        }
        const submit = event.target.querySelector('[type="submit"]');
        submit.disabled = true;
        try {
            const headers = {'Content-Type': 'application/x-www-form-urlencoded'};
            const token = document.querySelector('meta[name="_csrf"]')?.content;
            const header = document.querySelector('meta[name="_csrf_header"]')?.content;
            if (token && header) headers[header] = token;
            const response = await fetch('/api/small-truck-invoices/verify', {
                method: 'POST', headers,
                body: new URLSearchParams({invoiceId: selected.dataset.invoiceId, field: selected.dataset.field, verified: action.value, reason: reason.value})
            });
            if (!response.ok) throw new Error('Unable to save invoice verification. Please check your entry and try again.');
            if (document.querySelector('[data-truck-index]')) jQuery(document).trigger('truck-index-refresh');
            else location.reload();
        } catch (failure) { error.textContent = failure.message; }
        finally { submit.disabled = false; }
    });
});
