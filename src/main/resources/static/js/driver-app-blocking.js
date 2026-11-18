jQuery(function ($) {
    function csrfHeaders() {
        const token = $('meta[name="_csrf"]').attr('content');
        const header = $('meta[name="_csrf_header"]').attr('content');
        return token && header ? { [header]: token } : {};
    }

    function initTruckSelect(root) {
        const $truck = $(root).find('#driver-truck');
        if ($truck.length && $.fn.select2) {
            const $parent = $truck.closest('dialog');
            $truck.select2({
                dropdownParent: $parent.length ? $parent : $(document.body),
                width: '100%',
                placeholder: 'Search by license plate',
                allowClear: true,
                ajax: {
                    url: $truck.data('url'),
                    dataType: 'json',
                    delay: 250,
                    data: function (params) {
                        return { q: params.term || '', page: params.page || 1 };
                    },
                    processResults: function (data) {
                        return data;
                    }
                }
            });
        }
    }

    initTruckSelect(document);

    const dialog = document.getElementById('driver-status-dialog');
    const content = document.getElementById('driver-dialog-content');
    let dialogRequest = null;
    let listRequest = null;

    function clearContent() {
        if (!content) return;
        const $truck = $(content).find('#driver-truck');
        if ($truck.length && $.fn.select2 && $truck.hasClass('select2-hidden-accessible')) {
            $truck.select2('destroy');
        }
        $(content).find('input.maintenance-date').each(function () {
            this._flatpickr?.destroy();
        });
        $(content).empty();
    }

    function extractAjaxError(xhr, fallback) {
        if (xhr.responseJSON && xhr.responseJSON.message) {
            return xhr.responseJSON.message;
        }
        if (xhr.status === 200 || xhr.status === 0) {
            return 'Your session has expired. Refresh and sign in again.';
        }
        return fallback;
    }

    function loadList(url, pushHistory) {
        const $panel = $('.driver-record-panel');
        if (!$panel.length) {
            window.location.href = url;
            return;
        }
        const $error = $('#driver-list-error');
        $error.prop('hidden', true);
        if (listRequest) listRequest.abort();
        listRequest = $.ajax({
            url: url,
            method: 'GET',
            dataType: 'html',
            cache: false
        }).done(function (html) {
            const $parsed = $('<div>').append($.parseHTML(html, document, false));
            const $nextPanel = $parsed.find('.driver-record-panel');
            if (!$nextPanel.length) {
                window.location.href = url;
                return;
            }
            $panel.replaceWith($nextPanel);
            const $nextCount = $parsed.find('.hero-record-count');
            if ($nextCount.length) {
                $('.hero-record-count').replaceWith($nextCount);
            }
            const $nextFilters = $parsed.find('form.filters');
            if ($nextFilters.length) {
                $('form.filters').replaceWith($nextFilters);
            }
            if (pushHistory && window.history && window.history.pushState) {
                window.history.pushState(null, '', url);
            }
        }).fail(function (xhr, status) {
            if (status === 'abort') return;
            $error.text(extractAjaxError(xhr, 'Unable to load records. Refresh and try again.')).prop('hidden', false);
        });
    }

    if (dialog && content) {
        dialog.addEventListener('close', function () {
            if (dialogRequest) dialogRequest.abort();
            clearContent();
        });

        $(document).on('click', '[data-driver-close]', function () {
            dialog.close();
        });

        $(document).on('click', '[data-driver-details], [data-driver-new], [data-driver-edit]', function (event) {
            event.preventDefault();
            const $button = $(this);
            const title = $button.is('[data-driver-new]')
                ? 'New blocking record'
                : $button.is('[data-driver-edit]')
                    ? 'Edit blocking record'
                    : 'Status & history';
            $('#driver-dialog-title').text(title);
            if (dialogRequest) dialogRequest.abort();
            clearContent();
            $(content).text('Loading…');
            if (!dialog.open) dialog.showModal();

            dialogRequest = $.ajax({
                url: $button.attr('data-url'),
                method: 'GET',
                dataType: 'html',
                cache: false
            }).done(function (html) {
                const nodes = $.parseHTML(html, document, false);
                const $probe = $('<div>').append(nodes);
                if (!$probe.find('#driver-create-form, #driver-status-form').length) {
                    $(content).text('Unable to load this record. Refresh and try again.');
                    return;
                }
                $(content).empty().append($probe.contents());
                initTruckSelect(content);
                window.MaintenanceDates?.init(content);
            }).fail(function (xhr, status) {
                if (status === 'abort') return;
                $(content).text(extractAjaxError(xhr, 'Unable to load this record. Refresh and try again.'));
            });
        });
    }

    $(document).on('submit', '[data-driver-delete]', function (event) {
        event.preventDefault();
        const form = this;
        const $form = $(form);
        if (!window.confirm('Delete the blocking record for ' + $form.attr('data-truck') + ' and its entire status history? This cannot be undone.')) {
            return;
        }
        const $button = $form.find('button');
        const $error = $('#driver-list-error');
        $button.prop('disabled', true);
        $error.prop('hidden', true);

        $.ajax({
            url: form.action,
            method: 'POST',
            data: $form.serialize(),
            dataType: 'json',
            headers: csrfHeaders()
        }).done(function () {
            loadList(window.location.href, false);
        }).fail(function (xhr) {
            $error.text(extractAjaxError(xhr, 'Unable to delete this record.')).prop('hidden', false);
            $button.prop('disabled', false);
        });
    });

    $(document).on('submit', '#driver-status-form, #driver-create-form', function (event) {
        event.preventDefault();
        const form = this;
        const $form = $(form);
        const $error = $form.find('[data-driver-error]');
        const $submit = $form.find('[type="submit"]');
        $error.prop('hidden', true);

        if (!$.trim(form.elements.reason.value)) {
            $error.text('Enter a reason.').prop('hidden', false);
            return;
        }

        const ajaxUrl = $form.attr('data-ajax-url') || form.action;
        const inDialog = dialog && dialog.open && $.contains(dialog, form);
        $submit.prop('disabled', true);

        $.ajax({
            url: ajaxUrl,
            method: 'POST',
            data: $form.serialize(),
            dataType: 'json',
            headers: csrfHeaders()
        }).done(function () {
            if (inDialog) {
                dialog.close();
                loadList(window.location.href, false);
            } else {
                window.location.href = '/driver-app-blocking';
            }
        }).fail(function (xhr) {
            $error.text(extractAjaxError(xhr, 'Unable to save. Refresh and try again.')).prop('hidden', false);
            $submit.prop('disabled', false);
        });
    });

    $(document).on('submit', '.driver-blocking form.filters', function (event) {
        event.preventDefault();
        const $form = $(this);
        const query = $form.serialize();
        const base = $form.attr('action') || '/driver-app-blocking';
        loadList(query ? base + '?' + query : base, true);
    });

    $(document).on('click', '.driver-blocking .maintenance-filter-actions a', function (event) {
        event.preventDefault();
        loadList($(this).attr('href'), true);
    });

    $(document).on('click', '.driver-blocking form.driver-pagination-form button[type="submit"][name="page"]', function () {
        $(this).closest('form').data('clicked-page', $(this).val());
    });

    $(document).on('submit', '.driver-blocking form.driver-pagination-form', function (event) {
        event.preventDefault();
        const $form = $(this);
        const page = $form.data('clicked-page');
        $form.removeData('clicked-page');
        let query = $form.serialize();
        if (page !== undefined && page !== null && page !== '') {
            query = (query ? query + '&' : '') + 'page=' + encodeURIComponent(page);
        }
        const base = $form.attr('action') || '/driver-app-blocking';
        loadList(query ? base + '?' + query : base, true);
    });

    if ($('.driver-record-panel').length) {
        window.addEventListener('popstate', function () {
            loadList(window.location.href, false);
        });

        let wsTimer = null;
        function connectDriverAppWs() {
            if (typeof window.SockJS !== 'function' || typeof window.Stomp === 'undefined') return;
            const socket = new window.SockJS('/ws');
            const client = window.Stomp.over(socket);
            client.debug = null;
            client.connect({}, function () {
                client.subscribe('/topic/truck-status-updates', function (frame) {
                    try {
                        const payload = JSON.parse(frame.body || '{}');
                        if (payload.type !== 'DRIVER_APP_BLOCKING') return;
                    } catch (e) {
                        return;
                    }
                    clearTimeout(wsTimer);
                    wsTimer = setTimeout(function () {
                        loadList(window.location.href, false);
                    }, 250);
                });
            }, function () {
                setTimeout(connectDriverAppWs, 5000);
            });
        }
        connectDriverAppWs();
    }
});
