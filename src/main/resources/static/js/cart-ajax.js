// Thêm sách vào giỏ bằng AJAX: không tải lại trang, cập nhật số trên biểu tượng giỏ và hiện thông báo nhỏ.
// Phải được nạp SAU realm-effects.js (hiệu ứng sách bay vào giỏ). Nếu fetch lỗi sẽ gửi form thường như cũ.
(function () {
    'use strict';

    function cartLink() {
        return document.querySelector('a[href*="/shop/cart"]');
    }

    function updateBadge(count) {
        var link = cartLink();
        if (!link) return;
        var badge = link.querySelector('.badge');
        if (!count || count <= 0) {
            if (badge) badge.remove();
            return;
        }
        if (!badge) {
            badge = document.createElement('span');
            badge.className = link.classList.contains('position-relative')
                ? 'badge bg-danger position-absolute top-0 start-100 translate-middle'
                : 'badge bg-danger rounded-pill';
            link.appendChild(badge);
        }
        badge.textContent = String(count);
    }

    function showToast(message, ok) {
        var box = document.getElementById('cartToastBox');
        if (!box) {
            box = document.createElement('div');
            box.id = 'cartToastBox';
            box.className = 'toast-container position-fixed bottom-0 end-0 p-3';
            box.style.zIndex = '1100';
            document.body.appendChild(box);
        }
        var toast = document.createElement('div');
        toast.className = 'toast align-items-center border-0 text-bg-' + (ok ? 'success' : 'danger');
        toast.setAttribute('role', ok ? 'status' : 'alert');
        toast.setAttribute('aria-live', ok ? 'polite' : 'assertive');
        toast.setAttribute('aria-atomic', 'true');
        var wrap = document.createElement('div');
        wrap.className = 'd-flex';
        var body = document.createElement('div');
        body.className = 'toast-body';
        body.textContent = message;          // textContent: không chèn HTML từ máy chủ
        var close = document.createElement('button');
        close.type = 'button';
        close.className = 'btn-close btn-close-white me-2 m-auto';
        close.setAttribute('data-bs-dismiss', 'toast');
        close.setAttribute('aria-label', 'Đóng');
        wrap.appendChild(body);
        wrap.appendChild(close);
        toast.appendChild(wrap);
        box.appendChild(toast);
        if (window.bootstrap && window.bootstrap.Toast) {
            var t = new window.bootstrap.Toast(toast, { delay: 2500 });
            toast.addEventListener('hidden.bs.toast', function () { toast.remove(); });
            t.show();
        } else {
            toast.classList.add('show');
            setTimeout(function () { toast.remove(); }, 2500);
        }
    }

    document.addEventListener('submit', function (e) {
        var form = e.target;
        if (!form || !form.matches || !form.matches('form[action*="/cart/add"]')) return;
        // Bước đầu của hiệu ứng bay đã chặn sự kiện này: đợi lần gửi thật sau hiệu ứng.
        if (e.defaultPrevented) return;
        if (!window.fetch || !window.FormData) return;

        e.preventDefault();
        var submitter = e.submitter;
        if (submitter) submitter.disabled = true;

        var url = form.getAttribute('action').replace(/\/cart\/add(?!-ajax)/, '/cart/add-ajax');
        fetch(url, {
            method: 'POST',
            body: new URLSearchParams(new FormData(form)),
            headers: { 'X-Requested-With': 'XMLHttpRequest', 'Accept': 'application/json' },
            credentials: 'same-origin'
        }).then(function (res) {
            if (!res.ok) throw new Error('HTTP ' + res.status);
            return res.json();
        }).then(function (data) {
            updateBadge(Number(data.cartCount));
            showToast(data.message || '', !!data.success);
        }).catch(function () {
            // Lỗi mạng hoặc máy chủ: gửi form thường (đường dự phòng, trang sẽ tải lại)
            form.submit();
        }).finally(function () {
            if (submitter) submitter.disabled = false;
            // Cho phép bấm "Thêm vào giỏ" lần nữa: realm-effects.js đã đặt cờ "đang bay" trên form
            delete form.dataset.flying;
        });
    });
})();