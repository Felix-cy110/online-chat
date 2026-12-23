(function () {
    const list = document.getElementById('messages');
    const older = document.getElementById('older');
    const latest = document.getElementById('latest');
    const root = document.scrollingElement;
    let polling = false;
    let unread = 0;
    let failed = false;
    let oldest = Number(list.dataset.oldest);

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

    async function fetchPage(direction, cursor) {
        const response = await fetch('msgs.jsp?view=messages&' + direction + '=' + cursor);
        if (response.redirected) {
            window.top.location.replace(response.url);
            throw new Error('登录已过期');
        }
        if (!response.ok) throw new Error('加载失败');
        const doc = new DOMParser().parseFromString(await response.text(), 'text/html');
        return doc.getElementById('messages');
    }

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
            oldest = Math.max(oldest, Number(page.dataset.oldest));
            older.hidden = Number(list.firstElementChild.dataset.id) <= oldest;
            older.textContent = '向上滚动或点击加载更早消息';
            root.scrollTop += content.getBoundingClientRect().top - top;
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

    async function poll() {
        if (polling) return;
        polling = true;
        try {
            let more;
            do {
                const last = list.lastElementChild;
                const page = await fetchPage('after', (last && last.dataset.id) || '0');
                const follow = atBottom();
                if (page.childElementCount) {
                    if (last && !last.dataset.id) last.remove();
                    unread += page.childElementCount;
                    list.append(...page.children);
                    groupMessages();
                    oldest = Math.max(oldest, Number(page.dataset.oldest));
                    if (follow) root.scrollTop = root.scrollHeight;
                }
                more = page.dataset.newer === 'true';
            } while (more);
            failed = false;
        } catch (error) {
            failed = true;
        } finally {
            polling = false;
            updateNotice();
        }
    }

    groupMessages();
    root.scrollTop = root.scrollHeight;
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
        // 在读历史消息时不移除任何行，回到底部后再清理已过期的记录。
        if (!older.disabled && list.firstElementChild && Number(list.firstElementChild.dataset.id) < oldest) {
            while (list.firstElementChild && Number(list.firstElementChild.dataset.id) < oldest) {
                list.firstElementChild.remove();
            }
            if (list.firstElementChild && Number(list.firstElementChild.dataset.id) === oldest) older.hidden = true;
            groupMessages();
            root.scrollTop = root.scrollHeight;
        }
    });
    window.setInterval(poll, 10000);
})();
