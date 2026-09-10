(() => {
    const modal = document.getElementById('fuel-loan-usage-modal');
    if (!modal) return;

    const field = name => document.getElementById(`fuel-loan-usage-${name}`);
    const numbers = new Intl.NumberFormat('en-GB', { minimumFractionDigits: 2, maximumFractionDigits: 2 });
    const quantity = value => value == null ? '—' : numbers.format(Number(value));
    const date = (value, withTime = false) => {
        if (!value) return '—';
        const parsed = new Date(withTime ? value : `${value}T00:00:00`);
        if (Number.isNaN(parsed.getTime())) return String(value);
        return new Intl.DateTimeFormat('en-GB', {
            day: '2-digit', month: 'short', year: 'numeric',
            ...(withTime ? { hour: '2-digit', minute: '2-digit' } : {})
        }).format(parsed);
    };
    let request;
    let trigger;

    function render(details) {
        field('title').textContent = `Fuel loan #${details.loanId} · ${details.licensePlate}`;
        field('subtitle').textContent = `Loan date: ${date(details.date)}`;
        field('quantity').textContent = `${quantity(details.quantity)} L`;
        field('total').textContent = `${quantity(details.totalUsed)} L`;
        field('balance').textContent = `${quantity(details.balance)} L`;
        field('status').textContent = details.status || '—';
        field('delete-blocked').hidden = !details.deleteBlocked;
        const deleteButton = trigger?.closest('tr')?.querySelector('[data-loan-delete]');
        if (deleteButton) {
            deleteButton.disabled = details.deleteBlocked;
            deleteButton.title = details.deleteBlocked
                ? 'Cannot delete: a linked company truck is DEDUCTED.' : 'Delete fuel loan';
        }
        field('rows').replaceChildren();
        details.usages.forEach(usage => {
            const row = document.createElement('tr');
            row.className = 'border-b border-gray-200 dark:border-gray-700';
            const values = [`#${usage.companyTruckId}`, date(usage.date), usage.licensePlate,
                usage.destination, usage.companyTruckStatus, quantity(usage.quantity),
                usage.createdBy, date(usage.createdAt, true)];
            values.forEach((value, index) => {
                const cell = document.createElement('td');
                cell.className = index === 5 ? 'p-3 text-right' : 'p-3 text-left';
                // Render stored text as text, never as markup.
                cell.textContent = value == null || value === '' ? '—' : String(value);
                row.appendChild(cell);
            });
            field('rows').appendChild(row);
        });
        field('empty').hidden = details.usages.length !== 0;
        field('table').hidden = details.usages.length === 0;
        field('content').hidden = false;
    }

    document.addEventListener('click', async event => {
        const button = event.target.closest('[data-loan-usage-url]');
        if (!button) return;
        request?.abort();
        const currentRequest = new AbortController();
        request = currentRequest;
        trigger = button;
        field('title').textContent = 'Fuel loan usage';
        field('subtitle').textContent = '';
        field('content').hidden = true;
        field('error').hidden = true;
        field('loading').hidden = false;
        if (!modal.open) modal.showModal();
        try {
            const response = await fetch(button.dataset.loanUsageUrl, {
                headers: { Accept: 'application/json' }, credentials: 'same-origin', cache: 'no-store',
                signal: currentRequest.signal
            });
            if (response.redirected || !response.headers.get('content-type')?.includes('application/json')) {
                throw new Error('Unable to load usage. Refresh the page and try again.');
            }
            const details = await response.json();
            if (!response.ok) throw new Error(details.error || 'Unable to load loan usage.');
            if (!currentRequest.signal.aborted && modal.open) render(details);
        } catch (error) {
            if (!currentRequest.signal.aborted && modal.open) {
                field('error').textContent = error.message || 'Unable to load loan usage. Please try again.';
                field('error').hidden = false;
            }
        } finally {
            if (request === currentRequest) field('loading').hidden = true;
        }
    });

    modal.addEventListener('close', () => {
        request?.abort();
        trigger?.focus();
    });
    modal.addEventListener('click', event => {
        if (event.target !== modal) return;
        const bounds = modal.getBoundingClientRect();
        if (event.clientX < bounds.left || event.clientX > bounds.right
                || event.clientY < bounds.top || event.clientY > bounds.bottom) modal.close();
    });
})();
