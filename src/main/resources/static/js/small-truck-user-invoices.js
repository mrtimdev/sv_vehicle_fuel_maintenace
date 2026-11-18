jQuery(function ($) {
    function complete(card) {
        const reason = (card.dataset.reason || '').trim();
        return card.dataset.reasonOnly === 'true'
            ? Boolean(reason)
            : card.dataset.verified === 'true' || (card.dataset.verified === 'false' && Boolean(reason));
    }

    function cardsOf(section) {
        return Array.from(section.querySelectorAll('.invoice-field-card'));
    }

    function rowOf(section) {
        return section.closest('tr, .mobile-view-row');
    }

    function update(section) {
        const cards = cardsOf(section);
        const count = cards.filter(complete).length;
        const done = cards.length > 0 && count === cards.length;
        const row = rowOf(section);
        if (!row) return;

        cards.forEach(function (card) {
            card.classList.toggle('verified', card.dataset.verified === 'true');
            card.classList.toggle('rejected', card.dataset.verified === 'false');
        });
        row.querySelectorAll('.invoice-action-counter').forEach(function (el) {
            el.textContent = count + '/' + cards.length;
        });
        row.querySelectorAll('.invoice-progress-bar').forEach(function (el) {
            el.style.width = (cards.length ? count / cards.length * 100 : 0) + '%';
            el.classList.toggle('bg-green-500', done);
            el.classList.toggle('bg-amber-400', !done);
        });
        row.querySelectorAll('.invoice-status-complete').forEach(function (el) {
            el.classList.toggle('hidden', !done);
        });
        row.querySelectorAll('.invoice-status-pending, .invoice-lock-msg').forEach(function (el) {
            el.classList.toggle('hidden', done);
        });
        row.querySelectorAll('.truck-clear-report').forEach(function (form) {
            form.classList.toggle('hidden', !done);
        });
        row.querySelectorAll('.invoice-gated').forEach(function (details) {
            details.classList.toggle('hidden', !done);
            details.inert = !done;
            details.setAttribute('aria-hidden', String(!done));
        });
        row.querySelectorAll('.toggle-details, .api-toggle-details').forEach(function (button) {
            button.disabled = !done;
            button.setAttribute('aria-disabled', String(!done));
        });
        row.querySelectorAll('.small-mark-deducted-submit').forEach(function (button) {
            button.disabled = !done;
            button.setAttribute('aria-disabled', String(!done));
        });
    }

    function init(scope) {
        (scope || document).querySelectorAll('.small-user-invoice .invoice-verify-section').forEach(update);
    }

    window.SmallTruckUserInvoices = { init: init };
    init(document);

    $(document).on('input', '.small-user-invoice .invoice-verify-section .invoice-zero-reason', function () {
        const card = this.closest('.invoice-field-card');
        const section = this.closest('.invoice-verify-section');
        card.dataset.reason = this.value.trim();
        card.dataset.verified = card.dataset.reason ? 'false' : '';
        update(section);
    });

    $(document).on('change', '.small-user-invoice .invoice-verify-section .invoice-verify-check', function () {
        const check = this;
        const card = check.closest('.invoice-field-card');
        const section = check.closest('.invoice-verify-section');
        const previous = card.dataset.verified;

        if (check.checked && check.dataset.action === 'reject') {
            const reason = window.prompt('សូមបញ្ចូលមូលហេតុ (Reason):', card.dataset.reason || '');
            if (!reason || !reason.trim()) {
                card.querySelectorAll('.invoice-verify-check').forEach(function (input) {
                    input.checked = previous === (input.dataset.action === 'approve' ? 'true' : 'false');
                });
                return;
            }
            card.dataset.reason = reason.trim();
        } else {
            card.dataset.reason = '';
        }

        card.dataset.verified = check.checked ? String(check.dataset.action === 'approve') : '';
        card.querySelectorAll('.invoice-verify-check').forEach(function (input) {
            input.checked = card.dataset.verified === (input.dataset.action === 'approve' ? 'true' : 'false');
        });
        const rejectLabel = card.querySelector('.reject-label');
        if (rejectLabel) rejectLabel.title = card.dataset.reason;
        update(section);
    });

    $(document).on('click', '.small-mark-deducted-submit', function () {
        const button = this;
        if (button.disabled) return;
        const $row = $(button).closest('tr, .mobile-view-row');
        const section = $row.find('.invoice-verify-section')[0];
        if (!section) return;
        const cards = cardsOf(section);
        if (!cards.length || !cards.every(complete)) {
            update(section);
            return;
        }

        const fields = cards.map(function (card) {
            return {
                field: card.dataset.field,
                verified: card.dataset.verified === 'true',
                reason: card.dataset.reason || null
            };
        });
        const $controls = $(section).find('input, textarea');
        $controls.prop('disabled', true);
        button.disabled = true;
        const label = button.innerHTML;
        button.textContent = 'Saving invoice verification…';

        const headers = { 'Content-Type': 'application/json', 'X-Requested-With': 'XMLHttpRequest' };
        const token = $('meta[name="_csrf"]').attr('content');
        const header = $('meta[name="_csrf_header"]').attr('content');
        if (token && header) headers[header] = token;

        $.ajax({
            url: '/api/small-truck-invoices/verify-all',
            method: 'POST',
            contentType: 'application/json',
            dataType: 'json',
            headers: headers,
            data: JSON.stringify({ invoiceId: Number(button.dataset.invoiceId), fields: fields })
        }).done(function (result) {
            if (!result || !result.success || !result.allActioned) {
                window.alert('Complete invoice verification before marking deduction.');
                $controls.prop('disabled', false);
                button.innerHTML = label;
                update(section);
                return;
            }
            if (window.UserRecordAjax) {
                window.UserRecordAjax.executeActionUrl(button.dataset.deductionUrl, $row);
            } else {
                window.location.href = button.dataset.deductionUrl;
            }
        }).fail(function () {
            window.alert('Unable to save invoice verification. Please try again.');
            $controls.prop('disabled', false);
            button.innerHTML = label;
            update(section);
        });
    });
});
