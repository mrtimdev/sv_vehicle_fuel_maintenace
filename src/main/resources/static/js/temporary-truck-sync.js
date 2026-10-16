(() => {
    function init() {
        const dialog = document.getElementById('temporary-sync-dialog');
        if (!dialog) return;
        const get = id => document.getElementById(id);
        const base = dialog.dataset.syncBase;
        const results = get('ts-results');
        const refresh = get('ts-refresh');
        let previewRequest;
        let requestVersion = 0;
        let saving = 0;
        let loading = false;
        let trigger;
        let pending = 0;
        let ready = 0;
        let done = 0;

        const element = (tag, className, text) => {
            const node = document.createElement(tag);
            if (className) node.className = className;
            if (text !== undefined && text !== null) node.textContent = String(text);
            return node;
        };
        const updateCounts = () => {
            get('ts-pending-count').textContent = pending;
            get('ts-match-count').textContent = ready;
            get('ts-done-count').textContent = done;
        };
        function requestError(status) {
            if (status === 409) return 'This match changed or was already used. Refresh matches to check again.';
            if (status === 404) return 'One of these records no longer exists. Refresh matches to check again.';
            if (status === 401 || status === 403) return 'Your session expired or access was denied. Reload the page and try again.';
            return 'Unable to complete the request. Please try again.';
        }
        async function readResponse(response) {
            if (!response.ok) {
                const error = new Error(requestError(response.status));
                error.status = response.status;
                throw error;
            }
            try { return await response.json(); }
            catch (_) { throw new Error('The server returned an unexpected response. Reload the page and try again.'); }
        }
        function updatePageRow(id) {
            const row = document.querySelector('[data-temporary-row="' + id + '"]');
            if (!row) return;
            const status = row.querySelector('[data-sync-status]');
            if (status) {
                status.textContent = 'DEDUCTED';
                status.className = 'ts-status-deducted';
            }
            const actions = row.querySelector('[data-sync-actions]');
            if (actions && actions.dataset.preserveActions !== 'true') {
                const disabledActions = ['Edit', 'Delete'].map(label => {
                    const button = element('button', 'ts-disabled-action', label);
                    button.type = 'button'; button.disabled = true;
                    button.setAttribute('aria-disabled', 'true');
                    button.title = label + ' is disabled for deducted entries';
                    return button;
                });
                actions.replaceChildren(...disabledActions);
            }
            if (actions && !actions.querySelector('.truck-details-open')) {
                const view = element('button', 'truck-details-open truck-details-linked-button', '');
                view.type = 'button';
                view.dataset.detailsUrl = base + '/' + id + '/company-details';
                view.setAttribute('aria-haspopup', 'dialog');
                view.setAttribute('aria-controls', 'truck-record-details-dialog');
                view.setAttribute('aria-label', 'View linked company truck record');
                view.title = 'View linked company truck record';
                const icon = element('i', 'fas fa-eye', '');
                icon.setAttribute('aria-hidden', 'true');
                view.append(icon);
                actions.prepend(view);
            }
        }
        async function deduct(match, card, button, error, badge, message) {
            if (button.disabled) return;
            button.disabled = true; button.textContent = 'Saving…';
            error.hidden = true;
            saving++; refresh.disabled = true;
            const headers = { 'Content-Type': 'application/x-www-form-urlencoded', 'Accept': 'application/json' };
            const csrfHeader = document.querySelector('meta[name="_csrf_header"]')?.content;
            const csrfToken = document.querySelector('meta[name="_csrf"]')?.content;
            if (csrfHeader && csrfToken) headers[csrfHeader] = csrfToken;
            try {
                const response = await fetch(base + '/sync/' + match.temporaryId + '/deduct', {
                    method: 'POST', credentials: 'same-origin', headers,
                    body: new URLSearchParams({ companyId: match.companyId }).toString()
                });
                const saved = await readResponse(response);
                if (saved.temporaryId !== match.temporaryId || saved.companyId !== match.companyId) {
                    throw new Error('Unable to verify the saved match. Refresh matches before trying again.');
                }
                card.classList.add('is-synced');
                button.textContent = '✓ Deducted'; badge.textContent = 'Synced';
                message.textContent = 'Both records are now deducted.';
                pending = Math.max(0, pending - 1); ready = Math.max(0, ready - 1); done++;
                updateCounts(); updatePageRow(match.temporaryId);
                get('ts-live').textContent = ready ? 'Match saved. You can continue with another record.'
                    : 'All loaded matches synced. Refresh to check for more.';
            } catch (failure) {
                error.textContent = failure.message || 'Connection failed. Please try again.';
                error.hidden = false;
                const stale = failure.status === 409 || failure.status === 404;
                button.disabled = stale;
                button.textContent = stale ? 'Refresh required' : 'Mark deducted';
            } finally {
                saving--; refresh.disabled = saving > 0 || loading;
            }
        }
        function matchCard(match) {
            const card = element('article', 'ts-match');
            const header = element('div', 'ts-match-header');
            const title = element('div');
            title.append(element('h3', 'ts-plate', match.licensePlate), element('p', 'ts-date', match.date));
            const badge = element('span', 'ts-badge', 'Fields match');
            header.append(title, badge);
            const comparison = element('details', 'ts-compare');
            comparison.append(element('summary', '', 'Compare ' + match.fields.length + ' fields'));
            const table = element('table', 'ts-comparison');
            const tableHead = element('thead'); const heading = element('tr');
            for (const label of ['Field', 'Temporary', 'Company']) {
                const cell = element('th', '', label); cell.scope = 'col'; heading.append(cell);
            }
            tableHead.append(heading); table.append(tableHead);
            const body = element('tbody');
            for (const field of match.fields) {
                const row = element('tr');
                row.append(element('td', '', field.label), element('td', '', field.temporaryValue), element('td', '', field.companyValue));
                body.append(row);
            }
            table.append(body); comparison.append(table);
            const footer = element('div', 'ts-match-footer');
            const message = element('p', '', 'Marks both records as deducted.');
            const button = element('button', 'ts-primary', 'Mark deducted'); button.type = 'button';
            const error = element('p', 'ts-error'); error.hidden = true; error.setAttribute('role', 'alert');
            button.addEventListener('click', () => deduct(match, card, button, error, badge, message));
            footer.append(message, button);
            card.append(header, element('p', 'ts-destination', match.destination),
                element('p', 'ts-pair', 'Temporary #' + match.temporaryId + ' → Company #' + match.companyId),
                comparison, footer, error);
            return card;
        }
        async function load() {
            if (saving) return;
            previewRequest?.abort(); previewRequest = new AbortController();
            const version = ++requestVersion;
            loading = true; refresh.disabled = true;
            get('ts-body').setAttribute('aria-busy', 'true');
            get('ts-loading').hidden = false;
            for (const id of ['ts-empty', 'ts-error', 'ts-limit', 'ts-summary']) get(id).hidden = true;
            results.replaceChildren();
            get('ts-live').textContent = 'Checking all pending records…';
            try {
                const response = await fetch(base + '/sync/matches', {
                    credentials: 'same-origin', headers: { 'Accept': 'application/json' },
                    signal: previewRequest.signal
                });
                const data = await readResponse(response);
                if (version !== requestVersion) return;
                if (!Array.isArray(data.matches) || typeof data.pendingCount !== 'number') {
                    throw new Error('Unable to read the matching records. Please refresh.');
                }
                pending = data.pendingCount; ready = data.matches.length;
                updateCounts(); get('ts-summary').hidden = false;
                get('ts-empty').hidden = ready !== 0;
                get('ts-limit').hidden = !data.limitReached;
                data.matches.forEach(match => results.append(matchCard(match)));
                get('ts-live').textContent = ready ? 'Fuel quantities match after rounding. Expand a record to compare values.'
                    : 'No records were changed.';
            } catch (failure) {
                if (version !== requestVersion || failure.name === 'AbortError') return;
                get('ts-error').textContent = failure.message || 'Connection failed. Please try again.';
                get('ts-error').hidden = false;
                get('ts-live').textContent = 'Use Refresh matches to try again.';
            } finally {
                if (version === requestVersion) {
                    loading = false; refresh.disabled = saving > 0;
                    get('ts-loading').hidden = true;
                    get('ts-body').setAttribute('aria-busy', 'false');
                }
            }
        }
        document.querySelectorAll('[data-sync-open]').forEach(button => button.addEventListener('click', () => {
            trigger = button;
            if (!dialog.open) dialog.showModal();
            if (!saving) load();
        }));
        get('ts-close').addEventListener('click', () => dialog.close());
        dialog.addEventListener('close', () => {
            previewRequest?.abort(); requestVersion++; loading = false;
            trigger?.focus();
        });
        refresh.addEventListener('click', load);
    }
    if (document.readyState === 'loading') document.addEventListener('DOMContentLoaded', init);
    else init();
})();
