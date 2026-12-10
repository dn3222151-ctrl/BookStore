(function () {
    if (document.getElementById('aiChatWidget')) return;

    const widget = document.createElement('div');
    widget.id = 'aiChatWidget';
    widget.className = 'ai-chat-widget';
    widget.innerHTML = `
        <div class="ai-chat-panel shadow-lg" id="aiChatPanel" aria-hidden="true">
            <div class="ai-chat-header">
                <div class="d-flex align-items-center gap-2">
                    <span class="ai-chat-avatar"><i class="bi bi-robot"></i></span>
                    <div>
                        <div class="fw-bold small lh-sm">Trợ Lý Tàng Kinh Các</div>
                        <div class="ai-chat-status">Tư vấn sách & ưu đãi AI</div>
                    </div>
                </div>
                <div class="d-flex align-items-center gap-1">
                    <button type="button" class="ai-chat-icon-btn" id="aiChatResetBtn" title="Tạo cuộc trò chuyện mới" aria-label="Làm mới đoạn chat">
                        <i class="bi bi-arrow-clockwise"></i>
                    </button>
                    <button type="button" class="ai-chat-icon-btn" id="aiChatCloseBtn" title="Đóng" aria-label="Đóng khung chat">
                        <i class="bi bi-x-lg"></i>
                    </button>
                </div>
            </div>

            <div class="ai-chat-messages" id="aiChatMessages"></div>

            <div class="ai-chat-suggestions" id="aiChatSuggestions">
                <button type="button" class="ai-chip" data-q="Gợi ý vài cuốn sách hay nên đọc">Gợi ý sách hay</button>
                <button type="button" class="ai-chip" data-q="Có sách nào giá dưới 100k không?">Sách dưới 100k</button>
                <button type="button" class="ai-chip" data-q="Ưu đãi Cảnh giới của tôi là gì?">Ưu đãi Cảnh giới</button>
            </div>

            <form class="ai-chat-input-bar" id="aiChatForm">
                <input type="text" id="aiChatInput" class="form-control form-control-sm"
                       placeholder="Hỏi tìm sách, tác giả, giá..." maxlength="1000" autocomplete="off" required>
                <button type="submit" class="btn btn-danger btn-sm px-3" id="aiChatSendBtn" aria-label="Gửi tin nhắn">
                    <i class="bi bi-send-fill"></i>
                </button>
            </form>
        </div>

        <button type="button" class="ai-chat-fab shadow" id="aiChatToggleBtn" aria-label="Mở trợ lý AI" title="Trợ lý AI tư vấn sách">
            <i class="bi bi-stars"></i>
            <span class="d-none d-sm-inline ms-1 fw-semibold small">Hỏi AI</span>
        </button>
    `;
    document.body.appendChild(widget);

    const panel = document.getElementById('aiChatPanel');
    const toggleBtn = document.getElementById('aiChatToggleBtn');
    const closeBtn = document.getElementById('aiChatCloseBtn');
    const resetBtn = document.getElementById('aiChatResetBtn');
    const messagesEl = document.getElementById('aiChatMessages');
    const form = document.getElementById('aiChatForm');
    const input = document.getElementById('aiChatInput');
    const sendBtn = document.getElementById('aiChatSendBtn');
    const suggestionsEl = document.getElementById('aiChatSuggestions');

    const escapeHtml = (str) => String(str)
        .replace(/&/g, '&')
        .replace(/</g, '<')
        .replace(/>/g, '>')
        .replace(/"/g, '"');

    const formatReply = (text) => {
        let html = escapeHtml(text);
        // Chuyển link nội bộ [Tên](/shop/book/1) thành thẻ <a> an toàn
        html = html.replace(/\[([^\]]+)\]\((\/[a-zA-Z0-9/_?#=-]+)\)/g,
            '<a href="$2" class="ai-chat-link">$1</a>');
        html = html.replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>');
        html = html.replace(/\n/g, '<br>');
        return html;
    };

    const appendMessage = (sender, text) => {
        const row = document.createElement('div');
        row.className = 'ai-msg-row ' + (sender === 'user' ? 'ai-msg-user' : 'ai-msg-bot');
        const bubble = document.createElement('div');
        bubble.className = 'ai-msg-bubble';
        bubble.innerHTML = sender === 'user' ? escapeHtml(text).replace(/\n/g, '<br>') : formatReply(text);
        row.appendChild(bubble);
        messagesEl.appendChild(row);
        messagesEl.scrollTop = messagesEl.scrollHeight;
        return row;
    };

    const showWelcome = () => {
        messagesEl.innerHTML = '';
        appendMessage('bot', 'Xin chào! Mình là **Trợ lý AI của BookStore**.\nBạn muốn tìm sách theo thể loại, tác giả, tầm giá hay kiểm tra ưu đãi Cảnh giới?');
    };

    const togglePanel = (forceOpen) => {
        const shouldOpen = typeof forceOpen === 'boolean' ? forceOpen : !panel.classList.contains('open');
        panel.classList.toggle('open', shouldOpen);
        panel.setAttribute('aria-hidden', String(!shouldOpen));
        if (shouldOpen) {
            setTimeout(() => input.focus(), 120);
        }
    };

    const sendMessage = async (text) => {
        const clean = text.trim();
        if (!clean || sendBtn.disabled) return;

        appendMessage('user', clean);
        input.value = '';
        sendBtn.disabled = true;

        const typingRow = document.createElement('div');
        typingRow.className = 'ai-msg-row ai-msg-bot';
        typingRow.innerHTML = '<div class="ai-msg-bubble ai-typing"><span></span><span></span><span></span></div>';
        messagesEl.appendChild(typingRow);
        messagesEl.scrollTop = messagesEl.scrollHeight;

        try {
            const res = await fetch('/api/ai/chat', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ message: clean })
            });
            const data = await res.json();
            typingRow.remove();
            appendMessage('bot', data.reply || 'Xin lỗi, mình chưa hiểu câu hỏi. Bạn thử hỏi lại nhé!');
        } catch (err) {
            typingRow.remove();
            appendMessage('bot', 'Không kết nối được tới máy chủ. Bạn thử lại sau vài giây nhé!');
        } finally {
            sendBtn.disabled = false;
            input.focus();
        }
    };

    toggleBtn.addEventListener('click', () => togglePanel());
    closeBtn.addEventListener('click', () => togglePanel(false));

    resetBtn.addEventListener('click', async () => {
        try {
            await fetch('/api/ai/reset', { method: 'POST' });
        } catch (_) {}
        showWelcome();
    });

    form.addEventListener('submit', (e) => {
        e.preventDefault();
        sendMessage(input.value);
    });

    suggestionsEl.querySelectorAll('.ai-chip').forEach((chip) => {
        chip.addEventListener('click', () => sendMessage(chip.dataset.q || chip.textContent));
    });

    showWelcome();
})();