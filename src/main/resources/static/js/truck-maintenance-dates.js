(() => {
    const init = (scope = document) => {
        if (typeof window.flatpickr !== 'function') return;
        scope.querySelectorAll('input.maintenance-date').forEach(input => {
            if (input._flatpickr) return;
            window.flatpickr(input, {
                dateFormat:'Y-m-d',allowInput:true,disableMobile:true,
                static:!!input.closest('dialog'),
                onReady:(_, __, instance) => {instance.input.setAttribute('placeholder','YYYY-MM-DD');}
            });
        });
    };
    window.MaintenanceDates = {init};
    document.addEventListener('DOMContentLoaded',() => init());
})();
