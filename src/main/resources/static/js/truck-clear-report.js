document.addEventListener('DOMContentLoaded', () => {
    document.querySelectorAll('.truck-clear-report').forEach(form => form.addEventListener('submit', async event => {
        const section = form.closest('tr, .mobile-view-row')?.querySelector('.invoice-verify-section');
        if (!section) return;
        event.preventDefault();
        const button = form.querySelector('button');
        if (button.disabled) return;
        const cards = [...section.querySelectorAll('.invoice-field-card')];
        const fields = cards.map(card => ({
            field: card.dataset.field,
            verified: card.dataset.verified === 'true',
            reason: card.dataset.reason?.trim() || null
        }));
        if (!cards.length || cards.some((card, i) => card.dataset.reasonOnly === 'true'
            ? !fields[i].reason : card.dataset.verified !== 'true' && !(card.dataset.verified === 'false' && fields[i].reason))) {
            alert('Complete invoice verification before clearing this record.');
            return;
        }
        button.disabled = true;
        const controls = [...section.querySelectorAll('input, textarea')];
        controls.forEach(control => { control.disabled = true; });
        try {
            const headers = {'Content-Type': 'application/json'};
            const token = document.querySelector('meta[name="_csrf"]')?.content;
            const header = document.querySelector('meta[name="_csrf_header"]')?.content;
            if (token && header) headers[header] = token;
            const response = await fetch(form.dataset.verifyUrl, {
                method: 'POST', headers, body: JSON.stringify({invoiceId: Number(section.dataset.invoiceId), fields})
            });
            if (!response.ok) throw new Error('Unable to save invoice verification. Please try again.');
            const result = await response.json();
            if (!result.success || !result.allActioned) throw new Error('Complete invoice verification before clearing this record.');
            HTMLFormElement.prototype.submit.call(form);
        } catch (error) {
            alert(error.message);
            button.disabled = false;
            controls.forEach(control => { control.disabled = false; });
        }
    }));
});
