jQuery(function ($) {
    function csrfHeaders() {
        const token = $('meta[name="_csrf"]').attr('content');
        const name = $('meta[name="_csrf_header"]').attr('content');
        const headers = { 'X-Requested-With': 'XMLHttpRequest' };
        if (token && name) headers[name] = token;
        return headers;
    }

    const khmerNumber = value => String(value).replace(/\d/g, digit => '០១២៣៤៥៦៧៨៩'[digit]);
    const selector = '.maintenance-garage-notify';
    function tick() {
        document.querySelectorAll(selector).forEach(button => {
            const d = button.dataset;
            if (!d.until) d.until = Date.now() + Number(d.wait) * 1000;
            const seconds = Math.max(0, Math.ceil((Number(d.until) - Date.now()) / 1000));
            const count = button.closest('.maintenance-operation-panel').querySelector('summary span');
            if (count && count.textContent !== khmerNumber(d.count)) count.textContent = khmerNumber(d.count);
            const label = Number(d.count) ? 'ជូនដំណឹងលើកទី ' + khmerNumber(Number(d.count)+1) : d.notify;
            const timer = seconds ? ' (' + String(Math.floor(seconds/60)).padStart(2,'0') + ':' + String(seconds%60).padStart(2,'0') + ')' : '';
            button.disabled = !!d.busy || seconds > 0;
            const span = button.querySelector('span');
            const text = d.busy ? d.sending : label + timer;
            if (span.textContent !== text) span.textContent = text;
        });
    }
    tick();
    setInterval(tick, 1000);

    $(document).on('click', selector, function () {
        if (this.disabled) return;
        const button = this;
        const panel = button.closest('.maintenance-operation-panel');
        const panels = () => $('.maintenance-operation-panel').filter(function () {
            return this.dataset.garageTruck === panel.dataset.garageTruck;
        });
        panels().find(selector).attr('data-busy','1');
        tick();
        const result = $(panel).find('.maintenance-operation-result').prop('hidden',true);
        $.ajax({url:button.dataset.url, method:'POST', headers:csrfHeaders()}).done(data => {
            panels().each(function () {
                const details = this.querySelector('.garage-reminders');
                details.hidden = !data.history.length;
                details.querySelector('summary span').textContent = khmerNumber(data.history.length);
                details.querySelector('ol').replaceChildren(...data.history.map(line => {
                    const item = document.createElement('li');
                    item.textContent = line;
                    return item;
                }));
                $(this).find(selector).attr({'data-count':data.history.length,'data-until':Date.now()+data.waitSeconds*1000});
                if (!data.coolingDown && this.dataset.maintenanceRecord === panel.dataset.maintenanceRecord) {
                    $(this).find('.maintenance-operation-arrival[hidden]').text(data.arrival).prop('hidden',false);
                }
            });
            result.text(data.message).prop('hidden',false);
        }).fail(xhr => {
            result.text(xhr.responseJSON?.message || button.dataset.failed).prop('hidden',false);
        }).always(() => {
            panels().find(selector).removeAttr('data-busy');
            tick();
        });
    });
});
