document.addEventListener('DOMContentLoaded', () => {
    const complete = card => card.dataset.reasonOnly === 'true'
        ? Boolean(card.dataset.reason?.trim())
        : card.dataset.verified === 'true' || (card.dataset.verified === 'false' && Boolean(card.dataset.reason?.trim()));
    const cardsOf = section => [...section.querySelectorAll('.invoice-field-card')];
    const rowOf = section => section.closest('tr, .mobile-view-row');
    function update(section) {
        const cards = cardsOf(section);
        const count = cards.filter(complete).length;
        const done = cards.length > 0 && count === cards.length;
        const row = rowOf(section);
        cards.forEach(card => {
            card.classList.toggle('verified', card.dataset.verified === 'true');
            card.classList.toggle('rejected', card.dataset.verified === 'false');
        });
        row.querySelectorAll('.invoice-action-counter').forEach(el => { el.textContent = `${count}/${cards.length}`; });
        row.querySelectorAll('.invoice-progress-bar').forEach(el => {
            el.style.width = `${cards.length ? count / cards.length * 100 : 0}%`;
            el.classList.toggle('bg-green-500', done);
            el.classList.toggle('bg-amber-400', !done);
        });
        row.querySelectorAll('.invoice-status-complete').forEach(el => el.classList.toggle('hidden', !done));
        row.querySelectorAll('.invoice-status-pending, .invoice-lock-msg').forEach(el => el.classList.toggle('hidden', done));
        row.querySelectorAll('.truck-clear-report').forEach(form => form.classList.toggle('hidden', !done));
        row.querySelectorAll('.invoice-gated').forEach(details => {
            details.classList.toggle('hidden', !done);
            details.inert = !done;
            details.setAttribute('aria-hidden', String(!done));
        });
        row.querySelectorAll('.toggle-details, .api-toggle-details').forEach(button => {
            button.disabled = !done;
            button.setAttribute('aria-disabled', String(!done));
        });
        row.querySelectorAll('.small-mark-deducted-submit').forEach(button => {
            button.disabled = !done;
            button.setAttribute('aria-disabled', String(!done));
        });
    }
    document.querySelectorAll('.small-user-invoice .invoice-verify-section').forEach(section => {
        section.addEventListener('input', event => {
            if (!event.target.matches('.invoice-zero-reason')) return;
            const card = event.target.closest('.invoice-field-card');
            card.dataset.reason = event.target.value.trim();
            card.dataset.verified = card.dataset.reason ? 'false' : '';
            update(section);
        });
        section.addEventListener('change', event => {
            const check = event.target;
            if (!check.matches('.invoice-verify-check')) return;
            const card = check.closest('.invoice-field-card');
            const previous = card.dataset.verified;
            if (check.checked && check.dataset.action === 'reject') {
                const reason = prompt('សូមបញ្ចូលមូលហេតុ (Reason):', card.dataset.reason || '');
                if (!reason?.trim()) {
                    card.querySelectorAll('.invoice-verify-check').forEach(input => {
                        input.checked = previous === (input.dataset.action === 'approve' ? 'true' : 'false');
                    });
                    return;
                }
                card.dataset.reason = reason.trim();
            } else card.dataset.reason = '';
            card.dataset.verified = check.checked ? String(check.dataset.action === 'approve') : '';
            card.querySelectorAll('.invoice-verify-check').forEach(input => {
                input.checked = card.dataset.verified === (input.dataset.action === 'approve' ? 'true' : 'false');
            });
            card.querySelector('.reject-label').title = card.dataset.reason;
            update(section);
        });
        update(section);
    });
    document.querySelectorAll('.small-mark-deducted-submit').forEach(button => button.addEventListener('click', async () => {
        if (button.disabled) return;
        const row = button.closest('tr, .mobile-view-row');
        const section = row.querySelector('.invoice-verify-section');
        const cards = cardsOf(section);
        if (!cards.length || !cards.every(complete)) { update(section); return; }
        const fields = cards.map(card => ({field: card.dataset.field, verified: card.dataset.verified === 'true', reason: card.dataset.reason || null}));
        const controls = [...section.querySelectorAll('input, textarea')];
        controls.forEach(control => { control.disabled = true; });
        button.disabled = true;
        const label = button.innerHTML;
        button.textContent = 'Saving invoice verification…';
        try {
            const headers = {'Content-Type': 'application/json'};
            const token = document.querySelector('meta[name="_csrf"]')?.content;
            const header = document.querySelector('meta[name="_csrf_header"]')?.content;
            if (token && header) headers[header] = token;
            const response = await fetch('/api/small-truck-invoices/verify-all', {
                method: 'POST', headers, body: JSON.stringify({invoiceId: Number(button.dataset.invoiceId), fields})
            });
            if (!response.ok) throw new Error('Unable to save invoice verification. Please try again.');
            const result = await response.json();
            if (!result.success || !result.allActioned) throw new Error('Complete invoice verification before marking deduction.');
            window.location.href = button.dataset.deductionUrl;
        } catch (error) {
            alert(error.message);
            controls.forEach(control => { control.disabled = false; });
            button.innerHTML = label;
            update(section);
        }
    }));
});
