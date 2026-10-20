(() => {
    const modal = document.getElementById('destination-details-modal');
    const content = document.getElementById('destination-details-content');
    if (!modal || !content) return;
    let request;
    let trigger;
    function close() { request?.abort(); modal.close(); trigger?.focus(); }
    modal.querySelector('[data-close-destination-details]').addEventListener('click', close);
    modal.addEventListener('cancel', () => request?.abort());
    modal.addEventListener('click', event => { if (event.target === modal) { const r = modal.getBoundingClientRect(); if (event.clientX < r.left || event.clientX > r.right || event.clientY < r.top || event.clientY > r.bottom) close(); } });
    document.addEventListener('click', async event => {
        const button = event.target.closest('.destination-details-trigger');
        if (!button) return;
        trigger = button;
        request?.abort();
        const active = new AbortController();
        request = active;
        content.textContent = 'Loading record details…';
        content.classList.add('destination-details-loading');
        content.setAttribute('aria-busy', 'true');
        if (!modal.open) modal.showModal();
        try {
            const response = await fetch(`/destinations/${encodeURIComponent(button.dataset.id)}/details`, { signal: active.signal, headers: { 'X-Requested-With': 'XMLHttpRequest' } });
            if (!response.ok || response.redirected) throw new Error('Unable to load details. Please refresh and try again.');
            const html = await response.text();
            if (request !== active || active.signal.aborted) return;
            content.innerHTML = html;
        } catch (error) {
            if (error.name !== 'AbortError' && request === active) content.textContent = error.message;
        } finally {
            if (request === active) { content.classList.remove('destination-details-loading'); content.setAttribute('aria-busy', 'false'); }
        }
    });
})();
