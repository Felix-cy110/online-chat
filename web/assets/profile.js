(function () {
    const card = document.getElementById('profile-card');
    const content = document.getElementById('profile-content');
    let active, pinned, openTimer, closeTimer;

    function close(restoreFocus) {
        clearTimeout(openTimer);
        clearTimeout(closeTimer);
        card.hidden = true;
        if (restoreFocus && pinned && active && active.isConnected) active.focus({preventScroll: true});
        active = null;
        pinned = false;
        content.replaceChildren();
    }

    function leave() {
        clearTimeout(openTimer);
        if (!pinned) closeTimer = setTimeout(() => close(false), 240);
    }

    async function show(button, pin) {
        clearTimeout(openTimer);
        clearTimeout(closeTimer);
        pinned = pin;
        if (active === button) {
            if (pin) card.focus({preventScroll: true});
            return;
        }
        active = button;
        const box = button.getBoundingClientRect();
        const frame = button.ownerDocument.defaultView.frameElement.getBoundingClientRect();
        const left = frame.left + box.left;
        const top = frame.top + box.top;
        function place() {
            const right = left + box.width + 8;
            card.style.left = Math.max(8, right + card.offsetWidth + 8 <= innerWidth
                    ? right : left - card.offsetWidth - 8) + 'px';
            card.style.top = Math.max(8, Math.min(top, innerHeight - card.offsetHeight - 8)) + 'px';
        }
        const status = document.createElement('p');
        status.textContent = '正在加载资料…';
        content.replaceChildren(status);
        card.hidden = false;
        card.scrollTop = 0;
        place();
        if (pin) card.focus({preventScroll: true});
        try {
            const response = await fetch('profileCard?account=' + encodeURIComponent(button.dataset.account));
            if (response.status === 401 || response.redirected) {
                window.top.location.replace(response.headers.get('X-Auth-Redirect') || (response.redirected ? response.url : 'loginForm.jsp'));
                return;
            }
            if (!response.ok) throw new Error();
            const html = await response.text();
            if (!status.isConnected) return;
            content.innerHTML = html;
            place();
        } catch (error) {
            status.textContent = '资料加载失败，请重新点击头像。';
        }
    }

    function listen(doc) {
        doc.addEventListener('pointerdown', event => {
            if (!card.contains(event.target) && !event.target.closest('.profile-trigger')) close(false);
        });
        doc.addEventListener('keydown', event => {
            if (event.key === 'Escape' && !card.hidden) {
                event.stopPropagation();
                close(true);
            }
        }, true);
        if (doc === document) return;
        doc.addEventListener('mouseover', event => {
            const button = event.target.closest('.profile-trigger');
            if (!button || pinned || button.contains(event.relatedTarget)) return;
            clearTimeout(closeTimer);
            clearTimeout(openTimer);
            openTimer = setTimeout(() => show(button, false), 320);
        });
        doc.addEventListener('mouseout', event => {
            const button = event.target.closest('.profile-trigger');
            if (button && !button.contains(event.relatedTarget)) leave();
        });
        doc.addEventListener('click', event => {
            const button = event.target.closest('.profile-trigger');
            if (button) show(button, true);
            else close(false);
        });
        doc.addEventListener('scroll', () => {
            if (active && active.ownerDocument === doc) close(false);
        });
    }

    listen(document);
    document.querySelectorAll('.chat-layout iframe').forEach(frame => {
        // 在线列表定时刷新，每份新文档只绑定一次。
        let previous;
        function bind() {
            if (previous === frame.contentDocument) return;
            previous = frame.contentDocument;
            if (previous) listen(previous);
        }
        frame.addEventListener('load', bind);
        bind();
    });
    card.addEventListener('mouseenter', () => clearTimeout(closeTimer));
    card.addEventListener('mouseleave', leave);
    card.querySelector('.profile-card-close').addEventListener('click', () => close(true));
    window.addEventListener('resize', () => close(false));
})();
