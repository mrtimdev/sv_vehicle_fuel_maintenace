(() => {
    document.querySelectorAll('[data-record-dialog]').forEach(button => {
        button.addEventListener('click', () => {
            const dialog = document.getElementById(button.dataset.recordDialog);
            if (dialog && !dialog.open) dialog.showModal();
        });
    });
    document.querySelectorAll('.fs-record-dialog').forEach(dialog => {
        dialog.addEventListener('click', event => {
            const bounds = dialog.getBoundingClientRect();
            if (event.target === dialog && (event.clientX < bounds.left || event.clientX > bounds.right ||
                    event.clientY < bounds.top || event.clientY > bounds.bottom)) dialog.close();
        });
    });
})();
