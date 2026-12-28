(function () {
    const form = document.querySelector('.composer');
    const input = form.elements.msg;
    const roomNo = form.elements.room ? form.elements.room.value : 'public';
    const picker = document.getElementById('file-picker');
    const tray = document.getElementById('attachments');
    const panel = document.querySelector('.conversation-panel');
    const viewer = document.getElementById('image-viewer');
    const maxSize = 1024 * 1024 * 1024;
    const chunkSize = 5 * 1024 * 1024;
    const items = [];
    let busy = false;

    window.viewImage = function (url, name) {
        const image = viewer.querySelector('img');
        image.alt = name;
        image.src = url + '&view=image';
        viewer.querySelector('a').href = url;
        viewer.querySelector('a').download = name;
        viewer.showModal();
    };
    viewer.querySelector('button').onclick = () => viewer.close();
    viewer.addEventListener('close', () => viewer.querySelector('img').removeAttribute('src'));
    viewer.onclick = event => { if (event.target === viewer) viewer.close(); };

    function updateTray() {
        input.required = !items.some(item => item.state === 'draft');
        const chat = panel.contentDocument && panel.contentDocument.scrollingElement;
        const follow = chat && chat.scrollHeight - chat.scrollTop - chat.clientHeight <= 8;
        tray.hidden = !items.length;
        if (follow) {
            panel.getBoundingClientRect();
            chat.scrollTop = chat.scrollHeight;
        }
    }

    function remove(item) {
        const index = items.indexOf(item);
        if (index < 0) return;
        items.splice(index, 1);
        if (item.url) URL.revokeObjectURL(item.url);
        item.card.remove();
        updateTray();
    }

    function addFiles(files) {
        let tooLarge = false;
        for (const file of files) {
            if (file.size > maxSize) {
                tooLarge = true;
                continue;
            }
            const card = document.getElementById('file-card').content.firstElementChild.cloneNode(true);
            const item = {card, file, state: 'draft', status: card.querySelector('small'),
                progress: card.querySelector('progress'), cancel: card.querySelector('.remove')};
            card.querySelector('strong').textContent = card.title = file.name;
            item.status.textContent = file.size < 1024 ? file.size + ' B' : file.size < 1048576
                ? (file.size / 1024).toFixed(1) + ' KB' : (file.size / 1048576).toFixed(1) + ' MB';
            if (/^image\/(png|jpeg|gif|webp)$/.test(file.type) && file.size <= 32 * 1048576) {
                const image = new Image();
                image.alt = '';
                image.onload = () => card.querySelector('.upload-icon').replaceWith(image);
                image.src = item.url = URL.createObjectURL(file);
            }
            item.cancel.onclick = function () {
                if (item.state === 'uploading') {
                    item.cancel.disabled = true;
                    item.status.textContent = '正在取消…';
                    item.controller.abort();
                } else remove(item);
                input.focus();
            };
            card.querySelector('.retry').onclick = function () {
                this.hidden = true;
                item.state = 'queued';
                item.status.textContent = '等待上传';
                uploadNext();
            };
            tray.appendChild(card);
            items.push(item);
        }
        updateTray();
        input.focus();
        if (tooLarge) window.showNotice('单个附件不能超过 1 GB，已跳过超出限制的文件。');
    }

    document.getElementById('attach').onclick = () => picker.click();
    picker.onchange = function () {
        addFiles(picker.files);
        picker.value = '';
    };
    input.addEventListener('paste', function (event) {
        const data = event.clipboardData;
        if (!data) return;
        const files = data.files.length ? data.files :
            Array.from(data.items || []).filter(item => item.kind === 'file').map(item => item.getAsFile()).filter(Boolean);
        if (!files.length) return;
        event.preventDefault();
        addFiles(files);
    });
    window.handleFileDrop = function (event) {
        const data = event.dataTransfer;
        if (!data || !Array.from(data.types).includes('Files')) return;
        event.preventDefault();
        if (event.type === 'drop') addFiles(data.files);
        else data.dropEffect = 'copy';
    };
    document.addEventListener('dragover', window.handleFileDrop);
    document.addEventListener('drop', window.handleFileDrop);

    function refresh() {
        const chat = panel.contentWindow;
        if (chat.refreshMessages) chat.refreshMessages();
    }

    async function send(action, body, signal) {
        const response = await fetch('attachment?action=' + action, {
            method: 'POST', headers: {'X-Chat-Upload': '1'}, body, signal
        });
        const roomRedirect = response.headers.get('X-Room-Redirect');
        if (roomRedirect) {
            window.location.replace(roomRedirect);
            throw new Error('房间状态已变更');
        }
        if (response.status === 401) {
            window.location.replace(response.headers.get('X-Auth-Redirect') || 'loginForm.jsp');
            throw new Error('登录已失效');
        }
        if (!response.ok) throw new Error('上传失败');
        return response.text();
    }

    // 每个会话逐个传输；文字消息走独立请求，避免整页跳转中断上传。
    async function uploadNext() {
        if (busy) return;
        const item = items.find(entry => entry.state === 'queued');
        if (!item) return;
        busy = true;
        item.state = 'uploading';
        item.controller = new AbortController();
        item.cancel.title = '取消上传';
        item.cancel.setAttribute('aria-label', item.cancel.title);
        const {file, progress, status, controller} = item;
        const signal = controller.signal;
        progress.hidden = false;
        progress.value = 0;
        status.textContent = '上传中 0%';
        let id;
        try {
            id = await send('start', new URLSearchParams({room: roomNo, name: file.name, size: file.size}));
            if (signal.aborted) throw new Error();
            for (let offset = 0; offset < file.size; offset += chunkSize) {
                const end = Math.min(file.size, offset + chunkSize);
                await send('chunk&id=' + id + '&offset=' + offset, file.slice(offset, end), signal);
                progress.value = Math.floor(100 * end / file.size);
                status.textContent = '上传中 ' + progress.value + '%';
            }
            if (signal.aborted) throw new Error();
            item.cancel.disabled = true;
            status.textContent = '正在保存…';
            await send('finish', new URLSearchParams({id, msg: item.caption, replyTo: item.replyTo}));
            remove(item);
            refresh();
        } catch (error) {
            if (id) await send('cancel', new URLSearchParams({id})).catch(() => {});
            if (signal.aborted) {
                remove(item);
            } else {
                item.state = 'failed';
                item.cancel.disabled = false;
                item.cancel.title = '移除附件';
                item.cancel.setAttribute('aria-label', item.cancel.title);
                item.card.querySelector('.retry').hidden = false;
                progress.hidden = true;
                status.textContent = '上传失败';
                window.showNotice('附件未能发送，请检查网络后点击重试。');
            }
        } finally {
            busy = false;
            uploadNext();
        }
    }

    let posting = false;
    function clearDraft() {
        input.value = '';
        input.dispatchEvent(new Event('input'));
        window.replyToMessage('');
    }

    form.addEventListener('submit', async function (event) {
        event.preventDefault();
        const drafts = items.filter(item => item.state === 'draft');
        const draft = input.value;
        const msg = draft.trim();
        const replyTo = form.elements.replyTo.value;
        if (posting || (!drafts.length && !msg)) return;
        if (drafts.length) {
            clearDraft();
            drafts.forEach(function (item, index) {
                item.state = 'queued';
                item.caption = index === 0 ? msg : '';
                item.replyTo = replyTo;
                item.status.textContent = '等待上传';
            });
            updateTray();
            uploadNext();
            return;
        }
        posting = true;
        try {
            const response = await fetch(form.action, {
                method: 'POST', body: new URLSearchParams({action: 'text', room: roomNo, msg, replyTo})
            });
            const roomRedirect = response.headers.get('X-Room-Redirect');
            if (roomRedirect) return window.location.replace(roomRedirect);
            if (response.redirected) return window.location.replace(response.url);
            if (response.status !== 204) throw new Error();
            if (input.value === draft && form.elements.replyTo.value === replyTo) clearDraft();
            refresh();
        } catch (error) {
            window.showNotice('文字消息未能发送，请重试。');
        } finally {
            posting = false;
        }
    });
})();
