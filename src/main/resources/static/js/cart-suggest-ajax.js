// Trang giỏ hàng: bấm "Thêm" ở sách gợi ý -> thêm bằng AJAX, rồi làm mới giỏ hàng tại chỗ (không tải lại trang, không nhấp nháy).
// Nạp trong Cart.html SAU cart-quantity.js. Nếu có lỗi sẽ gửi form thường như cũ.
(function () {
    'use strict';

    var busy = false;

    function toast(message, ok) {
        var box = document.getElementById('cartToastBox');
        if (!box) {
            box = document.createElement('div');
            box.id = 'cartToastBox';
            box.className = 'toast-container position-fixed bottom-0 end-0 p-3';
            box.style.zIndex = '1100';
            document.body.appendChild(box);
        }
        var el = document.createElement('div');
        el.className = 'toast align-items-center border-0 text-bg-' + (ok ? 'success' : 'danger');
        el.setAttribute('role', ok ? 'status' : 'alert');
        var wrap = document.createElement('div');
        wrap.className = 'd-flex';
        var body = document.createElement('div');
        body.className = 'toast-body';
        body.textContent = message;
        wrap.appendChild(body);
        el.appendChild(wrap);
        box.appendChild(el);
        if (window.bootstrap && window.bootstrap.Toast) {
            el.addEventListener('hidden.bs.toast', function () { el.remove(); });
            new window.bootstrap.Toast(el, { delay: 2500 }).show();
        } else {
            setTimeout(function () { el.remove(); }, 2500);
        }
    }

    function fade(el, opacity) {
        if (!el) return;
        el.style.transition = 'opacity .18s ease';
        el.style.opacity = String(opacity);
    }

    // Lấy lại trang giỏ hàng và thay nội dung tại chỗ
    function refreshCart() {
        return fetch(window.location.href, {
            credentials: 'same-origin',
            headers: { 'X-Requested-With': 'XMLHttpRequest' }
        }).then(function (r) {
            if (!r.ok) throw new Error('HTTP ' + r.status);
            return r.text();
        }).then(function (html) {
            var doc = new DOMParser().parseFromString(html, 'text/html');
            var newMain = doc.querySelector('.container.py-4');
            var oldMain = document.querySelector('.container.py-4');
            if (!newMain || !oldMain) throw new Error('no container');

            fade(oldMain, 0.35);
            return new Promise(function (resolve) { setTimeout(resolve, 120); }).then(function () {
                oldMain.innerHTML = newMain.innerHTML;
                // khối gợi ý nằm ngoài container (nếu có)
                var newSug = doc.getElementById('suggest-results');
                var oldSug = document.getElementById('suggest-results');
                if (newSug && oldSug && !oldMain.contains(oldSug)) {
                    oldSug.innerHTML = newSug.innerHTML;
                }
                // gắn lại xử lý số lượng cho phần giỏ vừa được thay
                var old = document.querySelector('script[src*="cart-quantity.js"]');
                if (old) {
                    var s = document.createElement('script');
                    var base = old.src.split('?')[0];
                    s.src = base + '?r=' + Date.now();
                    document.body.appendChild(s);
                }
                requestAnimationFrame(function () { fade(oldMain, 1); });
            });
        });
    }

    window.addEventListener('submit', function (e) {
        var form = e.target;
        if (!(form instanceof HTMLFormElement)) return;
        var action = form.getAttribute('action') || '';
        if (action.indexOf('/cart/add') === -1) return;
        if (e.defaultPrevented) return;
        e.preventDefault();
        if (busy) return;
        busy = true;

        var submitter = e.submitter || form.querySelector('button[type="submit"]');
        if (submitter) submitter.disabled = true;

        fetch(action.replace('/cart/add', '/cart/add-ajax'), {
            method: 'POST',
            credentials: 'same-origin',
            headers: {
                'X-Requested-With': 'XMLHttpRequest',
                'Accept': 'application/json',
                'Content-Type': 'application/x-www-form-urlencoded;charset=UTF-8'
            },
            body: new URLSearchParams(new FormData(form)).toString()
        }).then(function (r) {
            if (!r.ok) throw new Error('HTTP ' + r.status);
            return r.json();
        }).then(function (data) {
            toast(data.message || (data.success ? 'Đã thêm vào giỏ hàng.' : 'Không thể thêm vào giỏ.'), !!data.success);
            if (!data.success) return null;
            document.querySelectorAll('[data-cart-count]').forEach(function (el) { el.textContent = data.cartCount; });
            return refreshCart();
        }).catch(function () {
            form.submit(); // lỗi mạng/máy chủ: quay lại cách gửi form thường
        }).then(function () {
            busy = false;
            if (submitter && document.contains(submitter)) submitter.disabled = false;
        });
    });
})();