(function () {
    const root = document.documentElement;
    const key = 'bookstore-theme';
    const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)');

    try {
        root.dataset.bsTheme = localStorage.getItem(key) === 'dark' ? 'dark' : 'light';
    } catch {
        root.dataset.bsTheme = 'light';
    }

    document.addEventListener('DOMContentLoaded', () => {
        const buttons = document.querySelectorAll('[data-theme-toggle]');
        const updateLabels = () => {
            const dark = root.dataset.bsTheme === 'dark';
            const label = dark ? 'Chuyển sang nền sáng' : 'Chuyển sang nền tối';
            buttons.forEach(button => {
                button.title = label;
                button.setAttribute('aria-label', label);
                button.querySelector('i').className = dark ? 'bi bi-sun' : 'bi bi-moon-stars';
                const text = button.querySelector('span');
                if (text) text.textContent = label;
            });
        };

        buttons.forEach(button => button.addEventListener('click', event => {
            const next = root.dataset.bsTheme === 'dark' ? 'light' : 'dark';
            const apply = () => {
                root.dataset.bsTheme = next;
                updateLabels();
                try {
                    localStorage.setItem(key, next);
                } catch {
                    // Lựa chọn vẫn áp dụng trong trang hiện tại.
                }
            };

            if (!reducedMotion.matches && typeof toggleThemeWithRipple === 'function') {
                toggleThemeWithRipple(event, apply);
            } else {
                apply();
            }
        }));
        updateLabels();
    });
})();
