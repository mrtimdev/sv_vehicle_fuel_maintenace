document.addEventListener('DOMContentLoaded', () => {
    const table = document.querySelector('.ds-table');
    if (!table) return;
    const actions = table.querySelector('thead .ds-actions');
    const scroll = table.closest('.ds-table-scroll');
    if (actions && scroll) {
        const update = () => scroll.style.setProperty('--ds-actions-width', `${actions.getBoundingClientRect().width}px`);
        new ResizeObserver(update).observe(actions);
        update();
    }
});
