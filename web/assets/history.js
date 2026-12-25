(function () {
    const list = document.getElementById('messages');
    const older = document.getElementById('older');
    const latest = document.getElementById('latest');
    const root = document.scrollingElement;
    const roomNo = list.dataset.room || 'public';
    const roomParam = '&room=' + encodeURIComponent(roomNo);
    let polling = false;
    let refreshPending = false;
    let unread = 0;
    let failed = false;
    // 提示消失后仍要从上次收到的游标继续，不能退回上一条发言。
    let cursor = (list.lastElementChild && list.lastElementChild.dataset.id) || list.dataset.latest || '0';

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
        if (!response.ok) throw new Error('加载失败');
        return response;
    }

    async function fetchPage(direction, cursor) {
        const response = await request('msgs.jsp?view=messages' + roomParam + '&' + direction + '=' + cursor);
        const doc = new DOMParser().parseFromString(await response.text(), 'text/html');
        return doc.getElementById('messages');
    }

    // 仅在加载了其他消息或点赞状态改变时读取当前范围，空闲轮询无需查询点赞表。
    let likeVersion;
    let likeRequest = 0;
    async function syncLikes() {
        const rows = list.querySelectorAll('.message-row');
        if (!rows.length) return;
        const sequence = ++likeRequest;
        likeVersion = undefined;
        const response = await request('msgs.jsp?view=likes' + roomParam + '&first=' + rows[0].dataset.id +
            '&last=' + rows[rows.length - 1].dataset.id);
        const doc = new DOMParser().parseFromString(await response.text(), 'text/html');
        if (sequence !== likeRequest) return;
        const likes = doc.getElementById('likes');
        const byId = new Map(Array.from(likes.children, item => [item.dataset.id, item]));
        const follow = atBottom();
        const anchor = !follow && Array.from(rows).find(row => row.getBoundingClientRect().bottom > 0);
        const top = anchor && anchor.getBoundingClientRect().top;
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
        else if (anchor) root.scrollTop += anchor.getBoundingClientRect().top - top;
    }

    list.addEventListener('click', async function (event) {
        const button = event.target.closest('.like-action, .like-chip, .reply-action');
        if (!button) return;
        const row = button.closest('.message-row');
        const id = row.dataset.id;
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
            window.parent.showNotice('未能更新点赞状态，请稍后重试。');
        } finally {
            action.removeAttribute('aria-busy');
        }
    });

    async function loadOlder() {
        if (older.hidden || older.disabled) return;
        older.disabled = true;
        older.textContent = '正在加载…';
        const anchor = list.firstElementChild;
        try {
            const page = await fetchPage('before', anchor.dataset.id);
            // 以原来的第一条消息为锚点，保留请求返回时的阅读位置。
            const content = anchor.querySelector('.bubble') || anchor;
            const top = content.getBoundingClientRect().top;
            list.prepend(...page.children);
            groupMessages();
            older.hidden = page.dataset.older !== 'true';
            older.textContent = '向上滚动或点击加载更早消息';
            root.scrollTop += content.getBoundingClientRect().top - top;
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
        if (atBottom()) unread = 0;
        latest.hidden = !failed && !unread;
        latest.textContent = failed ? '更新失败，点击重试' : unread + ' 条新消息 ↓';
    }

    function showRefreshError() {
        failed = true;
        updateNotice();
    }

    async function poll() {
        if (polling) return;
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
    root.scrollTop = root.scrollHeight;
    syncLikes().catch(showRefreshError);
    window.addEventListener('wheel', function (event) {
        if (event.deltaY < 0 && root.scrollTop === 0) loadOlder();
    }, {passive: true});
    older.addEventListener('click', loadOlder);
    latest.addEventListener('click', function () {
        if (failed) poll();
        else root.scrollTop = root.scrollHeight;
    });
    window.addEventListener('scroll', function () {
        if (root.scrollTop <= 24) loadOlder();
        if (!atBottom()) return;
        if (unread) updateNotice();
    });
    window.setInterval(poll, 10000);
    window.refreshMessages = function () {
        if (polling) refreshPending = true;
        else poll();
    };
})();
