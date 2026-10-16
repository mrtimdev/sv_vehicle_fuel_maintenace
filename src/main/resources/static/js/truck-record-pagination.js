document.addEventListener('DOMContentLoaded', () => {
    const pagination = document.querySelector('.truck-record-pagination');
    if (!pagination) return;
    const main = document.getElementById('main-content');
    const align = () => pagination.style.setProperty('--record-pagination-left', `${Math.max(0, main?.getBoundingClientRect().left || 0)}px`);
    if (main) {
        new ResizeObserver(align).observe(main);
        main.addEventListener('transitionend', align);
    }
    window.addEventListener('resize', align, {passive: true});
    align();
    pagination.querySelector('.truck-record-back-top').addEventListener('click', () => {
        const behavior = window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth';
        window.scrollTo({top: 0, behavior});
    });
});
