        let invoiceModalTrigger = null;

        function openInvoiceEditModal(trigger) {
            const modal = document.getElementById('invoiceEditModal');
            const form = document.getElementById('invoiceEditForm');
            if (!modal || !form) return;

            invoiceModalTrigger = trigger;
            const values = {
                khb: trigger.dataset.khb,
                generalCargo: trigger.dataset.generalCargo,
                blSoNo: trigger.dataset.blSoNo,
                eirOut: trigger.dataset.eirOut,
                eirIn: trigger.dataset.eirIn,
                deliveryNote: trigger.dataset.deliveryNote,
                receipt: trigger.dataset.receipt,
                other: trigger.dataset.other
            };

            Object.entries(values).forEach(([name, value]) => {
                const input = form.elements.namedItem(name);
                if (input) input.value = value || 0;
            });

            form.action = `/destinations/${encodeURIComponent(trigger.dataset.id)}/invoice`;
            document.getElementById('invoiceModalRecord').textContent =
                `${trigger.dataset.truck || 'Unknown truck'} · ${trigger.dataset.destination || 'Unknown destination'}`;
            updateInvoiceTotal();

            const mobileMenu = trigger.closest('#mobileCards .absolute.right-0');
            if (mobileMenu) mobileMenu.classList.add('hidden');

            modal.classList.remove('hidden');
            modal.classList.add('flex');
            modal.setAttribute('aria-hidden', 'false');
            document.body.classList.add('invoice-modal-open');
            requestAnimationFrame(() => modal.classList.add('invoice-modal-visible'));

            window.setTimeout(() => {
                const firstInput = form.querySelector('.invoice-quantity');
                if (firstInput) firstInput.focus();
            }, 220);
        }

        function closeInvoiceEditModal() {
            const modal = document.getElementById('invoiceEditModal');
            if (!modal || modal.classList.contains('hidden')) return;

            modal.classList.remove('invoice-modal-visible');
            modal.setAttribute('aria-hidden', 'true');
            document.body.classList.remove('invoice-modal-open');

            window.setTimeout(() => {
                modal.classList.add('hidden');
                modal.classList.remove('flex');
                if (invoiceModalTrigger) invoiceModalTrigger.focus();
                invoiceModalTrigger = null;
            }, 220);
        }

        function updateInvoiceTotal() {
            const inputs = document.querySelectorAll('#invoiceEditForm .invoice-quantity');
            const total = Array.from(inputs).reduce((sum, input) => {
                const value = Number.parseInt(input.value, 10);
                return sum + (Number.isFinite(value) && value > 0 ? value : 0);
            }, 0);
            const output = document.getElementById('invoice-total');
            if (output) output.textContent = total.toLocaleString();
        }

        const invoiceModal = document.getElementById('invoiceEditModal');
        if (invoiceModal) {
            invoiceModal.querySelectorAll('[data-close-invoice-modal]').forEach(button => {
                button.addEventListener('click', closeInvoiceEditModal);
            });
            invoiceModal.querySelectorAll('.invoice-quantity').forEach(input => {
                input.addEventListener('input', updateInvoiceTotal);
            });
        }

        document.addEventListener('keydown', function (event) {
            if (event.key === 'Escape' && invoiceModal && !invoiceModal.classList.contains('hidden')) {
                closeInvoiceEditModal();
            }
        });


document.addEventListener('click', event => { const trigger = event.target.closest('.edit-invoice-button'); if (trigger) { event.preventDefault(); openInvoiceEditModal(trigger); } });
