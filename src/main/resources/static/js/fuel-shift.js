(() => {
    const form = document.getElementById('fuel-shift-close');
    if (!form) return;
    // Integer thousandths avoid floating-point subtraction in the preview.
    const decimal = value => {
        if (!/^\d+(?:\.\d{1,3})?$/.test(value)) return null;
        const [whole, fraction = ''] = value.split('.');
        return BigInt(whole) * 1000n + BigInt(fraction.padEnd(3, '0'));
    };
    const format = value => `${(value / 1000n).toLocaleString(form.dataset.locale || document.documentElement.lang || 'km')}.${(value % 1000n).toString().padStart(3, '0')}`;
    const update = () => {
        const totals = new Map();
        const valid = new Map();
        form.querySelectorAll('.meter-reading').forEach(row => {
            const input = row.querySelector('.current-reading');
            const current = decimal(input.value);
            const start = decimal(row.dataset.start);
            const index = row.dataset.cabinet;
            if (!totals.has(index)) { totals.set(index, 0n); valid.set(index, true); }
            const invalid = current !== null && current < start;
            input.setCustomValidity(invalid ? form.dataset.lowerReadingMessage : current === null ? form.dataset.readingsMessage : '');
            input.setAttribute('aria-invalid', String(invalid));
            input.classList.toggle('border-red-500', invalid);
            if (current === null || invalid) {
                valid.set(index, false);
                row.querySelector('.meter-usage').textContent = invalid ? form.dataset.invalidMessage : '—';
            } else {
                const usage = current - start;
                totals.set(index, totals.get(index) + usage);
                row.querySelector('.meter-usage').textContent = format(usage);
            }
        });
        form.querySelectorAll('[data-cabinet-total]').forEach(output => {
            const index = output.dataset.cabinetTotal;
            output.textContent = valid.get(index) ? format(totals.get(index)) : '—';
        });
        document.getElementById('shift-grand-total').textContent = Array.from(valid.values()).every(Boolean) ? format(Array.from(totals.values()).reduce((sum, value) => sum + value, 0n)) : '—';
    };
    form.addEventListener('input', update);
    update();
})();
