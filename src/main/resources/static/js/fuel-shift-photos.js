(() => {
    document.querySelectorAll('input[data-photo-preview]').forEach(input => {
        let currentUrl;
        input.addEventListener('change', () => {
            const preview = document.getElementById(input.dataset.photoPreview);
            if (currentUrl) URL.revokeObjectURL(currentUrl);
            const file = input.files[0];
            input.setCustomValidity('');
            if (file && file.size > Number(input.dataset.maxBytes)) input.setCustomValidity(input.dataset.sizeMessage);
            else if (file && !/\.(jpe?g|png)$/i.test(file.name)) input.setCustomValidity(input.dataset.formatMessage);
            const valid = !file || input.validity.valid;
            preview.hidden = !file || !valid;
            if (!valid) { input.reportValidity(); return; }
            if (file) { currentUrl = URL.createObjectURL(file); preview.src = currentUrl; }
        });
    });
    document.querySelectorAll('.fs-shift-form').forEach(form => form.addEventListener('submit', () => {
        if (!form.checkValidity()) return;
        form.querySelectorAll('button[type="submit"]').forEach(button => { button.disabled = true; });
    }));
})();
