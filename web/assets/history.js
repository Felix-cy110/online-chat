(function () {
    const list = document.getElementById('messages');
    const older = document.getElementById('older');
    const newer = document.getElementById('newer');
    const latest = document.getElementById('latest');
    const root = document.scrollingElement;
    const roomNo = list.dataset.room || 'public';
    const roomParam = '&room=' + encodeURIComponent(roomNo);
    let polling = false;
    let refreshPending = false;
    let unread = 0;
    let failed = false;
    let jumpMode = list.dataset.newer === 'true';
    const jumpTargetId = list.dataset.jump || '';
    // 提示消失后仍要从上次收到的游标继续，不能退回上一条发言。
    let cursor = (list.lastElementChild && list.lastElementChild.dataset.id) || list.dataset.latest || '0';
    let oldestId = list.firstElementChild ? list.firstElementChild.dataset.id : null;

    function scheduleNotices(container) {
        for (const notice of container.querySelectorAll('.system-message')) {
            window.setTimeout(function () {
                const follow = atBottom();
                const above = notice.getBoundingClientRect().bottom <= 0;
                const height = root.scrollHeight;
                notice.remove();
                groupMessages();
                if (follow) root.scrollTop = root.scrollHeight;
                else if (above) root.scrollTop -= height - root.scrollHeight;
            }, 60000);
        }
    }

    // 分页边界也参与分组，连续五分钟内同一个人的气泡共用头像。
    function groupMessages() {
        let previous;
        for (const row of list.children) {
            const current = row.dataset;
            const newDay = previous && previous.day !== current.day;
            row.classList.toggle('new-day', Boolean(newDay));
            row.classList.toggle('continued', Boolean(previous && current.sender && !newDay &&
                current.sender === previous.sender && current.sent - previous.sent < 300));
            previous = current;
        }
    }

    async function request(url, options) {
        const response = await fetch(url, options);
        const roomRedirect = response.headers.get('X-Room-Redirect');
        if (roomRedirect) {
            window.top.location.replace(roomRedirect);
            throw new Error('房间状态已变更');
        }
        if (response.redirected) {
            window.top.location.replace(response.url);
            throw new Error('登录已过期');
        }
        if (!response.ok) {
            const text = (await response.text().catch(() => '')).trim();
            throw new Error(text || '加载失败');
        }
        return response;
    }

    async function fetchPage(direction, cursor) {
        const response = await request('msgs.jsp?view=messages' + roomParam + '&' + direction + '=' + cursor);
        const doc = new DOMParser().parseFromString(await response.text(), 'text/html');
        return doc.getElementById('messages');
    }

    function createRecalledElement(id, day, text, title) {
        const article = document.createElement('article');
        article.className = 'recalled-message';
        article.dataset.id = id;
        article.dataset.day = day || '';
        if (title) article.title = title;
        const span = document.createElement('span');
        span.textContent = text;
        const del = document.createElement('button');
        del.type = 'button';
        del.className = 'recalled-delete delete-action';
        del.title = '删除（仅自己不可见）';
        del.setAttribute('aria-label', '删除');
        del.textContent = '删除';
        article.append(span, del);
        return article;
    }

    // 仅在加载了其他消息或点赞/撤回状态改变时读取当前范围，空闲轮询无需查询点赞表。
    let likeVersion;
    let likeRequest = 0;
    async function syncLikes() {
        const articles = list.querySelectorAll('.message-row, .recalled-message');
        if (!articles.length) return;
        const sequence = ++likeRequest;
        likeVersion = undefined;
        const response = await request('msgs.jsp?view=likes' + roomParam + '&first=' + articles[0].dataset.id +
            '&last=' + articles[articles.length - 1].dataset.id);
        const doc = new DOMParser().parseFromString(await response.text(), 'text/html');
        if (sequence !== likeRequest) return;
        const likes = doc.getElementById('likes');
        const byId = new Map();
        const recalledById = new Map();
        for (const item of likes.children) {
            if (item.classList.contains('recalled-sync')) {
                recalledById.set(item.dataset.id, item.dataset.text);
            } else {
                byId.set(item.dataset.id, item);
            }
        }
        const follow = atBottom();
        const anchor = !follow && Array.from(articles).find(row => row.getBoundingClientRect().bottom > 0);
        const top = anchor && anchor.getBoundingClientRect().top;
        let replaced = false;
        for (const [id, text] of recalledById) {
            const target = list.querySelector('.message-row[data-id="' + id + '"]');
            if (target) {
                const timeEl = target.querySelector('.sender time');
                target.replaceWith(createRecalledElement(id, target.dataset.day, text, timeEl ? timeEl.textContent : ''));
                replaced = true;
                if (window.parent.clearReplyIfMatches) window.parent.clearReplyIfMatches(id);
            }
            for (const q of list.querySelectorAll('.quoted-text[data-quote-id="' + id + '"]')) {
                if (!q.classList.contains('recalled-quote')) {
                    q.classList.add('recalled-quote');
                    q.removeAttribute('title');
                    q.textContent = '原消息已撤回';
                }
            }
        }
        if (replaced) groupMessages();
        const rows = list.querySelectorAll('.message-row');
        for (const row of rows) {
            const item = byId.get(row.dataset.id);
            const liked = !!item && item.dataset.liked === 'true';
            const action = row.querySelector('.like-action');
            const chip = row.querySelector('.like-chip');
            if (!item && chip.hidden) continue;
            action.setAttribute('aria-pressed', String(liked));
            action.title = chip.title = liked ? '取消点赞' : '点赞';
            action.setAttribute('aria-label', action.title);
            const names = chip.querySelector('.like-names');
            const text = item ? item.textContent : '';
            if (names.textContent !== text) names.textContent = text;
            chip.hidden = !item;
        }
        likeVersion = likes.dataset.version;
        if (follow) root.scrollTop = root.scrollHeight;
        else if (anchor && anchor.isConnected) root.scrollTop += anchor.getBoundingClientRect().top - top;
    }

    async function copyText(text) {
        if (navigator.clipboard && navigator.clipboard.writeText) {
            try {
                await navigator.clipboard.writeText(text);
                return;
            } catch (ignored) {
                // 回退到 textarea 复制方式。
            }
        }
        const temp = document.createElement('textarea');
        temp.value = text;
        temp.style.position = 'fixed';
        temp.style.opacity = '0';
        document.body.appendChild(temp);
        temp.select();
        const ok = document.execCommand('copy');
        temp.remove();
        if (!ok) throw new Error('复制失败');
    }

    function confirmAction(opts) {
        if (window.parent.openConfirm) window.parent.openConfirm(opts);
        else if (window.confirm(opts.message)) opts.onConfirm();
    }

    list.addEventListener('click', async function (event) {
        const button = event.target.closest('.like-action, .like-chip, .reply-action, .copy-action, .recall-action, .delete-action');
        if (!button) return;
        const row = button.closest('.message-row, .recalled-message');
        if (!row) return;
        const id = row.dataset.id;
        if (button.matches('.copy-action')) {
            try {
                await copyText(button.dataset.copy || '');
                button.classList.add('copied');
                button.title = '已复制';
                button.setAttribute('aria-label', '已复制');
                window.setTimeout(function () {
                    button.classList.remove('copied');
                    button.title = '复制';
                    button.setAttribute('aria-label', '复制');
                }, 1500);
            } catch (error) {
                window.parent.showNotice('复制失败，请手动选中文本复制。');
            }
            return;
        }
        if (button.matches('.recall-action')) {
            confirmAction({
                title: '撤回消息',
                message: '确定要撤回这条消息吗？撤回后所有成员将不再看到原文。',
                confirmText: '确认撤回',
                danger: false,
                onConfirm: async () => {
                    try {
                        await request('chatAction', {method: 'POST', body: new URLSearchParams({action: 'recall', room: roomNo, id})});
                        await syncLikes();
                        if (window.parent.refreshRooms) window.parent.refreshRooms();
                    } catch (error) {
                        window.parent.showNotice(error.message || '撤回失败，请稍后重试。');
                    }
                }
            });
            return;
        }
        if (button.matches('.delete-action')) {
            confirmAction({
                title: '删除消息',
                message: '确定要删除这条消息吗？删除后仅您自己看不见，其他成员不受影响。',
                confirmText: '确认删除',
                danger: true,
                onConfirm: async () => {
                    try {
                        await request('chatAction', {method: 'POST', body: new URLSearchParams({action: 'delete', room: roomNo, id})});
                        const follow = atBottom();
                        const height = root.scrollHeight;
                        const above = row.getBoundingClientRect().bottom <= 0;
                        row.remove();
                        groupMessages();
                        if (window.parent.clearReplyIfMatches) window.parent.clearReplyIfMatches(id);
                        if (!list.querySelector('.message-row, .recalled-message, .system-message') && older.hidden) {
                            const empty = document.createElement('p');
                            empty.className = 'empty-state';
                            empty.textContent = '暂无聊天消息';
                            list.appendChild(empty);
                        }
                        if (follow) root.scrollTop = root.scrollHeight;
                        else if (above) root.scrollTop -= height - root.scrollHeight;
                    } catch (error) {
                        window.parent.showNotice(error.message || '删除失败，请稍后重试。');
                    }
                }
            });
            return;
        }
        if (button.matches('.reply-action')) {
            const follow = atBottom();
            const senderLabel = row.querySelector('.mention-user') || row.querySelector('.sender-name');
            window.parent.replyToMessage(id, senderLabel ? senderLabel.dataset.name : '',
                row.querySelector('.bubble-text').textContent);
            if (follow) root.scrollTop = root.scrollHeight;
            return;
        }
        const action = row.querySelector('.like-action');
        if (action.getAttribute('aria-busy') === 'true') return;
        action.setAttribute('aria-busy', 'true');
        try {
            const liked = action.getAttribute('aria-pressed') !== 'true';
            await request('chatAction', {method: 'POST', body: new URLSearchParams({action: 'like', room: roomNo, id, liked})});
            await syncLikes();
        } catch (error) {
            window.parent.showNotice(error.message || '未能更新点赞状态，请稍后重试。');
        } finally {
            action.removeAttribute('aria-busy');
        }
    });

    async function loadOlder() {
        if (older.hidden || older.disabled) return;
        const beforeCursor = oldestId || (list.firstElementChild && list.firstElementChild.dataset.id);
        if (!beforeCursor) return;
        older.disabled = true;
        older.textContent = '正在加载…';
        const anchor = list.firstElementChild;
        try {
            const page = await fetchPage('before', beforeCursor);
            const firstNew = page.firstElementChild;
            if (firstNew && firstNew.dataset.id) oldestId = firstNew.dataset.id;
            // 以原来的第一条消息为锚点，保留请求返回时的阅读位置。
            const content = anchor ? (anchor.querySelector('.bubble') || anchor) : null;
            const top = content ? content.getBoundingClientRect().top : 0;
            list.prepend(...page.children);
            groupMessages();
            older.hidden = page.dataset.older !== 'true';
            older.textContent = '向上滚动或点击加载更早消息';
            if (content) root.scrollTop += content.getBoundingClientRect().top - top;
            syncLikes().catch(showRefreshError);
        } catch (error) {
            older.textContent = '历史消息加载失败，点击重试';
        } finally {
            older.disabled = false;
        }
    }

    function atBottom() {
        return root.scrollHeight - root.scrollTop - root.clientHeight <= 8;
    }

    function updateNotice() {
        if (jumpMode) {
            latest.hidden = false;
            latest.textContent = failed ? '更新失败，点击重试' : '回到最新消息 ↓';
            return;
        }
        if (atBottom()) unread = 0;
        latest.hidden = !failed && !unread;
        latest.textContent = failed ? '更新失败，点击重试' : unread + ' 条新消息 ↓';
    }

    function returnToLatest() {
        const cleanUrl = 'msgs.jsp?view=messages' + roomParam;
        if (window.parent && window.parent.history && window.parent.location) {
            const parentUrl = new URL(window.parent.location.href);
            if (parentUrl.searchParams.has('jump')) {
                parentUrl.searchParams.delete('jump');
                window.parent.history.replaceState(null, '', parentUrl.toString());
            }
        }
        window.location.replace(cleanUrl);
    }

    async function loadNewer() {
        if (!newer || newer.hidden || newer.disabled) return;
        const last = list.lastElementChild;
        if (!last || !last.dataset.id) return;
        newer.disabled = true;
        newer.textContent = '正在加载…';
        try {
            const page = await fetchPage('after', last.dataset.id);
            if (page.childElementCount) {
                cursor = page.lastElementChild.dataset.id;
                list.append(...page.children);
                groupMessages();
            }
            jumpMode = page.dataset.newer === 'true';
            newer.hidden = !jumpMode;
            newer.textContent = '点击加载更晚消息';
            if (!jumpMode) {
                if (page.dataset.latest && Number(page.dataset.latest) > Number(cursor)) {
                    cursor = page.dataset.latest;
                }
                if (window.parent && window.parent.history && window.parent.location) {
                    const parentUrl = new URL(window.parent.location.href);
                    if (parentUrl.searchParams.has('jump')) {
                        parentUrl.searchParams.delete('jump');
                        window.parent.history.replaceState(null, '', parentUrl.toString());
                    }
                }
                if (window.parent.refreshRooms) window.parent.refreshRooms();
            }
            syncLikes().catch(showRefreshError);
            updateNotice();
        } catch (error) {
            newer.textContent = '加载失败，点击重试';
        } finally {
            newer.disabled = false;
        }
    }

    function showRefreshError() {
        failed = true;
        updateNotice();
    }

    async function poll() {
        if (polling || jumpMode) return;
        polling = true;
        try {
            let more;
            let received = false;
            do {
                const page = await fetchPage('after', cursor);
                const follow = atBottom();
                if (page.childElementCount) {
                    const empty = list.querySelector('.empty-state');
                    if (empty) empty.remove();
                    scheduleNotices(page);
                    cursor = page.lastElementChild.dataset.id;
                    const count = page.querySelectorAll('.message-row').length;
                    received = received || count > 0;
                    unread += count;
                    list.append(...page.children);
                    groupMessages();
                    if (follow) root.scrollTop = root.scrollHeight;
                }
                more = page.dataset.newer === 'true';
                if (!more && page.dataset.latest && Number(page.dataset.latest) > Number(cursor)) {
                    cursor = page.dataset.latest;
                }
                if (!more && (received || likeVersion !== page.dataset.version)) await syncLikes();
            } while (more);
            failed = false;
        } catch (error) {
            failed = true;
        } finally {
            polling = false;
            updateNotice();
            if (refreshPending) {
                refreshPending = false;
                poll();
            }
        }
    }

    scheduleNotices(list);
    groupMessages();
    const jumpTarget = jumpTargetId && list.querySelector('[data-id="' + jumpTargetId + '"]');
    if (jumpTarget) {
        jumpTarget.scrollIntoView({block: 'center'});
        jumpTarget.classList.add('jump-highlight');
        window.setTimeout(() => jumpTarget.classList.remove('jump-highlight'), 2600);
    } else {
        root.scrollTop = root.scrollHeight;
    }
    updateNotice();
    syncLikes().catch(showRefreshError);
    window.addEventListener('wheel', function (event) {
        if (event.deltaY < 0 && root.scrollTop === 0) loadOlder();
    }, {passive: true});
    older.addEventListener('click', loadOlder);
    if (newer) newer.addEventListener('click', loadNewer);
    latest.addEventListener('click', function () {
        if (jumpMode) returnToLatest();
        else if (failed) poll();
        else root.scrollTop = root.scrollHeight;
    });
    window.addEventListener('scroll', function () {
        if (root.scrollTop <= 24) loadOlder();
        if (jumpMode || !atBottom()) return;
        if (unread) updateNotice();
    });
    window.setInterval(poll, 10000);
    window.refreshMessages = function () {
        if (jumpMode) {
            returnToLatest();
            return;
        }
        if (polling) refreshPending = true;
        else poll();
    };
})();
