jQuery(function ($) {
    const $results = $('#user-record-results');
    if (!$results.length) return;

    const basePath = $results.attr('data-base-path') || window.location.pathname;
    let listRequest = null;
    let toastTimer = null;
    let realtimeTimer = null;

    function csrfHeaders() {
        const token = $('meta[name="_csrf"]').attr('content');
        const header = $('meta[name="_csrf_header"]').attr('content');
        const headers = { 'X-Requested-With': 'XMLHttpRequest' };
        if (token && header) headers[header] = token;
        return headers;
    }

    function showToast(message, isError) {
        let $toast = $('#user-record-realtime-toast');
        if (!$toast.length) {
            $toast = $('<div id="user-record-realtime-toast" class="user-record-toast" role="status" aria-live="polite" hidden></div>');
            $('body').append($toast);
        }
        $toast.toggleClass('is-error', !!isError)
            .html('<i class="fas ' + (isError ? 'fa-exclamation-circle' : 'fa-bolt') + '" aria-hidden="true"></i><span></span>');
        $toast.find('span').text(message);
        $toast.prop('hidden', false);
        clearTimeout(toastTimer);
        toastTimer = setTimeout(function () {
            $toast.prop('hidden', true);
        }, 4000);
    }

    function renderSkeleton() {
        const isDesktop = $results.attr('data-desktop') === 'true';
        if (isDesktop) {
            let rows = '';
            for (let i = 0; i < 6; i++) {
                rows += '<div class="user-record-skeleton-row">'
                    + '<div class="user-record-shimmer user-record-shimmer-sm"></div>'
                    + '<div class="user-record-shimmer user-record-shimmer-md"></div>'
                    + '<div class="user-record-shimmer user-record-shimmer-sm"></div>'
                    + '<div class="user-record-shimmer user-record-shimmer-md"></div>'
                    + '<div class="user-record-shimmer user-record-shimmer-sm"></div>'
                    + '<div class="user-record-shimmer user-record-shimmer-lg"></div>'
                    + '</div>';
            }
            $results.html('<div class="rounded-lg overflow-hidden border border-gray-200 dark:border-gray-700" aria-busy="true" aria-label="Loading records">' + rows + '</div>');
        } else {
            let cards = '';
            for (let i = 0; i < 4; i++) {
                cards += '<div class="user-record-skeleton-card">'
                    + '<div class="flex justify-between items-center mb-4">'
                    + '<div class="user-record-shimmer user-record-shimmer-sm" style="width:72px"></div>'
                    + '<div class="user-record-shimmer user-record-shimmer-md" style="width:92px;border-radius:999px"></div>'
                    + '</div>'
                    + '<div class="grid grid-cols-2 gap-3 mb-4">'
                    + '<div class="user-record-shimmer user-record-shimmer-md"></div>'
                    + '<div class="user-record-shimmer user-record-shimmer-md"></div>'
                    + '</div>'
                    + '<div class="user-record-shimmer user-record-shimmer-lg mb-3"></div>'
                    + '<div class="user-record-shimmer user-record-shimmer-lg"></div>'
                    + '</div>';
            }
            $results.html('<div class="user-record-skeleton-list px-2" aria-busy="true" aria-label="Loading records">' + cards + '</div>');
        }
    }

    function loadRecords(url, pushHistory, options) {
        const opts = options || {};
        if (opts.silent && $results.find('[data-arrival-form]').length) return;
        if (listRequest) listRequest.abort();
        if (!opts.silent) {
            renderSkeleton();
        }
        $('nav.truck-record-pagination').addClass('is-ajax-sending');

        listRequest = $.ajax({
            url: url,
            method: 'GET',
            dataType: 'html',
            cache: false,
            headers: { 'X-Requested-With': 'XMLHttpRequest' }
        }).done(function (html) {
            const $parsed = $('<div>').append($.parseHTML(html, document, false));
            const $nextResults = $parsed.find('#user-record-results');
            if (!$nextResults.length) {
                window.location.href = url;
                return;
            }
            $('#user-record-results').html($nextResults.html());
            const $nextPagination = $parsed.find('nav.truck-record-pagination');
            if ($nextPagination.length) {
                $('nav.truck-record-pagination').replaceWith($nextPagination);
                window.TruckRecordPagination?.align();
            } else {
                $('nav.truck-record-pagination').removeClass('is-ajax-sending');
            }
            if (pushHistory && window.history && window.history.pushState) {
                window.history.pushState(null, '', url);
            }
            window.SmallTruckUserInvoices?.init(document);
        }).fail(function (xhr, status) {
            $('nav.truck-record-pagination').removeClass('is-ajax-sending');
            if (status === 'abort') return;
            showToast('Unable to load records. Please try again.', true);
        });
    }

    function executeActionUrl(url, $row) {
        if ($row && $row.length) $row.addClass('is-ajax-sending');
        return $.ajax({
            url: url,
            method: 'GET',
            dataType: 'html',
            cache: false,
            headers: { 'X-Requested-With': 'XMLHttpRequest' }
        }).done(function (html) {
            const $parsed = $('<div>').append($.parseHTML(html, document, false));
            const $nextResults = $parsed.find('#user-record-results');
            if (!$nextResults.length) {
                window.location.href = url;
                return;
            }
            const errMsg = $parsed.find('.bg-red-100[role="alert"]').first().text().trim();
            const okMsg = $parsed.find('.bg-green-100[role="alert"]').first().text().trim();
            $('#user-record-results').html($nextResults.html());
            const $nextPagination = $parsed.find('nav.truck-record-pagination');
            if ($nextPagination.length) {
                $('nav.truck-record-pagination').replaceWith($nextPagination);
                window.TruckRecordPagination?.align();
            }
            window.SmallTruckUserInvoices?.init(document);
            if (errMsg) showToast(errMsg, true);
            else if (okMsg) showToast(okMsg, false);
        }).fail(function () {
            if ($row && $row.length) $row.removeClass('is-ajax-sending');
            showToast('Request failed. Please try again.', true);
        });
    }

    window.UserRecordAjax = {
        reload: function (silent) {
            loadRecords(window.location.href, false, { silent: !!silent });
        },
        executeActionUrl: executeActionUrl,
        showToast: showToast,
        csrfHeaders: csrfHeaders
    };

    // Filter form submit
    $(document).on('submit', '#filterContent form', function (event) {
        event.preventDefault();
        const query = $(this).serialize() + '&size=' + encodeURIComponent($('#size').val());
        loadRecords(query ? basePath + '?' + query : basePath, true);
    });

    // Filter reset link
    $(document).on('click', '#filterContent a[href$="/user-record"]', function (event) {
        event.preventDefault();
        const $form = $('#filterContent form');
        $form.find('[name=noPending]').prop('checked', false);
        $form.find('input[type="text"], input[type="search"]').val('');
        loadRecords($(this).attr('href'), true);
    });

    // Page size selector
    $(document).on('change', 'select#size', function () {
        const params = new URLSearchParams(location.search);
        params.set('size', this.value);
        params.delete('page');
        params.delete('all');
        const query = params.toString();
        loadRecords(query ? basePath + '?' + query : basePath, true);
    });

    // Pagination links
    $(document).on('click', 'nav.truck-record-pagination a', function (event) {
        event.preventDefault();
        loadRecords($(this).attr('href'), true);
    });

    // Direct "Mark as Deducted" link (no invoice)
    $(document).on('click', '#user-record-results a[href*="/status/update"]', function (event) {
        event.preventDefault();
        const $link = $(this);
        const $row = $link.closest('tr, .mobile-view-row');
        executeActionUrl($link.attr('href'), $row);
    });

    // Undeduction request link
    $(document).on('click', '#user-record-results .undeduction-request', function (event) {
        event.preventDefault();
        const href = $(this).attr('href');
        const note = window.prompt('Enter request note:');
        if (note === null || !note.trim()) {
            window.alert('Request note is required.');
            return;
        }
        const $row = $(this).closest('tr, .mobile-view-row');
        executeActionUrl(href + '&requestNote=' + encodeURIComponent(note.trim()), $row);
    });

    // Delegated mobile card toggles (survive AJAX reloads)
    $(document).on('click', '#user-record-results .toggle-details', function () {
        if (this.disabled) return;
        const $card = $(this).closest('.mobile-view-row');
        const $section = $card.find('.toggle-section');
        const expanded = $(this).attr('aria-expanded') !== 'true';
        $section.stop(true, true).slideToggle(200);
        $card.find('.toggle-details').attr('aria-expanded', expanded ? 'true' : 'false');
        $card.find('.toggle-details .fa-chevron-down, .toggle-details .fa-chevron-up')
            .toggleClass('fa-chevron-down', !expanded)
            .toggleClass('fa-chevron-up', expanded);
    });

    $(document).on('click', '#user-record-results .api-toggle-details', function () {
        if (this.disabled) return;
        const $card = $(this).closest('.mobile-view-row');
        $card.find('.api-toggle-section').stop(true, true).slideToggle(200);
        $(this).find('i').toggleClass('fa-eye fa-eye-slash');
    });

    // Big-truck Mark as Deducted (invoice verify-all + deduction via jQuery Ajax)
    $(document).on('click', '#user-record-results .mark-deducted-submit', function () {
        const $btn = $(this);
        if ($btn.prop('disabled')) return;
        const invoiceId = $btn.data('invoice-id');
        const deductionUrl = $btn.attr('data-deduction-url');
        const $row = $btn.closest('tr, .mobile-view-row');
        const $section = $row.find('.invoice-verify-section');
        const $cards = $section.find('.invoice-field-card');

        const fields = [];
        let allActioned = true;
        $cards.each(function () {
            const $card = $(this);
            const reason = ($card.attr('data-reason') || '').trim();
            const v = $card.attr('data-verified');
            const complete = $card.attr('data-reason-only') === 'true'
                ? reason.length > 0
                : v === 'true' || (v === 'false' && reason.length > 0);
            if (!complete) {
                allActioned = false;
                return;
            }
            fields.push({
                field: $card.attr('data-field'),
                verified: v === 'true',
                reason: reason || null
            });
        });

        if (!allActioned || !fields.length || fields.length !== $cards.length) {
            window.alert('សូមបំពេញព័ត៌មានបុងដឹកទំនិញមុនពេលបន្ត');
            return;
        }

        const originalHtml = $btn.html();
        $btn.prop('disabled', true).addClass('opacity-50')
            .html('<i class="fa fa-spinner fa-spin mr-2"></i> កំពុងរក្សាទុក...');

        $.ajax({
            url: '/api/destination-invoices/verify-all',
            method: 'POST',
            contentType: 'application/json',
            dataType: 'json',
            headers: csrfHeaders(),
            data: JSON.stringify({ invoiceId: invoiceId, fields: fields })
        }).done(function (res) {
            if (res && res.success && res.allActioned) {
                executeActionUrl(deductionUrl, $row);
            } else {
                showToast('មិនអាចរក្សាទុកបាន (Save failed)', true);
                $btn.prop('disabled', false).removeClass('opacity-50').html(originalHtml);
            }
        }).fail(function () {
            showToast('បរាជ័យក្នុងការធ្វើបច្ចុប្បន្នភាព (Failed to update)', true);
            $btn.prop('disabled', false).removeClass('opacity-50').html(originalHtml);
        });
    });

    window.addEventListener('popstate', function () {
        const params = new URLSearchParams(location.search);
        $('#filterContent [name=noPending]').prop('checked', params.get('noPending') === 'true');
        $('#filterContent [name=query]').val(params.get('query') || '');
        $('#size').val(params.get('size') || '20');
        loadRecords(window.location.href, false);
    });

    // Real-time WebSocket updates for Truck Maintenance & DriverApp Blocking
    function connectWebSocket() {
        if (typeof window.SockJS !== 'function' || typeof window.Stomp === 'undefined') return;
        const socket = new window.SockJS('/ws');
        const client = window.Stomp.over(socket);
        client.debug = null;
        client.connect({}, function () {
            client.subscribe('/topic/truck-status-updates', function (frame) {
                let payload = {};
                try {
                    payload = JSON.parse(frame.body || '{}');
                } catch (e) {
                    payload = {};
                }
                const label = payload.type === 'DRIVER_APP_BLOCKING' ? 'DriverApp' : 'Truck Maintenance';
                const plate = payload.licensePlate ? payload.licensePlate + ' ' : '';
                const statusText = payload.status ? ' → ' + payload.status : '';
                showToast('Live update: ' + plate + '(' + label + statusText + ')', false);
                clearTimeout(realtimeTimer);
                realtimeTimer = setTimeout(function () {
                    loadRecords(window.location.href, false, { silent: true });
                }, 250);
            });
        }, function () {
            setTimeout(connectWebSocket, 5000);
        });
    }

    connectWebSocket();
});
