jQuery(function ($) {
    function csrfHeaders() {
        const token = $('meta[name="_csrf"]').attr('content');
        const header = $('meta[name="_csrf_header"]').attr('content');
        const headers = { 'X-Requested-With': 'XMLHttpRequest' };
        if (token && header) headers[header] = token;
        return headers;
    }

    $(document).on('submit', '.truck-clear-report', function (event) {
        const form = this;
        const $form = $(form);
        const $row = $form.closest('tr, .mobile-view-row');
        const $section = $row.find('.invoice-verify-section');
        if (!$section.length) {
            if (window.UserRecordAjax) {
                event.preventDefault();
                $row.addClass('is-ajax-sending');
                $.ajax({
                    url: form.action,
                    method: 'POST',
                    data: $form.serialize(),
                    headers: csrfHeaders()
                }).done(function () {
                    window.UserRecordAjax.reload(true);
                }).fail(function () {
                    $row.removeClass('is-ajax-sending');
                    window.UserRecordAjax.showToast('Unable to clear this record. Please try again.', true);
                });
            }
            return;
        }

        event.preventDefault();
        const $button = $form.find('button');
        if ($button.prop('disabled')) return;

        const $cards = $section.find('.invoice-field-card');
        const fields = [];
        let valid = $cards.length > 0;
        $cards.each(function () {
            const $card = $(this);
            const reason = ($card.attr('data-reason') || '').trim() || null;
            const verified = $card.attr('data-verified') === 'true';
            const ok = $card.attr('data-reason-only') === 'true'
                ? Boolean(reason)
                : verified || ($card.attr('data-verified') === 'false' && Boolean(reason));
            if (!ok) valid = false;
            fields.push({ field: $card.attr('data-field'), verified: verified, reason: reason });
        });

        if (!valid) {
            window.alert('Complete invoice verification before clearing this record.');
            return;
        }

        $button.prop('disabled', true);
        const $controls = $section.find('input, textarea');
        $controls.prop('disabled', true);
        $row.addClass('is-ajax-sending');

        $.ajax({
            url: $form.attr('data-verify-url'),
            method: 'POST',
            contentType: 'application/json',
            dataType: 'json',
            headers: csrfHeaders(),
            data: JSON.stringify({ invoiceId: Number($section.attr('data-invoice-id')), fields: fields })
        }).done(function (result) {
            if (!result || !result.success || !result.allActioned) {
                window.alert('Complete invoice verification before clearing this record.');
                $button.prop('disabled', false);
                $controls.prop('disabled', false);
                $row.removeClass('is-ajax-sending');
                return;
            }
            $.ajax({
                url: form.action,
                method: 'POST',
                data: $form.serialize(),
                headers: csrfHeaders()
            }).done(function () {
                if (window.UserRecordAjax) {
                    window.UserRecordAjax.reload(true);
                } else {
                    window.location.reload();
                }
            }).fail(function () {
                window.alert('Unable to clear this record. Please try again.');
                $button.prop('disabled', false);
                $controls.prop('disabled', false);
                $row.removeClass('is-ajax-sending');
            });
        }).fail(function () {
            window.alert('Unable to save invoice verification. Please try again.');
            $button.prop('disabled', false);
            $controls.prop('disabled', false);
            $row.removeClass('is-ajax-sending');
        });
    });
});
