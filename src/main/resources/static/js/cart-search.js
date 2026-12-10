(() => {
    const form = document.querySelector('[data-suggest-form]');
    const results = document.getElementById('suggest-results');
    if (!form || !results) return;

    const input = form.elements.keyword;
    let timer = null;
    let latest = 0;

    async function load() {
        const ticket = ++latest;
        const url = new URL(form.action, location.href);
        const keyword = input.value.trim();
        if (keyword) url.searchParams.set('keyword', keyword);
        try {
            const response = await fetch(url, {
                headers: { Accept: 'text/html' },
                signal: AbortSignal.timeout(10000)
            });
            if (!response.ok) return;
            const doc = new DOMParser().parseFromString(await response.text(), 'text/html');
            const fresh = doc.getElementById('suggest-results');
            if (fresh && ticket === latest) results.innerHTML = fresh.innerHTML;
        } catch {
            /* mạng lỗi: giữ nguyên kết quả cũ, vẫn có thể bấm nút tìm để tải lại trang */
        }
    }

    input.addEventListener('input', () => {
        clearTimeout(timer);
        timer = setTimeout(load, 300);
    });
    form.addEventListener('submit', event => {
        event.preventDefault();
        clearTimeout(timer);
        void load();
    });
})();
