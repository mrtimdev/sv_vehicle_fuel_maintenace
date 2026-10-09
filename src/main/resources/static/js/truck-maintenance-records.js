document.addEventListener('DOMContentLoaded', () => {
    const root = document.querySelector('.maintenance-list[data-records-url]');
    if (!root) return;
    const form = document.getElementById('maintenance-filters');
    const host = document.getElementById('maintenance-records-host');
    const error = document.getElementById('maintenance-list-error');
    const notice = document.getElementById('maintenance-list-notice');
    const selected = new Set();
    const backTop = document.getElementById('maintenance-back-top');
    const infiniteEnabled = () => true;
    const updateBackTop = () => {
        const scroll = host.querySelector('.table-scroll');
        if (backTop) backTop.hidden = window.scrollY < 300 && (!scroll || scroll.scrollTop < 300);
    };
    if (backTop) backTop.addEventListener('click',() => {
        const behavior = window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth';
        window.scrollTo({top:0,behavior});
        const scroll = host.querySelector('.table-scroll');if (scroll) scroll.scrollTo({top:0,behavior});
    });
    window.addEventListener('scroll',updateBackTop,{passive:true});
    const opening = root.dataset.openingPage === 'true';
    const opened = root.dataset.openedPage === 'true';
    let page = Math.max(0, Number(new URL(window.location.href).searchParams.get('page')) || 0);
    let nextPage = -1;
    let request;
    let generation = 0;
    let loading = false;
    let mutation = false;
    let observer;
    let autoPaused = false;
    let debounce;
    const skeleton = '<div class="records-skeleton" role="status" aria-label="Loading records">' + '<div class="skeleton-line"></div>'.repeat(6) + '</div>';
    const csrfHeaders = () => {
        const headers = {'Content-Type':'application/json','X-Requested-With':'XMLHttpRequest'};
        const token = document.querySelector('meta[name="_csrf"]');
        const name = document.querySelector('meta[name="_csrf_header"]');
        if (token && name) headers[name.content] = token.content;
        return headers;
    };
    const responseOk = async response => {
        if (response.redirected && new URL(response.url).pathname.includes('/auth/login')) throw new Error('Your session expired. Sign in again.');
        if (!response.ok) {
            let message = response.status === 403 ? 'You do not have permission for this action.' : 'Unable to complete the request. Please try again.';
            if ((response.headers.get('content-type') || '').includes('json')) {
                const data = await response.json(); message = data.message || data.detail || message;
            }
            throw new Error(message);
        }
        return response;
    };
    const params = requestedPage => {
        const query = new URLSearchParams(new FormData(form));
        for (const [key, value] of Array.from(query.entries())) if (!value) query.delete(key);
        query.set('page', requestedPage);query.set('openingPage',opening);query.set('openedPage',opened);
        return query;
    };
    const syncSelection = () => {
        host.querySelectorAll('.js-record-check').forEach(input => { input.checked = selected.has(input.value); });
        const ids = new Set(Array.from(host.querySelectorAll('.js-record-check')).map(input => input.value));
        const chosen = Array.from(ids).filter(id => selected.has(id)).length;
        host.querySelectorAll('.js-select-all').forEach(input => {input.checked = ids.size > 0 && chosen === ids.size;input.indeterminate = chosen > 0 && chosen < ids.size;input.disabled = mutation;});
        host.querySelectorAll('[data-record-id]').forEach(row => row.classList.toggle('selected-record',selected.has(row.dataset.recordId)));
        const count = document.getElementById('maintenance-selected-count');if (count) {count.textContent = selected.size;const summary=count.closest('.selection-count');if(summary) summary.hidden=selected.size===0;}
        root.querySelectorAll('[data-export-selected],[data-delete-selected]').forEach(button => { button.disabled = selected.size === 0 || mutation; });
        host.querySelectorAll('[data-delete-record]').forEach(button => {button.disabled = mutation;});
    };
    const bindInfinite = () => {
        if (observer) observer.disconnect();
        const scroll = host.querySelector('.table-scroll');
        if (scroll) scroll.onscroll = () => {
            updateBackTop();
            if (window.matchMedia('(min-width:1024px)').matches && infiniteEnabled() && !autoPaused && !loading && nextPage >= 0 && scroll.scrollHeight - scroll.scrollTop - scroll.clientHeight < 100) load(nextPage,true);
        };
        const sentinel = document.getElementById('maintenance-infinite-sentinel');
        if (sentinel && infiniteEnabled() && !autoPaused && !window.matchMedia('(min-width:1024px)').matches && 'IntersectionObserver' in window) {
            observer = new IntersectionObserver(entries => {if (entries.some(entry => entry.isIntersecting) && !loading && nextPage >= 0) load(nextPage,true);},{rootMargin:'150px'});
            observer.observe(sentinel);
        }
    };
    const load = async (requestedPage = 0, append = false) => {
        if (append && (loading || nextPage < 0)) return false;
        autoPaused = false;
        const current = ++generation;
        if (request) request.abort();
        request = new AbortController();
        loading = true;error.hidden = true;host.setAttribute('aria-busy','true');
        if (observer) observer.disconnect();
        const previous = host.innerHTML;
        let loader;
        if (!append) host.innerHTML = skeleton;
        else {loader = document.createElement('div');loader.className = 'append-loader';loader.innerHTML = '<span class="status-spinner" aria-hidden="true"></span> Loading more records…';host.append(loader);}
        try {
            const response = await responseOk(await fetch(root.dataset.recordsUrl + '?' + params(requestedPage),{signal:request.signal,headers:{'X-Requested-With':'XMLHttpRequest'}}));
            const parsed = new DOMParser().parseFromString(await response.text(),'text/html');
            const chunk = parsed.getElementById('maintenance-records-chunk');
            if (!chunk) throw new Error('The records could not be loaded. Refresh the page and try again.');
            if (current !== generation) return false;
            if (append) {
                const existing = new Set(Array.from(host.querySelectorAll('[data-record-id]')).map(row => row.dataset.recordId));
                const table = host.querySelector('#maintenance-table-body');
                const cards = host.querySelector('#maintenance-cards');
                chunk.querySelectorAll('#maintenance-table-body > tr').forEach(row => {if (!existing.has(row.dataset.recordId) && table) table.append(row);});
                chunk.querySelectorAll('#maintenance-cards > article').forEach(card => {if (!existing.has(card.dataset.recordId) && cards) cards.append(card);});
                for (const selector of ['.numbered-pagination','.infinite-sentinel']) {
                    const old = host.querySelector(selector), fresh = chunk.querySelector(selector);if (old && fresh) old.replaceWith(fresh);
                }
                const metadata = host.querySelector('#maintenance-records-chunk');Object.assign(metadata.dataset,chunk.dataset);
            } else host.replaceChildren(chunk);
            page = Number(chunk.dataset.page);nextPage = Number(chunk.dataset.nextPage);
            const total = document.getElementById('maintenance-total-count');if (total) total.textContent = chunk.dataset.total;
            const heading = host.querySelector('.collection-header');if (heading) heading.hidden = !heading.querySelector('.collection-links').children.length;
            updateBackTop();
            const url = new URL(window.location.href);url.search = params(page).toString();url.searchParams.delete('openingPage');url.searchParams.delete('openedPage');
            window.history.replaceState(null,'',url);
            syncSelection();return true;
        } catch (failure) {
            if (failure.name === 'AbortError' || current !== generation) return false;
            if (!append) host.innerHTML = previous.includes('maintenance-records-chunk') ? previous : '<div class="panel empty">Records unavailable. Use Search to try again.</div>';
            autoPaused = true;
            error.textContent = failure.message;error.hidden = false;syncSelection();return false;
        } finally {
            if (loader) loader.remove();
            if (current === generation) {loading = false;host.removeAttribute('aria-busy');bindInfinite();}
        }
    };
    const filter = () => {
        const from = form.elements.startDate.value, until = form.elements.endDate.value;
        if (from && until && from > until) {error.textContent = 'Requested from must not be after requested until.';error.hidden = false;return;}
        selected.clear();notice.hidden = true;load(0);
    };
    form.addEventListener('submit',event => {event.preventDefault();clearTimeout(debounce);filter();});
    form.addEventListener('change',filter);
    form.addEventListener('input',event => {if (event.target.type === 'search') {clearTimeout(debounce);debounce = setTimeout(filter,350);}});
    document.querySelector('.js-maintenance-reset').addEventListener('click',() => {
        form.querySelectorAll('input,select').forEach(input => {if (input._flatpickr) input._flatpickr.clear(false);else input.value = input.name === 'size' ? '25' : '';});filter();
    });
    window.addEventListener('resize',bindInfinite);
    host.addEventListener('change',event => {
        if (event.target.matches('.js-record-check')) {if (event.target.checked) selected.add(event.target.value);else selected.delete(event.target.value);}
        else if (event.target.matches('.js-select-all')) host.querySelectorAll('.js-record-check').forEach(input => {if (event.target.checked) selected.add(input.value);else selected.delete(input.value);});
        syncSelection();
    });
    const deleteRecords = async ids => {
        if (mutation || !ids.length || !window.confirm(`Delete ${ids.length} selected maintenance record(s)?`)) return;
        mutation = true;syncSelection();error.hidden = true;
        try {
            const response = await responseOk(await fetch('/truck-maintenance/delete-selected',{method:'POST',headers:csrfHeaders(),body:JSON.stringify({ids})}));
            const result = await response.json();ids.forEach(id => selected.delete(String(id)));
            notice.textContent = result.message;notice.hidden = false;
            await load(page);
        } catch (failure) {error.textContent = failure.message;error.hidden = false;}
        finally {mutation = false;syncSelection();}
    };
    if (window.jQuery) window.jQuery(host).on('click','.card-details-toggle',function () {
        const expanded = this.getAttribute('aria-expanded') !== 'true';
        this.setAttribute('aria-expanded',String(expanded));
        this.innerHTML = expanded ? 'Less details <span aria-hidden="true">−</span>' : 'More details <span aria-hidden="true">＋</span>';
        const content = document.getElementById(this.getAttribute('aria-controls'));
        const panel = window.jQuery(content).stop(true,true);
        if (expanded) panel.slideDown(180);else panel.slideUp(180);
    });
    root.addEventListener('click',async event => {
        const target = event.target.closest('button');if (!target || target.disabled) return;
        if (target.hasAttribute('data-page')) {load(Number(target.dataset.page));return;}
        if (target.hasAttribute('data-load-more')) {load(nextPage,true);return;}
        if (target.hasAttribute('data-delete-record')) {deleteRecords([target.dataset.deleteRecord]);return;}
        if (target.hasAttribute('data-delete-selected')) {deleteRecords(Array.from(selected));return;}
        if (target.hasAttribute('data-export-selected') && !mutation) {
            mutation = true;syncSelection();target.setAttribute('aria-busy','true');
            try {
                const response = await responseOk(await fetch('/truck-maintenance/export/selected?openingPage='+opening+'&openedPage='+opened,{method:'POST',headers:csrfHeaders(),body:JSON.stringify({ids:Array.from(selected)})}));
                const blob = await response.blob();const url = URL.createObjectURL(blob);const link = document.createElement('a');
                link.href = url;link.download = 'truck-maintenance-selected.xlsx';document.body.append(link);link.click();link.remove();setTimeout(() => URL.revokeObjectURL(url),1000);
            } catch (failure) {error.textContent = failure.message;error.hidden = false;}
            finally {mutation = false;target.removeAttribute('aria-busy');syncSelection();}
        }
    });
    window.MaintenanceRecords = {refreshAfterImport:async () => {selected.clear();if(!await load(0)) throw new Error('Records refresh failed.');},refresh:async removedId => {if (removedId != null) selected.delete(String(removedId));if (!await load(page)) throw new Error('Records refresh failed.');}};
    load(page);
});
