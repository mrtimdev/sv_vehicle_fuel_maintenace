document.addEventListener('DOMContentLoaded', () => {
    const modal = document.getElementById('delivery-order-dialog');
    if (!modal) return;
    const form = document.getElementById('delivery-order-form');
    const number = document.getElementById('do-number');
    const file = document.getElementById('do-attachment');
    const error = document.getElementById('do-error');
    const upload = document.getElementById('do-upload-area');
    const clearFile = document.getElementById('do-clear-file');
    const maxSize = Number(modal.dataset.maxFileSize);
    const maxLabel = (maxSize / 1024 / 1024).toLocaleString(undefined, { maximumFractionDigits: 1 }) + ' MB';
    let currentControl;
    let opener;
    let saving = false;
    let noticeTimer;
    document.getElementById('do-upload-hint').textContent = 'JPG, JPEG, PNG, GIF, WebP, BMP · Up to ' + maxLabel;

    function showError(message) { error.textContent = message; error.hidden = false; }
    function resetError() { error.hidden = true; error.textContent = ''; }
    function updateFile() {
        resetError();
        if (file.files.length > 1) {
            file.value = '';
            showError('Please select only one attachment.');
        } else if (file.files[0] && !/\.(jpe?g|png|gif|webp|bmp)$/i.test(file.files[0].name.trim())) {
            file.value = '';
            showError('Please choose a JPG, JPEG, PNG, GIF, WebP, or BMP image.');
        } else if (file.files[0] && file.files[0].size > maxSize) {
            file.value = '';
            showError('The attachment must be ' + maxLabel + ' or smaller.');
        } else if (file.files[0] && file.files[0].size === 0) {
            file.value = '';
            showError('Please choose a non-empty file.');
        }
        document.getElementById('do-selected-file').textContent = file.files[0]?.name || 'Choose an image or drop it here';
        clearFile.hidden = !file.files.length;
    }

    document.addEventListener('click', event => {
        const button = event.target.closest('[data-do-open]');
        if (!button || saving) return;
        opener = button;
        currentControl = button.closest('.do-record-control');
        form.reset(); resetError(); updateFile();
        form.action = currentControl.dataset.doEndpoint;
        number.value = currentControl.dataset.doNumber || '';
        document.getElementById('delivery-order-context').textContent =
            currentControl.dataset.doTruck + ' · ' + currentControl.dataset.doDate;
        const attached = currentControl.dataset.doFile || '';
        document.getElementById('do-current-file').hidden = !attached;
        const download = document.getElementById('do-current-download');
        download.textContent = attached;
        download.href = currentControl.dataset.doDownload;
        const preview = document.getElementById('do-current-preview');
        preview.hidden = currentControl.dataset.doHasImage !== 'true';
        preview.dataset.imageSrc = currentControl.dataset.doImage;
        preview.dataset.imageDownload = currentControl.dataset.doDownload;
        preview.dataset.imageName = attached;
        if (!preview.hidden) preview.querySelector('img').src = currentControl.dataset.doImage;
        else preview.querySelector('img').removeAttribute('src');
        modal.showModal(); number.focus();
    });

    const viewer = document.getElementById('delivery-order-viewer');
    const viewerImage = document.getElementById('do-viewer-image');
    const viewerLoading = document.getElementById('do-viewer-loading');
    const viewerError = document.getElementById('do-viewer-error');
    let imageOpener;
    document.addEventListener('click', event => {
        const button = event.target.closest('[data-do-view]');
        if (!button || button.hidden || !button.dataset.imageSrc) return;
        imageOpener = button;
        const control = button.closest('.do-record')?.querySelector('.do-record-control');
        document.getElementById('do-viewer-number').textContent = control?.dataset.doNumber || number.value || '—';
        document.getElementById('do-viewer-download').href = button.dataset.imageDownload;
        viewerImage.hidden = true; viewerError.hidden = true; viewerLoading.hidden = false;
        viewerImage.alt = button.dataset.imageName || 'DO image';
        viewer.showModal();
        document.documentElement.classList.add('do-viewer-open');
        viewerImage.src = button.dataset.imageSrc;
        document.getElementById('do-viewer-close').focus();
    });
    viewerImage.addEventListener('load', () => {
        if (!viewer.open) return;
        viewerLoading.hidden = true; viewerError.hidden = true; viewerImage.hidden = false;
    });
    viewerImage.addEventListener('error', () => {
        if (!viewer.open) return;
        viewerLoading.hidden = true; viewerImage.hidden = true; viewerError.hidden = false;
    });
    document.getElementById('do-viewer-close').addEventListener('click', () => viewer.close());
    viewer.addEventListener('close', () => {
        viewerImage.removeAttribute('src');
        document.documentElement.classList.remove('do-viewer-open');
        imageOpener?.focus();
    });
    modal.querySelectorAll('[data-do-close]').forEach(button => button.addEventListener('click', () => {
        if (!saving) modal.close();
    }));
    modal.addEventListener('cancel', event => { if (saving) event.preventDefault(); });
    modal.addEventListener('close', () => { form.reset(); resetError(); opener?.focus(); });
    modal.addEventListener('click', event => {
        if (saving || event.target !== modal) return;
        const bounds = modal.getBoundingClientRect();
        if (event.clientX < bounds.left || event.clientX > bounds.right || event.clientY < bounds.top || event.clientY > bounds.bottom) modal.close();
    });
    file.addEventListener('change', updateFile);
    clearFile.addEventListener('click', () => { file.value = ''; updateFile(); });
    ['dragenter', 'dragover'].forEach(name => upload.addEventListener(name, event => {
        event.preventDefault(); if (!saving) upload.classList.add('is-dragging');
    }));
    ['dragleave', 'drop'].forEach(name => upload.addEventListener(name, event => {
        event.preventDefault(); upload.classList.remove('is-dragging');
    }));
    upload.addEventListener('drop', event => {
        if (saving) return;
        if (event.dataTransfer.files.length !== 1) { showError('Please drop one attachment at a time.'); return; }
        file.files = event.dataTransfer.files; updateFile();
    });

    function setSaving(value) {
        saving = value;
        form.setAttribute('aria-busy', String(value));
        document.getElementById('delivery-order-fields').disabled = value;
        modal.querySelectorAll('button').forEach(button => { button.disabled = value; });
        modal.querySelector('.do-spinner').hidden = !value;
        document.getElementById('do-save-label').textContent = value ? 'Saving…' : 'Save delivery order';
    }
    form.addEventListener('submit', async event => {
        event.preventDefault();
        if (saving) return;
        number.value = number.value.trim();
        if (!form.reportValidity()) return;
        resetError();
        const payload = new FormData(form);
        setSaving(true);
        let success = false;
        try {
            const headers = { Accept: 'application/json' };
            const csrfHeader = document.querySelector('meta[name="_csrf_header"]')?.content;
            const csrfToken = document.querySelector('meta[name="_csrf"]')?.content;
            if (csrfHeader && csrfToken) headers[csrfHeader] = csrfToken;
            let result = null;
            if (typeof window !== 'undefined' && window.jQuery) {
                result = await new Promise((resolve, reject) => {
                    window.jQuery.ajax({
                        url: form.action,
                        method: 'POST',
                        data: payload,
                        processData: false,
                        contentType: false,
                        dataType: 'json',
                        headers
                    }).done(resolve).fail(xhr => {
                        const err = xhr.responseJSON;
                        reject(new Error(err?.message || (xhr.status === 413 ? 'The attachment exceeds the upload limit.'
                            : xhr.status === 403 ? 'Your session expired or access was denied. Refresh the page and try again.'
                                : 'Unable to save the delivery order. Please try again.')));
                    });
                });
            } else {
                const response = await fetch(form.action, { method: 'POST', body: payload, headers });
                result = await response.json().catch(() => null);
                if (!response.ok || !result || response.redirected) {
                    throw new Error(result?.message || (response.status === 413 ? 'The attachment exceeds the upload limit.'
                        : response.status === 403 || response.redirected ? 'Your session expired or access was denied. Refresh the page and try again.'
                            : 'Unable to save the delivery order. Please try again.'));
                }
            }
            document.querySelectorAll('.do-record-control').forEach(control => {
                if (control.dataset.doEndpoint !== currentControl.dataset.doEndpoint) return;
                control.dataset.doNumber = result.number;
                control.dataset.doFile = result.attachmentName || '';
                control.dataset.doHasImage = String(result.imageAttachment);
                control.dataset.doImage = control.dataset.doImage.split('?')[0] + '?v=' + Date.now();
                const record = control.closest('.do-record');
                const label = record.querySelector('.do-record-number');
                label.textContent = result.number; label.title = result.number;
                // control.querySelector('.do-button-label').textContent = 'Edit DO';
                const image = record.querySelector('.do-image-preview');
                if (image) {
                    image.hidden = !result.imageAttachment;
                    image.dataset.imageSrc = control.dataset.doImage;
                    image.dataset.imageName = result.attachmentName || '';
                    const thumbnail = image.querySelector('img');
                    if (thumbnail) {
                        if (result.imageAttachment) thumbnail.src = control.dataset.doImage;
                        else thumbnail.removeAttribute('src');
                    }
                }
                const noImage = record.querySelector('.do-no-image');
                if (noImage) noImage.hidden = result.imageAttachment;
                const link = record.querySelector('.do-record-file');
                if (link) link.hidden = !result.attachmentName || result.imageAttachment;
            });
            success = true;
        } catch (problem) { showError(problem.message); }
        finally { setSaving(false); }
        if (success) {
            modal.close();
            const notice = document.getElementById('delivery-order-notice');
            notice.textContent = 'Delivery order saved.'; notice.hidden = false;
            clearTimeout(noticeTimer); noticeTimer = setTimeout(() => { notice.hidden = true; }, 4500);
        }
    });
});
