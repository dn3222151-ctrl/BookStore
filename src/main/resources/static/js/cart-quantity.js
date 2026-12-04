(() => {
    const cart = document.getElementById('cart-editor');
    if (!cart) return;

    const formatter = new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 2 });
    const money = amount => formatter.format(amount) + ' đ';
    const checkout = cart.querySelector('[data-cart-checkout]');
    const status = cart.querySelector('[data-cart-status]');
    let checkoutAllowed = cart.dataset.checkoutAllowed === 'true';
    let active = false;

    const rows = new Map();
    for (const row of cart.querySelectorAll('[data-book-id]')) {
        const form = row.querySelector('[data-quantity-form]');
        rows.set(row.dataset.bookId, {
            row, form,
            input: form?.elements.quantity,
            error: row.querySelector('[data-line-error]'),
            minus: row.querySelector('[data-cart-step="-1"]'),
            plus: row.querySelector('[data-cart-step="1"]'),
            id: row.dataset.bookId,
            confirmed: Number(row.dataset.confirmed),
            stock: Number(row.dataset.stock),
            desired: null,
            timer: null,
            editing: false
        });
    }

    function refreshCheckout() {
        const pending = active || [...rows.values()].some(line => line.timer || line.desired !== null || line.editing);
        checkout.disabled = pending || !checkoutAllowed;
        status.textContent = pending ? 'Đang cập nhật giỏ hàng…'
            : checkoutAllowed ? '' : 'Hãy xóa sách không còn hàng hoặc sửa số lượng trước khi đặt hàng.';
    }

    function refreshButtons(line) {
        if (!line.input) return;
        const current = line.desired ?? line.confirmed;
        line.minus.disabled = line.stock < 1 || current <= 1;
        line.plus.disabled = line.stock < 1 || current >= line.stock;
        line.input.disabled = line.stock < 1;
    }

    function applySnapshot(snapshot) {
        checkoutAllowed = snapshot.checkoutAllowed;
        document.querySelectorAll('[data-cart-count]').forEach(el => { el.textContent = snapshot.cartCount; });
        cart.querySelectorAll('[data-cart-total]').forEach(el => { el.textContent = money(snapshot.totalAmount); });
        for (const item of snapshot.items) {
            const line = rows.get(String(item.bookId));
            if (!line) continue;
            line.confirmed = item.quantity;
            line.stock = item.stock;
            line.row.querySelector('[data-line-total]').textContent = money(item.subtotal);
            const unitPrice = line.row.querySelector('[data-unit-price]');
            if (unitPrice) unitPrice.textContent = money(item.unitPrice);
            if (line.input && !line.editing && line.desired === null) line.input.value = line.confirmed;
            if (line.error) {
                line.error.textContent = item.available ? ''
                    : item.stock < 1 ? 'Sách đã hết hàng hoặc không còn tồn tại.' : 'Vui lòng kiểm tra lại số lượng hoặc giá bán.';
            }
            refreshButtons(line);
        }
    }

    async function sendNext() {
        if (active) return;
        const line = [...rows.values()].find(row => row.desired !== null && !row.timer && !row.editing);
        if (!line) return;

        const quantity = line.desired;
        line.desired = null;
        active = true;
        refreshCheckout();
        try {
            const response = await fetch(cart.dataset.endpoint, {
                method: 'POST',
                headers: { Accept: 'application/json' },
                body: new URLSearchParams({ bookId: line.id, quantity })
            });
            const snapshot = await response.json();
            if (!Array.isArray(snapshot.items)) throw new Error('Invalid cart response');
            applySnapshot(snapshot);
            if (!response.ok) {
                reset(line, snapshot.error || 'Số lượng không hợp lệ.');
            }
        } catch {
            reset(line, 'Không thể cập nhật giỏ hàng. Số lượng đã trở về giá trị xác nhận gần nhất.');
        } finally {
            active = false;
            refreshCheckout();
            void sendNext();
        }
    }

    function reset(line, message) {
        clearTimeout(line.timer);
        line.timer = null;
        line.desired = null;
        line.editing = false;
        line.input.value = line.confirmed;
        line.error.textContent = message;
        refreshButtons(line);
    }

    function stage(line, delay) {
        clearTimeout(line.timer);
        line.timer = null;
        const raw = line.input.value;
        const quantity = /^\d+$/.test(raw) ? Number(raw) : NaN;
        line.desired = null;
        line.editing = !Number.isSafeInteger(quantity) || quantity < 1 || quantity > line.stock;
        if (line.editing) {
            line.error.textContent = raw ? 'Nhập số nguyên từ 1 đến ' + line.stock + '.' : '';
        } else {
            line.error.textContent = '';
            line.desired = quantity;
            if (delay) {
                line.timer = setTimeout(() => {
                    line.timer = null;
                    void sendNext();
                }, delay);
            }
        }
        refreshButtons(line);
        refreshCheckout();
        void sendNext();
    }

    for (const line of rows.values()) {
        if (!line.form) continue;
        refreshButtons(line);
        line.input.addEventListener('input', () => stage(line, 300));
        line.input.addEventListener('blur', () => {
            if (line.editing) reset(line, line.error.textContent);
            refreshCheckout();
        });
        for (const button of [line.minus, line.plus]) {
            button.addEventListener('click', () => {
                const current = Number(line.input.value) || line.confirmed;
                line.input.value = Math.max(1, Math.min(line.stock, current + Number(button.dataset.cartStep)));
                stage(line, 0);
            });
        }
        line.form.addEventListener('submit', event => {
            event.preventDefault();
            stage(line, 0);
        });
    }

    checkout.form.addEventListener('submit', event => {
        if (checkout.disabled) event.preventDefault();
    });
    refreshCheckout();
})();
