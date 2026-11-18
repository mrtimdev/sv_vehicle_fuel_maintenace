jQuery(function ($) {
    function csrfHeaders() {
        const token = $('meta[name="_csrf"]').attr('content');
        const name = $('meta[name="_csrf_header"]').attr('content');
        const headers = { 'X-Requested-With': 'XMLHttpRequest' };
        if (token && name) headers[name] = token;
        return headers;
    }

    $(document).on('click', '.maintenance-garage-notify', function () {
        const button = this;
        if (button.disabled) return;
        const $panel = $(button).closest('.maintenance-operation-panel');
        const recordKey = $panel.attr('data-maintenance-record');
        const $panels = $('.maintenance-operation-panel').filter(function () {
            return $(this).attr('data-maintenance-record') === recordKey;
        });
        const $buttons = $panels.find('.maintenance-garage-notify').not('.is-notified');
        const labels = new Map();
        $buttons.each(function () {
            labels.set(this, $(this).find('span').text());
            this.disabled = true;
            $(this).find('span').text(this.dataset.sending);
        });

        const $result = $panel.find('.maintenance-operation-result');
        $result.prop('hidden', true);
        let notified = false;

        $.ajax({
            url: button.dataset.url,
            method: 'POST',
            dataType: 'json',
            headers: csrfHeaders()
        }).done(function (data) {
            notified = data && data.notified === true;
            $panels.each(function () {
                $(this).find('.maintenance-operation-arrival')
                    .text(data.arrival || '')
                    .prop('hidden', false);
            });
            $result.text(data.message || '').prop('hidden', false);
        }).fail(function (xhr) {
            const msg = (xhr.responseJSON && xhr.responseJSON.message) || button.dataset.failed;
            $result.text(msg).prop('hidden', false);
        }).always(function () {
            $buttons.each(function () {
                this.disabled = notified;
                $(this).toggleClass('is-notified', notified);
                $(this).find('span').text(notified ? this.dataset.notified : labels.get(this));
                if (notified) {
                    $(this).find('i').attr('class', 'fas fa-check-circle');
                }
            });
        });
    });
});
