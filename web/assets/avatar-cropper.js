(function () {
    const token = document.body.dataset.profileToken || '';
    const fileInput = document.getElementById('avatar-file-input');
    const openBtn = document.getElementById('open-avatar-upload');
    const resetBtn = document.getElementById('reset-avatar');
    const statusEl = document.getElementById('avatar-status');
    const defaultTpl = document.getElementById('default-avatar-template');
    const sidebarAvatar = document.querySelector('.profile-sidebar .profile-card-main .avatar');

    const dialog = document.getElementById('avatar-crop-dialog');
    const canvas = document.getElementById('avatar-crop-canvas');
    const previewLg = document.getElementById('avatar-preview-lg');
    const previewSm = document.getElementById('avatar-preview-sm');
    const zoomInput = document.getElementById('avatar-zoom');
    const zoomInBtn = document.getElementById('avatar-zoom-in');
    const zoomOutBtn = document.getElementById('avatar-zoom-out');
    const rotateBtn = document.getElementById('avatar-rotate');
    const resetTransformBtn = document.getElementById('avatar-reset-transform');
    const saveBtn = document.getElementById('avatar-crop-save');
    const cancelBtn = document.getElementById('avatar-crop-cancel');
    const cancelTopBtn = document.getElementById('avatar-crop-cancel-top');

    if (!dialog || !canvas || !fileInput || !openBtn) return;

    const ctx = canvas.getContext('2d');
    const ctxLg = previewLg.getContext('2d');
    const ctxSm = previewSm.getContext('2d');

    const STAGE_SIZE = 560; // CSS 280px * 2x DPR
    const CROP_DIAMETER = 440;
    const CROP_RADIUS = CROP_DIAMETER / 2;
    const EXPORT_SIZE = 256;
    const MAX_FILE_BYTES = 20 * 1024 * 1024;

    let image = null;
    let objectUrl = null;
    let baseScale = 1;
    let zoom = 1;
    let rotation = 0; // degrees: 0, 90, 180, 270
    let offsetX = 0;
    let offsetY = 0;
    let dragging = false;
    let dragStartX = 0;
    let dragStartY = 0;
    let startOffsetX = 0;
    let startOffsetY = 0;
    let uploading = false;

    function rotatedDimensions() {
        if (!image) return {w: 1, h: 1};
        const quarter = Math.abs(rotation) % 180 === 90;
        return quarter
            ? {w: image.naturalHeight, h: image.naturalWidth}
            : {w: image.naturalWidth, h: image.naturalHeight};
    }

    function computeBaseScale() {
        const dim = rotatedDimensions();
        return Math.max(CROP_DIAMETER / dim.w, CROP_DIAMETER / dim.h);
    }

    function clampOffsets() {
        if (!image) return;
        const dim = rotatedDimensions();
        const scale = baseScale * zoom;
        const maxX = Math.max(0, (dim.w * scale - CROP_DIAMETER) / 2);
        const maxY = Math.max(0, (dim.h * scale - CROP_DIAMETER) / 2);
        offsetX = Math.max(-maxX, Math.min(maxX, offsetX));
        offsetY = Math.max(-maxY, Math.min(maxY, offsetY));
    }

    function resetTransform() {
        rotation = 0;
        zoom = 1;
        offsetX = 0;
        offsetY = 0;
        baseScale = computeBaseScale();
        zoomInput.value = '1';
        render();
    }

    function drawTransformed(targetCtx, centerX, centerY, ratio) {
        if (!image) return;
        const scale = baseScale * zoom * ratio;
        targetCtx.save();
        targetCtx.translate(centerX + offsetX * ratio, centerY + offsetY * ratio);
        targetCtx.rotate((rotation * Math.PI) / 180);
        targetCtx.scale(scale, scale);
        targetCtx.drawImage(image, -image.naturalWidth / 2, -image.naturalHeight / 2);
        targetCtx.restore();
    }

    function renderPreview(targetCtx, size) {
        targetCtx.clearRect(0, 0, size, size);
        targetCtx.save();
        targetCtx.beginPath();
        targetCtx.arc(size / 2, size / 2, size / 2, 0, Math.PI * 2);
        targetCtx.clip();
        drawTransformed(targetCtx, size / 2, size / 2, size / CROP_DIAMETER);
        targetCtx.restore();
    }

    function render() {
        ctx.clearRect(0, 0, STAGE_SIZE, STAGE_SIZE);
        ctx.fillStyle = '#1b2430';
        ctx.fillRect(0, 0, STAGE_SIZE, STAGE_SIZE);
        if (!image) return;

        ctx.imageSmoothingEnabled = true;
        ctx.imageSmoothingQuality = 'high';
        drawTransformed(ctx, STAGE_SIZE / 2, STAGE_SIZE / 2, 1);

        // Dark overlay with circular cutout mask
        ctx.save();
        ctx.fillStyle = 'rgba(15, 23, 34, 0.56)';
        ctx.beginPath();
        ctx.rect(0, 0, STAGE_SIZE, STAGE_SIZE);
        ctx.arc(STAGE_SIZE / 2, STAGE_SIZE / 2, CROP_RADIUS, 0, Math.PI * 2, true);
        ctx.fill('evenodd');
        ctx.restore();

        // White guide ring
        ctx.save();
        ctx.strokeStyle = 'rgba(255, 255, 255, 0.92)';
        ctx.lineWidth = 3;
        ctx.beginPath();
        ctx.arc(STAGE_SIZE / 2, STAGE_SIZE / 2, CROP_RADIUS, 0, Math.PI * 2);
        ctx.stroke();
        ctx.restore();

        renderPreview(ctxLg, previewLg.width);
        renderPreview(ctxSm, previewSm.width);
    }

    function setZoom(nextZoom) {
        zoom = Math.max(1, Math.min(4, nextZoom));
        zoomInput.value = String(zoom.toFixed(2));
        clampOffsets();
        render();
    }

    function releaseImage() {
        image = null;
        if (objectUrl) {
            URL.revokeObjectURL(objectUrl);
            objectUrl = null;
        }
    }

    function closeDialog() {
        if (uploading) return;
        if (dialog.open) dialog.close();
        releaseImage();
    }

    function openPicker() {
        if (uploading) return;
        fileInput.click();
    }

    function applyCustomAvatarUrl(url) {
        const headerHost = document.querySelector('.profile-header-user');
        const cardHost = document.querySelector('.profile-sidebar .profile-card-main');
        [headerHost, cardHost].forEach(host => {
            if (!host) return;
            const current = host.querySelector('.avatar');
            if (!current) return;
            const span = document.createElement('span');
            span.className = 'avatar avatar-custom';
            span.setAttribute('aria-hidden', 'true');
            const img = document.createElement('img');
            img.src = url;
            img.alt = '';
            span.appendChild(img);
            current.replaceWith(span);
        });
        if (resetBtn) resetBtn.hidden = false;
        bindAvatarClick();
    }

    function applyDefaultAvatar() {
        if (!defaultTpl) return;
        const headerHost = document.querySelector('.profile-header-user');
        const cardHost = document.querySelector('.profile-sidebar .profile-card-main');
        [headerHost, cardHost].forEach(host => {
            if (!host) return;
            const current = host.querySelector('.avatar');
            if (!current) return;
            const clone = defaultTpl.content.firstElementChild.cloneNode(true);
            current.replaceWith(clone);
        });
        if (resetBtn) resetBtn.hidden = true;
        bindAvatarClick();
    }

    function bindAvatarClick() {
        const el = document.querySelector('.profile-sidebar .profile-card-main .avatar');
        if (!el || el.dataset.avatarBound === '1') return;
        el.dataset.avatarBound = '1';
        el.title = '点击更换头像';
        el.addEventListener('click', openPicker);
    }

    function notify(msg) {
        if (window.showNotice) window.showNotice(msg);
        else window.alert(msg);
    }

    openBtn.addEventListener('click', openPicker);
    if (sidebarAvatar) bindAvatarClick();

    fileInput.addEventListener('change', function () {
        const file = fileInput.files && fileInput.files[0];
        fileInput.value = '';
        if (!file) return;
        if (!file.type || !/^image\/(png|jpeg|gif|webp)$/i.test(file.type)) {
            notify('请选择 PNG、JPG、GIF 或 WebP 格式的图片。');
            return;
        }
        if (file.size > MAX_FILE_BYTES) {
            notify('原图不能超过 20 MB，请选择更小的图片。');
            return;
        }
        releaseImage();
        const url = URL.createObjectURL(file);
        const img = new Image();
        img.onload = function () {
            objectUrl = url;
            image = img;
            resetTransform();
            dialog.showModal();
        };
        img.onerror = function () {
            URL.revokeObjectURL(url);
            notify('无法读取该图片，请换一张图片重试。');
        };
        img.src = url;
    });

    canvas.addEventListener('pointerdown', function (event) {
        if (!image) return;
        dragging = true;
        dragStartX = event.clientX;
        dragStartY = event.clientY;
        startOffsetX = offsetX;
        startOffsetY = offsetY;
        canvas.setPointerCapture(event.pointerId);
    });
    canvas.addEventListener('pointermove', function (event) {
        if (!dragging || !image) return;
        const rect = canvas.getBoundingClientRect();
        const ratio = STAGE_SIZE / (rect.width || 280);
        offsetX = startOffsetX + (event.clientX - dragStartX) * ratio;
        offsetY = startOffsetY + (event.clientY - dragStartY) * ratio;
        clampOffsets();
        render();
    });
    function endDrag(event) {
        if (!dragging) return;
        dragging = false;
        if (event && canvas.hasPointerCapture(event.pointerId)) {
            canvas.releasePointerCapture(event.pointerId);
        }
    }
    canvas.addEventListener('pointerup', endDrag);
    canvas.addEventListener('pointercancel', endDrag);
    canvas.addEventListener('wheel', function (event) {
        if (!image) return;
        event.preventDefault();
        const delta = event.deltaY < 0 ? 0.12 : -0.12;
        setZoom(zoom + delta);
    }, {passive: false});

    zoomInput.addEventListener('input', () => setZoom(Number(zoomInput.value)));
    zoomInBtn.addEventListener('click', () => setZoom(zoom + 0.2));
    zoomOutBtn.addEventListener('click', () => setZoom(zoom - 0.2));
    rotateBtn.addEventListener('click', function () {
        if (!image) return;
        rotation = (rotation + 90) % 360;
        baseScale = computeBaseScale();
        clampOffsets();
        render();
    });
    resetTransformBtn.addEventListener('click', function () {
        if (!image) return;
        resetTransform();
    });
    cancelBtn.addEventListener('click', closeDialog);
    cancelTopBtn.addEventListener('click', closeDialog);
    dialog.addEventListener('cancel', function (event) {
        if (uploading) event.preventDefault();
        else releaseImage();
    });

    saveBtn.addEventListener('click', function () {
        if (!image || uploading) return;
        const outCanvas = document.createElement('canvas');
        outCanvas.width = EXPORT_SIZE;
        outCanvas.height = EXPORT_SIZE;
        const outCtx = outCanvas.getContext('2d');
        outCtx.imageSmoothingEnabled = true;
        outCtx.imageSmoothingQuality = 'high';
        drawTransformed(outCtx, EXPORT_SIZE / 2, EXPORT_SIZE / 2, EXPORT_SIZE / CROP_DIAMETER);

        uploading = true;
        saveBtn.disabled = true;
        saveBtn.textContent = '上传中…';
        outCanvas.toBlob(async function (blob) {
            try {
                if (!blob) throw new Error('裁剪失败，请重试。');
                const response = await fetch('avatar?action=upload', {
                    method: 'POST',
                    headers: {
                        'X-Chat-Upload': '1',
                        'X-Profile-Token': token,
                        'Content-Type': 'image/png'
                    },
                    body: blob
                });
                if (response.status === 401) {
                    window.location.replace(response.headers.get('X-Auth-Redirect') || 'loginForm.jsp');
                    return;
                }
                if (!response.ok) {
                    const text = (await response.text().catch(() => '')).trim();
                    throw new Error(text || '头像保存失败，请稍后重试。');
                }
                const avatarUrl = (await response.text()).trim();
                applyCustomAvatarUrl(avatarUrl);
                if (statusEl) statusEl.textContent = '头像已更新。';
                uploading = false;
                saveBtn.disabled = false;
                saveBtn.textContent = '保存头像';
                closeDialog();
            } catch (error) {
                uploading = false;
                saveBtn.disabled = false;
                saveBtn.textContent = '保存头像';
                notify(error.message || '头像保存失败，请稍后重试。');
            }
        }, 'image/png');
    });

    if (resetBtn) {
        resetBtn.addEventListener('click', async function () {
            if (uploading) return;
            if (!window.confirm('确定恢复为默认文字头像吗？')) return;
            resetBtn.disabled = true;
            try {
                const response = await fetch('avatar?action=reset', {
                    method: 'POST',
                    headers: {
                        'X-Chat-Upload': '1',
                        'X-Profile-Token': token
                    }
                });
                if (response.status === 401) {
                    window.location.replace(response.headers.get('X-Auth-Redirect') || 'loginForm.jsp');
                    return;
                }
                if (!response.ok) {
                    const text = (await response.text().catch(() => '')).trim();
                    throw new Error(text || '恢复默认头像失败，请稍后重试。');
                }
                applyDefaultAvatar();
                if (statusEl) statusEl.textContent = '已恢复默认头像。';
            } catch (error) {
                notify(error.message || '恢复默认头像失败，请稍后重试。');
            } finally {
                resetBtn.disabled = false;
            }
        });
    }
})();
