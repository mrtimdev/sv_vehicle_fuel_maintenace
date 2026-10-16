document.addEventListener('DOMContentLoaded', () => {
    const dialog = document.getElementById('truck-record-details-dialog');
    const body = document.getElementById('truck-details-body');
    if (!dialog || !body) return;
    let request;
    let opener;
    let actionTrigger;
    let previousOverflow;
    function message(text, retryUrl) {
        body.replaceChildren();
        const status = document.createElement('p');
        status.className = 'truck-details-message';
        status.textContent = text;
        body.append(status);
        if (retryUrl) {
            const retry = document.createElement('button');
            retry.type = 'button'; retry.className = 'truck-details-retry'; retry.textContent = 'Try again';
            retry.addEventListener('click', () => load(retryUrl)); body.append(retry);
        }
    }
    async function load(url) {
        request?.abort();
        const current = new AbortController(); request = current;
        body.setAttribute('aria-busy', 'true');
        message('Loading record details…');
        try {
            const response = await fetch(url, {signal: current.signal, headers: {'X-Requested-With': 'XMLHttpRequest'}});
            if (!response.ok || response.redirected) throw new Error(response.status === 404 ? 'This record is no longer available.' : 'Unable to load details. Please try again.');
            const html = await response.text();
            if (current.signal.aborted) return;
            body.innerHTML = html;
        } catch (error) {
            if (error.name !== 'AbortError') message(error.message, url);
        } finally {
            if (request === current) body.removeAttribute('aria-busy');
        }
    }
    document.addEventListener('click', event => {
        const trigger = event.target.closest('.truck-details-open');
        if (!trigger) {
            const action = event.target.closest('.action-dd-btn');
            if (action) actionTrigger = action;
            return;
        }
        opener = trigger.closest('#action-dropdown-panel') ? actionTrigger || trigger : trigger;
        if (!dialog.open) { previousOverflow = document.body.style.overflow; dialog.showModal(); document.body.style.overflow = 'hidden'; }
        load(trigger.dataset.detailsUrl);
    });
    dialog.querySelector('[data-details-close]').addEventListener('click', () => dialog.close());
    dialog.addEventListener('click', event => {
        const rect = dialog.getBoundingClientRect();
        if (event.target === dialog && (event.clientX < rect.left || event.clientX > rect.right || event.clientY < rect.top || event.clientY > rect.bottom)) dialog.close();
    });
    dialog.addEventListener('close', () => {
        request?.abort(); document.body.style.overflow = previousOverflow || '';
        if (opener?.isConnected) opener.focus();
    });
});
