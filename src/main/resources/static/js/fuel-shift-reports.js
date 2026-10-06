(() => {
    const page = document.querySelector('.fs-reports-page');
    if (!page) return;
    if (window.jQuery?.fn?.select2) {
        window.jQuery(page).find('.fs-report-select').each(function () {
            window.jQuery(this).select2({width: '100%', dropdownParent: window.jQuery(this).parent()});
        });
    }
    if (window.flatpickr) {
        page.querySelectorAll('.fs-report-date').forEach(input => {
            window.flatpickr(input, {dateFormat: 'Y-m-d', allowInput: true});
        });
    }
})();
