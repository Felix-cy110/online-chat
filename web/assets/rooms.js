(function () {
    const roomNo = document.body.dataset.room || 'public';
    const roomType = document.body.dataset.roomType || 'public';
    const token = document.body.dataset.roomToken || '';
    const roomsPanel = document.getElementById('rooms-panel');
    const toggleRooms = document.getElementById('toggle-rooms');
    const roomsList = document.getElementById('rooms-list');
    const createDialog = document.getElementById('create-room-dialog');
    const joinDialog = document.getElementById('join-room-dialog');
    const startDmDialog = document.getElementById('start-dm-dialog');
    const dmUserSearch = document.getElementById('dm-user-search');
    const dmUserList = document.getElementById('dm-user-list');
    const dmPeerStatus = document.getElementById('dm-peer-status');
    const dmHeaderAvatar = document.querySelector('.dm-header-avatar');
    const infoDialog = document.getElementById('room-info-dialog');
    const editDialog = document.getElementById('edit-room-dialog');
    const roomTitle = document.getElementById('room-title');
    const roomBanner = document.getElementById('room-banner');
    const roomBannerText = document.getElementById('room-banner-text');
    const infoName = document.getElementById('info-room-name');
    const infoDesc = document.getElementById('info-room-desc');
    const infoAnnouncement = document.getElementById('info-room-announcement');
    const confirmDialog = document.getElementById('confirm-dialog');
    const confirmTitle = document.getElementById('confirm-title');
    const confirmMessage = document.getElementById('confirm-message');
    const confirmOk = document.getElementById('confirm-ok');
    const confirmCancel = document.getElementById('confirm-cancel');
    const openSearch = document.getElementById('open-search');
    const searchDialog = document.getElementById('search-dialog');
    const searchForm = document.getElementById('global-search-form');
    const searchInput = document.getElementById('global-search-input');
    const searchResults = document.getElementById('search-results');
    const searchStatus = document.getElementById('search-status');
    const searchLoadMore = document.getElementById('search-load-more');
    const searchTabs = searchDialog ? Array.from(searchDialog.querySelectorAll('.search-tab')) : [];

    function authRedirectUrl(response) {
        return response.headers.get('X-Auth-Redirect') || (response.redirected ? response.url : 'loginForm.jsp');
    }
    const membersFrame = document.querySelector('#members-panel iframe');
    const messagesFrame = document.querySelector('.conversation-panel');
    let confirmAction = null;

    function readMeta(root) {
        const meta = root && root.querySelector('.rooms-meta');
        if (!meta || meta.dataset.roomNo !== roomNo) return null;
        if (meta.dataset.roomType === 'dm') {
            return {
                type: 'dm',
                name: meta.dataset.roomName || '',
                peerOnline: meta.dataset.peerOnline === 'true'
            };
        }
        return {
            type: 'room',
            name: meta.dataset.roomName || '',
            description: meta.dataset.roomDesc || '',
            announcement: meta.dataset.roomAnnouncement || ''
        };
    }

    let currentMeta = readMeta(roomsList) || {
        type: roomType,
        name: roomTitle ? roomTitle.textContent : '',
        description: '',
        announcement: ''
    };

    let totalUnread = 0;

    function readTotalUnread(root) {
        const summary = root && root.querySelector('.sidebar-summary');
        const value = summary ? Number(summary.dataset.totalUnread || '0') : 0;
        return Number.isFinite(value) && value > 0 ? Math.floor(value) : 0;
    }

    function updateDocumentTitle() {
        const base = (currentMeta && currentMeta.name ? currentMeta.name : (roomTitle ? roomTitle.textContent : '')) + ' · 在线交流系统';
        const prefix = totalUnread > 0 ? '(' + (totalUnread > 99 ? '99+' : totalUnread) + ') ' : '';
        document.title = prefix + base;
    }

    function updateToggleRoomsLabel() {
        if (!toggleRooms || !roomsPanel) return;
        const base = roomsPanel.hidden ? '展开房间列表' : '收起房间列表';
        toggleRooms.title = totalUnread > 0 ? base + '（' + (totalUnread > 99 ? '99+' : totalUnread) + ' 条未读消息）' : base;
    }

    function applyUnreadSummary(total) {
        totalUnread = total;
        if (toggleRooms) toggleRooms.classList.toggle('has-unread', total > 0);
        updateToggleRoomsLabel();
        updateDocumentTitle();
    }

    function applyMeta(meta) {
        if (!meta) return;
        currentMeta = meta;
        if (roomTitle) roomTitle.textContent = meta.name;
        updateDocumentTitle();
        if (meta.type === 'dm') {
            if (dmPeerStatus) {
                dmPeerStatus.textContent = meta.peerOnline ? '在线' : '离线';
                dmPeerStatus.classList.toggle('online', meta.peerOnline);
                dmPeerStatus.classList.toggle('offline', !meta.peerOnline);
            }
            if (dmHeaderAvatar) dmHeaderAvatar.classList.toggle('is-online', meta.peerOnline);
            return;
        }
        const dissolveTarget = document.getElementById('dissolve-room');
        if (dissolveTarget) dissolveTarget.dataset.name = meta.name;
        const leaveTarget = document.getElementById('leave-room');
        if (leaveTarget) leaveTarget.dataset.name = meta.name;
        if (roomBanner && roomBannerText) {
            roomBanner.hidden = !meta.announcement;
            roomBannerText.textContent = meta.announcement;
        }
        if (infoName) infoName.textContent = meta.name;
        if (infoDesc) infoDesc.textContent = meta.description || '暂无房间简介';
        if (infoAnnouncement) infoAnnouncement.textContent = meta.announcement || '暂无房间公告';
    }

    if (toggleRooms && roomsPanel) {
        toggleRooms.addEventListener('click', function () {
            roomsPanel.hidden = !roomsPanel.hidden;
            toggleRooms.setAttribute('aria-expanded', String(!roomsPanel.hidden));
            updateToggleRoomsLabel();
        });
    }
    applyUnreadSummary(readTotalUnread(roomsList));

    function openDialog(dialog, focusSelector) {
        if (!dialog || !dialog.showModal) return;
        const form = dialog.querySelector('form');
        if (form) form.reset();
        dialog.showModal();
        const field = focusSelector && dialog.querySelector(focusSelector);
        if (field) field.focus();
    }

    document.querySelectorAll('.room-dialog .dialog-cancel').forEach(btn => {
        btn.addEventListener('click', () => {
            const dlg = btn.closest('dialog');
            if (dlg && dlg.close) dlg.close();
        });
    });

    const openCreate = document.getElementById('open-create-room');
    if (openCreate) openCreate.addEventListener('click', () => openDialog(createDialog, '#create-room-name'));
    const openJoin = document.getElementById('open-join-room');
    if (openJoin) openJoin.addEventListener('click', () => openDialog(joinDialog, '#join-room-no'));

    function filterDmUsers() {
        if (!dmUserList || !dmUserSearch) return;
        const keyword = dmUserSearch.value.trim().toLowerCase();
        const items = dmUserList.querySelectorAll('.dm-picker-item');
        let visible = 0;
        items.forEach(item => {
            const matched = !keyword || (item.dataset.search || '').includes(keyword);
            item.hidden = !matched;
            if (matched) visible++;
        });
        let empty = dmUserList.querySelector('.dm-filter-empty');
        if (items.length && visible === 0) {
            if (!empty) {
                empty = document.createElement('p');
                empty.className = 'dm-picker-empty dm-filter-empty';
                empty.textContent = '未找到匹配的成员';
                dmUserList.appendChild(empty);
            }
            empty.hidden = false;
        } else if (empty) {
            empty.hidden = true;
        }
    }

    async function loadDmUsers() {
        if (!dmUserList) return;
        const loading = document.createElement('p');
        loading.className = 'dm-picker-empty';
        loading.textContent = '正在加载成员列表…';
        dmUserList.replaceChildren(loading);
        try {
            const response = await fetch('msgs.jsp?view=dmUsers');
            if (response.status === 401 || response.redirected) {
                window.location.replace(authRedirectUrl(response));
                return;
            }
            if (!response.ok) throw new Error();
            const doc = new DOMParser().parseFromString(await response.text(), 'text/html');
            dmUserList.replaceChildren(...doc.body.children);
            filterDmUsers();
        } catch (error) {
            loading.textContent = '成员列表加载失败，请关闭重试。';
        }
    }

    const openStartDm = document.getElementById('open-start-dm');
    if (openStartDm && startDmDialog) {
        openStartDm.addEventListener('click', () => {
            if (dmUserSearch) dmUserSearch.value = '';
            startDmDialog.showModal();
            if (dmUserSearch) dmUserSearch.focus();
            loadDmUsers();
        });
    }
    if (dmUserSearch) dmUserSearch.addEventListener('input', filterDmUsers);

    function openInfoDialog() {
        if (!infoDialog || !infoDialog.showModal) return;
        applyMeta(currentMeta);
        infoDialog.showModal();
    }

    function openEditDialog(roomData) {
        if (!editDialog || !editDialog.showModal) return;
        if (infoDialog && infoDialog.open) infoDialog.close();
        const target = roomData || {
            roomNo,
            name: currentMeta.name,
            description: currentMeta.description,
            announcement: currentMeta.announcement
        };
        const targetInput = document.getElementById('edit-room-target');
        const noInput = document.getElementById('edit-room-no');
        const nameInput = document.getElementById('edit-room-name');
        const descInput = document.getElementById('edit-room-desc');
        const annInput = document.getElementById('edit-room-announcement');
        if (targetInput) targetInput.value = target.roomNo;
        if (noInput) noInput.value = target.roomNo;
        if (nameInput) nameInput.value = target.name;
        if (descInput) descInput.value = target.description;
        if (annInput) annInput.value = target.announcement;
        editDialog.showModal();
        if (nameInput) nameInput.focus();
    }

    const openInfo = document.getElementById('open-room-info');
    if (openInfo) openInfo.addEventListener('click', openInfoDialog);
    const openBannerInfo = document.getElementById('open-banner-info');
    if (openBannerInfo) openBannerInfo.addEventListener('click', openInfoDialog);
    const infoEditBtn = document.getElementById('info-edit-btn');
    if (infoEditBtn) infoEditBtn.addEventListener('click', () => openEditDialog());

    function openConfirm(opts) {
        if (!confirmDialog || !confirmDialog.showModal) {
            if (window.confirm(opts.message)) opts.onConfirm();
            return;
        }
        confirmTitle.textContent = opts.title || '确认操作';
        confirmMessage.textContent = opts.message || '';
        confirmOk.textContent = opts.confirmText || '确定';
        confirmOk.classList.toggle('danger-solid', Boolean(opts.danger));
        confirmAction = opts.onConfirm;
        confirmDialog.showModal();
        confirmCancel.focus();
    }

    if (confirmCancel) confirmCancel.addEventListener('click', () => {
        confirmAction = null;
        confirmDialog.close();
    });
    if (confirmOk) confirmOk.addEventListener('click', () => {
        const fn = confirmAction;
        confirmAction = null;
        confirmDialog.close();
        if (fn) fn();
    });
    if (confirmDialog) confirmDialog.addEventListener('close', () => {
        confirmAction = null;
    });

    const codeBtn = document.querySelector('.room-code');
    if (codeBtn) {
        const originalText = codeBtn.textContent;
        codeBtn.addEventListener('click', async function () {
            const code = codeBtn.dataset.room;
            try {
                if (navigator.clipboard && navigator.clipboard.writeText) {
                    await navigator.clipboard.writeText(code);
                } else {
                    const temp = document.createElement('input');
                    temp.value = code;
                    document.body.appendChild(temp);
                    temp.select();
                    document.execCommand('copy');
                    temp.remove();
                }
                codeBtn.textContent = '已复制 ' + code;
                setTimeout(() => { codeBtn.textContent = originalText; }, 1600);
            } catch (error) {
                window.showNotice('房间号：' + code);
            }
        });
    }

    async function postRoomAction(params) {
        const body = new URLSearchParams(Object.assign({token, currentRoom: roomNo}, params));
        const response = await fetch('roomAction', {
            method: 'POST',
            headers: {'X-Chat-Action': '1'},
            body
        });
        if (response.status === 401 || response.redirected) {
            window.location.replace(authRedirectUrl(response));
            return false;
        }
        const redirect = response.headers.get('X-Room-Redirect');
        if (redirect) {
            window.location.replace(redirect);
            return false;
        }
        if (!response.ok) {
            const text = (await response.text().catch(() => '')).trim();
            window.showNotice(text || '操作失败，请稍后重试。');
            return false;
        }
        return true;
    }

    const dissolveBtn = document.getElementById('dissolve-room');
    if (dissolveBtn) {
        dissolveBtn.addEventListener('click', function () {
            const name = dissolveBtn.dataset.name;
            const targetRoom = dissolveBtn.dataset.room;
            openConfirm({
                title: '注销房间',
                message: '确定要注销房间「' + name + '」吗？注销后所有成员将无法再进入，该房间的聊天记录与附件也将被清除。',
                confirmText: '确认注销',
                danger: true,
                onConfirm: () => postRoomAction({action: 'dissolve', room: targetRoom})
            });
        });
    }

    const leaveBtn = document.getElementById('leave-room');
    if (leaveBtn) {
        leaveBtn.addEventListener('click', function () {
            const name = leaveBtn.dataset.name;
            const targetRoom = leaveBtn.dataset.room;
            openConfirm({
                title: '退出房间',
                message: '确定要退出房间「' + name + '」吗？退出后如需再次进入需要重新申请。',
                confirmText: '确认退出',
                danger: false,
                onConfirm: () => postRoomAction({action: 'leave', room: targetRoom})
            });
        });
    }

    let refreshing = false;
    async function refreshRooms() {
        if (!roomsList || refreshing) return;
        refreshing = true;
        try {
            const response = await fetch('roomsSidebar?current=' + encodeURIComponent(roomNo));
            if (response.status === 401 || response.redirected) {
                window.location.replace(authRedirectUrl(response));
                return;
            }
            if (!response.ok) return;
            const html = await response.text();
            const doc = new DOMParser().parseFromString(html, 'text/html');
            const scrollTop = roomsList.scrollTop;
            roomsList.replaceChildren(...doc.body.children);
            roomsList.scrollTop = scrollTop;
            const synced = readMeta(roomsList);
            if (synced) applyMeta(synced);
            applyUnreadSummary(readTotalUnread(roomsList));
        } catch (error) {
            // 保持现有列表，等待下次轮询重试。
        } finally {
            refreshing = false;
        }
    }

    if (roomsList) {
        let navTimer = null;
        roomsList.addEventListener('click', async function (event) {
            const btn = event.target.closest('[data-cancel-room]');
            if (btn) {
                btn.disabled = true;
                try {
                    const ok = await postRoomAction({action: 'cancelApply', room: btn.dataset.cancelRoom});
                    if (ok) await refreshRooms();
                } finally {
                    btn.disabled = false;
                }
                return;
            }
            const item = event.target.closest('a.room-item[data-owner="true"]');
            if (!item || event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) {
                return;
            }
            event.preventDefault();
            clearTimeout(navTimer);
            if (item.classList.contains('active')) return;
            if (event.detail === 1) {
                const href = item.href;
                navTimer = setTimeout(() => { window.location.href = href; }, 220);
            }
        });
        roomsList.addEventListener('dblclick', function (event) {
            const item = event.target.closest('a.room-item[data-owner="true"]');
            if (!item) return;
            clearTimeout(navTimer);
            event.preventDefault();
            openEditDialog({
                roomNo: item.dataset.roomNo,
                name: item.dataset.roomName || '',
                description: item.dataset.roomDesc || '',
                announcement: item.dataset.roomAnnouncement || ''
            });
        });
    }

    function reloadMembersAndMessages() {
        if (membersFrame && membersFrame.contentWindow) {
            membersFrame.contentWindow.location.reload();
        }
        if (messagesFrame && messagesFrame.contentWindow && messagesFrame.contentWindow.refreshMessages) {
            messagesFrame.contentWindow.refreshMessages();
        }
        refreshRooms();
    }

    window.handleRoomMemberAction = async function (action, account, name) {
        if (action === 'kick') {
            openConfirm({
                title: '踢出成员',
                message: '确定要将「' + name + '」移出当前房间吗？移出后对方需要重新申请并等待房主同意。',
                confirmText: '确认踢出',
                danger: true,
                onConfirm: async () => {
                    const ok = await postRoomAction({action: 'kick', room: roomNo, account});
                    if (ok) reloadMembersAndMessages();
                }
            });
            return;
        }
        if (action === 'approve' || action === 'reject') {
            const ok = await postRoomAction({action, room: roomNo, account});
            if (ok) reloadMembersAndMessages();
        }
    };

    window.startDirectChat = async function (account) {
        if (!account) return;
        await postRoomAction({action: 'openDm', account});
    };

    document.addEventListener('click', function (event) {
        const dmBtn = event.target.closest('[data-dm-account]');
        if (!dmBtn) return;
        event.preventDefault();
        dmBtn.disabled = true;
        window.startDirectChat(dmBtn.dataset.dmAccount).finally(() => { dmBtn.disabled = false; });
    });

    let searchScope = 'all';
    let searchLastId = 0;
    let searchTimer = null;
    let searchSeq = 0;

    function setSearchEmpty(text) {
        if (!searchResults) return;
        const p = document.createElement('p');
        p.className = 'search-empty';
        p.textContent = text;
        searchResults.replaceChildren(p);
    }

    async function runGlobalSearch(append) {
        if (!searchInput || !searchResults) return;
        const q = searchInput.value.trim();
        if (!q) {
            searchSeq++;
            if (searchStatus) searchStatus.textContent = '快捷键：⌘K / Ctrl+K';
            if (searchLoadMore) searchLoadMore.hidden = true;
            searchLastId = 0;
            setSearchEmpty('输入关键词，搜索公共聊天室、已加入房间及私聊的全部历史消息。');
            return;
        }
        const seq = ++searchSeq;
        if (!append) {
            searchLastId = 0;
            if (searchLoadMore) searchLoadMore.hidden = true;
            if (searchStatus) searchStatus.textContent = '正在搜索…';
        } else if (searchLoadMore) {
            searchLoadMore.disabled = true;
            searchLoadMore.textContent = '正在加载…';
        }
        try {
            const params = new URLSearchParams({q, scope: searchScope});
            if (append && searchLastId > 0) params.set('before', String(searchLastId));
            const response = await fetch('searchMessages?' + params.toString());
            if (response.status === 401 || response.redirected) {
                window.location.replace(authRedirectUrl(response));
                return;
            }
            if (!response.ok) throw new Error();
            const html = await response.text();
            if (seq !== searchSeq) return;
            const doc = new DOMParser().parseFromString(html, 'text/html');
            const meta = doc.querySelector('.search-meta');
            const hasMore = meta && meta.dataset.hasMore === 'true';
            const lastId = meta ? Number(meta.dataset.lastId || '0') : 0;
            const nodes = Array.from(doc.body.children).filter(el => !el.classList.contains('search-meta'));
            if (append) {
                searchResults.append(...nodes);
            } else {
                searchResults.replaceChildren(...nodes);
                searchResults.scrollTop = 0;
            }
            searchLastId = lastId;
            if (searchLoadMore) {
                searchLoadMore.hidden = !hasMore;
                searchLoadMore.disabled = false;
                searchLoadMore.textContent = '加载更多结果';
            }
            const totalShown = searchResults.querySelectorAll('.search-result-item').length;
            if (searchStatus) {
                searchStatus.textContent = totalShown === 0
                    ? '未找到匹配消息'
                    : '已找到 ' + totalShown + (hasMore ? '+' : '') + ' 条相关消息';
            }
        } catch (error) {
            if (seq !== searchSeq) return;
            if (searchStatus) searchStatus.textContent = '搜索失败，请稍后重试。';
            if (searchLoadMore) {
                searchLoadMore.disabled = false;
                searchLoadMore.textContent = '重试加载更多';
            }
            if (!append) setSearchEmpty('搜索请求失败，请检查网络或重试。');
        }
    }

    function openGlobalSearch() {
        if (!searchDialog || !searchDialog.showModal) return;
        if (!searchDialog.open) searchDialog.showModal();
        if (searchInput) {
            searchInput.focus();
            searchInput.select();
        }
    }

    if (openSearch) openSearch.addEventListener('click', openGlobalSearch);
    if (searchForm) {
        searchForm.addEventListener('submit', function (event) {
            event.preventDefault();
            clearTimeout(searchTimer);
            runGlobalSearch(false);
        });
    }
    if (searchInput) {
        searchInput.addEventListener('input', function () {
            clearTimeout(searchTimer);
            searchTimer = setTimeout(() => runGlobalSearch(false), 260);
        });
    }
    searchTabs.forEach(tab => {
        tab.addEventListener('click', function () {
            searchScope = tab.dataset.scope || 'all';
            searchTabs.forEach(other => {
                const active = other === tab;
                other.classList.toggle('active', active);
                other.setAttribute('aria-selected', String(active));
            });
            clearTimeout(searchTimer);
            runGlobalSearch(false);
        });
    });
    if (searchLoadMore) {
        searchLoadMore.addEventListener('click', () => runGlobalSearch(true));
    }
    if (searchResults) {
        searchResults.addEventListener('click', function (event) {
            const item = event.target.closest('.search-result-item');
            if (!item || event.button !== 0 || event.metaKey || event.ctrlKey || event.shiftKey || event.altKey) {
                return;
            }
            if (item.dataset.room === roomNo && messagesFrame) {
                event.preventDefault();
                if (searchDialog && searchDialog.open) searchDialog.close();
                const jumpId = item.dataset.msgId;
                const frameUrl = 'msgs.jsp?view=messages&room=' + encodeURIComponent(roomNo) + '&jump=' + encodeURIComponent(jumpId);
                messagesFrame.src = frameUrl;
                if (window.history && window.history.replaceState) {
                    const url = new URL(window.location.href);
                    url.searchParams.set('room', roomNo);
                    url.searchParams.set('jump', jumpId);
                    window.history.replaceState(null, '', url.toString());
                }
            }
        });
    }
    document.addEventListener('keydown', function (event) {
        if ((event.metaKey || event.ctrlKey) && event.key.toLowerCase() === 'k') {
            event.preventDefault();
            openGlobalSearch();
        }
    });

    window.openGlobalSearch = openGlobalSearch;
    window.openConfirm = openConfirm;
    window.refreshRooms = refreshRooms;
    window.setInterval(refreshRooms, 10000);
})();
