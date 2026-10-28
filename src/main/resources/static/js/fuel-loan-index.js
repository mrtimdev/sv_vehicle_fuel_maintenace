/* Fuel Loans AJAX lifecycle: pagination, filtering, checkboxes, Excel export, and bulk delete */
jQuery(function ($) {
    const root = $('[data-fuel-loan-index]');
    if (!root.length) return;
    const base = root.attr('data-base') || '/fuel-loans';
    const results = $('#fuel-loan-results');
    const selected = new Map();
    let current = new URL(location.href);
    let request, generation = 0, loading = false, mutating = false, exporting = false;

    const csrf = () => {
        const token = $('meta[name="_csrf"]').attr('content');
        const name = $('meta[name="_csrf_header"]').attr('content');
        return token && name ? { [name]: token } : {};
    };

    function message(text, error = false) {
        const msg = $('#fuel-loan-message');
        if (!text) {
            msg.empty().attr('class', '');
            return;
        }
        msg.text(text).attr('class', 'truck-index-message' + (error ? ' truck-index-error' : ''));
    }

    function errorMessage(xhr, fallback) {
        return xhr.responseJSON?.message || xhr.responseJSON?.detail || xhr.responseJSON?.error || fallback;
    }

    function updateSelection() {
        const rows = results.find('.fuel-loan-select-row');
        let checked = 0, protectedCount = 0;
        selected.forEach((canDelete) => {
            if (!canDelete) protectedCount++;
        });

        rows.each(function () {
            const on = selected.has(this.value);
            this.checked = on;
            if (on) checked++;
            $(this).closest('tr').toggleClass('truck-row-selected bg-blue-50 dark:bg-gray-700', on);
        });

        root.find('.fuel-loan-select-page')
            .prop('checked', rows.length > 0 && checked === rows.length)
            .prop('indeterminate', checked > 0 && checked < rows.length)
            .prop('disabled', loading || !rows.length || mutating);

        $('#fuel-loan-selection-count').text(
            `${selected.size} selected${protectedCount ? ' · ' + protectedCount + ' protected from deletion' : ''}`
        );
        $('#fuel-loan-clear-selection').prop('disabled', !selected.size || mutating);
        $('#fuel-loan-delete-selected')
            .prop('disabled', !selected.size || protectedCount > 0 || loading || mutating)
            .attr('title', protectedCount ? 'Unselect protected records before deleting.' : 'Delete selected records');

        const totalRecords = Number(results.attr('data-total') || 0);
        $('#fuel-loan-export').prop(
            'disabled',
            loading || exporting || mutating || ($('#fuel-loan-export-scope').val() === 'selected' ? !selected.size : totalRecords === 0)
        );
    }

    function skeleton() {
        const table = results.find('.sticky-table').first();
        if (table.length) {
            const headings = table.find('thead tr').first().children('th');
            const columns = headings.toArray().reduce((sum, cell) => sum + (cell.colSpan || 1), 0) || 11;
            const cells = Array.from({ length: columns }, () => '<td><span class="truck-cell-placeholder"></span></td>').join('');
            table.children('tbody').attr('class', 'truck-table-loading').html(('<tr aria-hidden="true">' + cells + '</tr>').repeat(6));
            results.find('.sticky-table-wrap').attr('aria-busy', 'true');
        } else {
            results.html('<div class="truck-index-skeleton" role="status"><span>Loading fuel loan records…</span>' + '<div></div>'.repeat(6) + '</div>');
        }
    }

    function restoreFilters(url) {
        $('#filterContent [name]').each(function () {
            const value = url.searchParams.get(this.name) || '';
            if (this._flatpickr) {
                this._flatpickr.setDate(value || null, false, 'M d, Y');
            } else {
                $(this).val(value);
            }
        });
    }

    function load(url = current, historyMode = 'replace', reset = false) {
        const target = new URL(url, location.origin);
        ['export', 'all'].forEach(key => target.searchParams.delete(key));
        target.pathname = base;
        if (reset) selected.clear();

        const ticket = ++generation;
        request?.abort();
        loading = true;
        skeleton();
        results.attr('aria-busy', 'true');
        updateSelection();

        request = $.ajax({
            url: base + '/data' + target.search,
            dataType: 'html',
            headers: { 'X-Requested-With': 'XMLHttpRequest' }
        }).done(function (html) {
            if (ticket !== generation) return;
            const nodes = $($.parseHTML(html, document, false));
            const fragment = nodes.filter('#fuel-loan-results').add(nodes.find('#fuel-loan-results')).first();
            if (!fragment.length) {
                message('Your session may have expired. Please refresh the page.', true);
                results.empty();
                return;
            }
            results.empty().append(fragment.contents());
            ['data-page', 'data-pages', 'data-size', 'data-total'].forEach(name => {
                results.attr(name, fragment.attr(name));
            });

            results.find('.fuel-loan-select-row').each(function () {
                if (selected.has(this.value)) {
                    selected.set(this.value, $(this).attr('data-can-delete') === 'true');
                }
            });

            target.searchParams.set('page', results.attr('data-page') || '0');
            target.searchParams.set('size', results.attr('data-size') || '20');
            current = target;

            if (historyMode === 'push' && location.pathname + location.search !== target.pathname + target.search) {
                history.pushState(null, '', target.pathname + target.search);
            } else if (historyMode !== 'none') {
                history.replaceState(null, '', target.pathname + target.search);
            }
            restoreFilters(target);
        }).fail(function (xhr, status) {
            if (status === 'abort' || ticket !== generation) return;
            results.empty().append(
                $('<p class="p-6 text-center text-red-600 dark:text-red-400">').text(
                    errorMessage(xhr, 'Unable to load fuel loan records. Please try again.')
                ),
                $('<div class="text-center pb-6">').append(
                    $('<button type="button" class="truck-bulk-button truck-bulk-export">Retry</button>').on('click', () => load(target, historyMode))
                )
            );
        }).always(function () {
            if (ticket === generation) {
                loading = false;
                results.attr('aria-busy', 'false');
                updateSelection();
            }
        });
        return request;
    }

    // Row selection
    root.on('change', '.fuel-loan-select-row', function () {
        if (this.checked) {
            selected.set(this.value, $(this).attr('data-can-delete') === 'true');
        } else {
            selected.delete(this.value);
        }
        updateSelection();
    });

    // Page selection
    root.on('change', '.fuel-loan-select-page', function () {
        const on = this.checked;
        results.find('.fuel-loan-select-row').each(function () {
            if (on) {
                selected.set(this.value, $(this).attr('data-can-delete') === 'true');
            } else {
                selected.delete(this.value);
            }
        });
        updateSelection();
    });

    $('#fuel-loan-clear-selection').on('click', function () {
        selected.clear();
        updateSelection();
    });

    $('#fuel-loan-export-scope').on('change', updateSelection);

    // Filters form submit
    root.on('submit', '#filterContent', function (event) {
        event.preventDefault();
        const url = new URL(base, location.origin);
        url.search = new URLSearchParams($(this).serialize());
        url.searchParams.set('page', '0');
        if (!url.searchParams.has('size')) {
            url.searchParams.set('size', current.searchParams.get('size') || '20');
        }
        load(url, 'push', true);
    });

    // Reset filters
    root.on('click', '.truck-filter-reset', function (event) {
        event.preventDefault();
        const url = new URL(base, location.origin);
        url.searchParams.set('page', '0');
        url.searchParams.set('size', current.searchParams.get('size') || '20');
        $('#filterContent')[0]?.reset();
        restoreFilters(url);
        load(url, 'push', true);
    });

    // Page size dropdown change
    root.on('change', '[data-fuel-loan-page-size]', function () {
        const sizeVal = $(this).val();
        const url = new URL(current, location.origin);
        url.searchParams.set('size', sizeVal);
        url.searchParams.set('page', '0');
        load(url, 'push');
    });

    // Toggle filter panel
    root.on('click', '#toggleFilter', function (event) {
        event.preventDefault();
        $('#filterContent').stop(true, true).slideToggle(200);
    });

    // Pagination links click (interception)
    results.on('click', 'a', function (event) {
        const href = $(this).attr('href');
        if (!href) return;
        const url = new URL(href, location.origin);
        if (url.origin !== location.origin) return;
        if (url.pathname === base || url.pathname === base + '/') {
            event.preventDefault();
            load(url, 'push');
        }
    });

    // Bulk delete
    function deleteRecords(ids) {
        if (mutating || !ids.length) return;
        const promptText = `Delete ${ids.length} selected fuel loan record${ids.length === 1 ? '' : 's'}? This action cannot be undone.`;
        if (!window.confirm(promptText)) return;

        mutating = true;
        updateSelection();
        message('Deleting selected records…');

        $.ajax({
            url: base + '/ajax/delete',
            method: 'POST',
            contentType: 'application/json',
            data: JSON.stringify({ ids }),
            headers: csrf()
        }).done(function (data) {
            ids.forEach(id => selected.delete(String(id)));
            message(data.message || 'Records deleted successfully.');
            load();
        }).fail(function (xhr) {
            message(errorMessage(xhr, 'Unable to delete records. Refresh the list before retrying.'), true);
        }).always(function () {
            mutating = false;
            updateSelection();
        });
    }

    $('#fuel-loan-delete-selected').on('click', () => deleteRecords([...selected.keys()].map(Number)));

    // Excel Export Progress and Download
    function exportProgress(percent, text) {
        $('#export-progress-bar')
            .css('width', percent == null ? '100%' : percent + '%')
            .toggleClass('truck-export-working', percent == null);
        $('#export-progress-pct').text(percent == null ? 'Working…' : Math.round(percent) + '%');
        $('#export-modal-status').text(text);
        if (percent != null) {
            $('#export-circle').css('stroke-dashoffset', 213.6 - (213.6 * percent / 100));
        }
    }

    $('#fuel-loan-export').on('click', function () {
        if (exporting || loading) return;
        exporting = true;
        updateSelection();
        $('#export-progress-modal').removeClass('hidden');
        exportProgress(null, 'Preparing filtered fuel loan records…');

        const params = new URLSearchParams(current.search);
        params.set('scope', $('#fuel-loan-export-scope').val());
        let nativeXhr;

        $.ajax({
            url: base + '/ajax/export?' + params.toString(),
            method: 'POST',
            contentType: 'application/json',
            data: JSON.stringify({ ids: [...selected.keys()].map(Number) }),
            headers: csrf(),
            xhrFields: { responseType: 'blob' },
            xhr: function () {
                const xhr = $.ajaxSettings.xhr();
                nativeXhr = xhr;
                xhr.addEventListener('progress', event => {
                    if (event.lengthComputable) {
                        exportProgress((event.loaded / event.total) * 100, 'Downloading Excel file…');
                    }
                });
                return xhr;
            }
        }).done(function (blob, _, xhr) {
            if (!(blob instanceof Blob) || blob.type.includes('text/html')) {
                message('Export failed. Please sign in again if your session expired.', true);
                return;
            }
            const disposition = xhr.getResponseHeader('Content-Disposition') || '';
            const match = disposition.match(/filename="?([^";]+)"?/i);
            const anchor = document.createElement('a');
            const objectUrl = URL.createObjectURL(blob);
            anchor.href = objectUrl;
            anchor.download = match ? match[1] : 'fuel_loans_report.xlsx';
            document.body.appendChild(anchor);
            anchor.click();
            anchor.remove();
            window.setTimeout(() => URL.revokeObjectURL(objectUrl), 1000);
            exportProgress(100, 'Download ready.');
            message('Excel export ready.');
        }).fail(async function () {
            let text = 'Unable to export records. Please try again.';
            try {
                const body = JSON.parse(await nativeXhr.response.text());
                text = body.message || body.detail || text;
            } catch (_) {}
            message(text, true);
        }).always(function () {
            exporting = false;
            updateSelection();
            $('#export-progress-modal').addClass('hidden');
        });
    });

    window.addEventListener('popstate', () => {
        const url = new URL(location.href);
        restoreFilters(url);
        load(url, 'none', true);
    });

    // Initial AJAX load
    load(current);
});
