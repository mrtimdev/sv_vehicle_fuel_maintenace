document.addEventListener('DOMContentLoaded', () => {
    const main = document.getElementById('main-content');
    const align = () => {
        const pagination = document.querySelector('.truck-record-pagination');
        if (!pagination) return;
        pagination.style.setProperty('--record-pagination-left', `${Math.max(0, main?.getBoundingClientRect().left || 0)}px`);
    };
    window.TruckRecordPagination = { align };

    if (main) {
        new ResizeObserver(align).observe(main);
        main.addEventListener('transitionend', align);
    }
    window.addEventListener('resize', align, { passive: true });
    align();

    document.addEventListener('click', event => {
        const button = event.target.closest('.truck-record-back-top');
        if (!button) return;
        const behavior = window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth';
        window.scrollTo({ top: 0, behavior });
        document.documentElement.scrollTo?.({ top: 0, behavior });
        document.body.scrollTo?.({ top: 0, behavior });
    });
});
