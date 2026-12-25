(function () {
    const input = document.querySelector('.composer textarea');
    const trigger = document.getElementById('mention-trigger');
    const menu = document.getElementById('mentions');
    const roomNo = document.body.dataset.room || 'public';
    let matches = [];
    let active = 0;
    let refreshed = 0;
    let loading = false;
    let dismissed = false;

    function query() {
        if (input.selectionStart !== input.selectionEnd) return null;
        return /[@＠]([^\s@＠]*)$/.exec(input.value.slice(0, input.selectionStart));
    }

    function close() {
        menu.hidden = true;
        trigger.setAttribute('aria-expanded', 'false');
        input.removeAttribute('aria-activedescendant');
    }

    function select(index) {
        matches[active].setAttribute('aria-selected', 'false');
        active = (index + matches.length) % matches.length;
        const option = matches[active];
        option.setAttribute('aria-selected', 'true');
        input.setAttribute('aria-activedescendant', option.id);
        option.scrollIntoView({block: 'nearest'});
    }

    function showMatches() {
        const token = query();
        if (dismissed || !token || document.activeElement !== input) return close();
        const keyword = token[1].toLowerCase();
        matches = Array.from(menu.children).filter(function (option) {
            option.hidden = !option.textContent.toLowerCase().includes(keyword);
            option.setAttribute('aria-selected', 'false');
            return !option.hidden;
        });
        if (!matches.length) return close();
        menu.hidden = false;
        trigger.setAttribute('aria-expanded', 'true');
        active = 0;
        select(0);
    }

    // 只在输入 @ 时按需加载名单，筛选时复用已有结果。
    async function update() {
        dismissed = false;
        showMatches();
        if (!query() || loading || Date.now() - refreshed < 10000) return;
        loading = true;
        try {
            const response = await fetch('msgs.jsp?view=members&room=' + encodeURIComponent(roomNo));
            const roomRedirect = response.headers.get('X-Room-Redirect');
            if (roomRedirect) return window.location.replace(roomRedirect);
            if (response.redirected) return window.location.replace(response.url);
            if (!response.ok) throw new Error();
            const doc = new DOMParser().parseFromString(await response.text(), 'text/html');
            const options = doc.querySelectorAll('[role="option"]');
            options.forEach((option, i) => option.id = 'member-' + i);
            menu.replaceChildren(...options);
            refreshed = Date.now();
            showMatches();
        } catch (error) {
            if (!dismissed && query() && !menu.children.length) window.alert('成员列表加载失败，请重新输入 @ 重试。');
        } finally {
            loading = false;
        }
    }

    window.addMention = function (name) {
        const token = query();
        const replace = token && !dismissed && (!token[1] || matches.length);
        const start = replace ? token.index : input.selectionStart;
        const end = input.selectionEnd;
        const before = input.value.slice(0, start);
        const prefix = before && !/\s$/.test(before) ? ' ' : '';
        const text = prefix + '@' + name + ' ';
        close();
        input.focus();
        if (input.value.length - (end - start) + text.length > input.maxLength) {
            input.setCustomValidity('消息最多 500 个字符，请缩短内容后再 @ 成员。');
            input.reportValidity();
            input.setCustomValidity('');
            return;
        }
        input.setRangeText(text, start, end, 'end');
    };

    trigger.addEventListener('mousedown', event => event.preventDefault());
    trigger.addEventListener('click', function () {
        input.focus();
        if (!menu.hidden) return close();
        if (!query() && input.value.length < input.maxLength) {
            input.setRangeText('@', input.selectionStart, input.selectionEnd, 'end');
        }
        update();
    });
    menu.addEventListener('mousedown', event => event.preventDefault());
    menu.addEventListener('click', function (event) {
        const option = event.target.closest('[role="option"]');
        if (option) window.addMention(option.dataset.name);
    });
    input.addEventListener('input', update);
    input.addEventListener('click', update);
    input.addEventListener('blur', close);
    input.addEventListener('keydown', function (event) {
        if (event.isComposing || event.keyCode === 229) return;
        if (event.key === 'Enter' && !event.shiftKey && menu.hidden) {
            event.preventDefault();
            if (input.value.trim() || !input.required) input.form.requestSubmit();
            return;
        }
        if (event.key === 'Enter' && event.shiftKey) return;
        if (event.key === 'Escape' && (!menu.hidden || loading)) {
            dismissed = true;
            close();
            event.preventDefault();
            return;
        }
        if (menu.hidden) return;
        switch (event.key) {
            case 'ArrowDown': select(active + 1); break;
            case 'ArrowUp': select(active - 1); break;
            case 'Enter': window.addMention(matches[active].dataset.name); break;
            case 'ArrowLeft': case 'ArrowRight': case 'Home': case 'End':
                dismissed = true;
                close();
                return;
            default: return;
        }
        event.preventDefault();
    });
})();
