// =========================================================================
// 1. BẢNG MÀU & CẤU HÌNH NGŨ ĐẠI LINH THÚ THEO CẢNH GIỚI (Level 4 -> 8)
// =========================================================================
const DRAGON_THEMES = {
    4: { // Nguyên Anh: Huyền Vũ Thần Quy
        beast: 'quy', label: 'Huyền Vũ Thần Quy',
        core: '#065f46', mid: '#0d9488', light: '#5eead4',
        belly: '#ccfbf1', glow: '#2dd4bf', mane: '#99f6e4', eye: '#fef08a'
    },
    5: { // Hóa Thần: Cửu Vĩ Thiên Hồ
        beast: 'holy', label: 'Cửu Vĩ Thiên Hồ',
        core: '#9d174d', mid: '#f472b6', light: '#fbcfe8',
        belly: '#ffffff', glow: '#f9a8d4', mane: '#fdf2f8', eye: '#fbbf24'
    },
    6: { // Luyện Hư: Tử Lôi Kỳ Lân
        beast: 'lan', label: 'Tử Lôi Kỳ Lân',
        core: '#4c1d95', mid: '#8b5cf6', light: '#c4b5fd',
        belly: '#e0f2fe', glow: '#a78bfa', mane: '#38bdf8', eye: '#fef08a'
    },
    7: { // Đại Thừa: Hỏa Phụng Hoàng
        beast: 'phung', label: 'Hỏa Phụng Hoàng',
        core: '#991b1b', mid: '#ef4444', light: '#fb923c',
        belly: '#fef08a', glow: '#f97316', mane: '#fde047', eye: '#ffffff'
    },
    8: { // Độ Kiếp Phi Thăng: Kim Long Chí Tôn
        beast: 'long', label: 'Kim Long Chí Tôn',
        core: '#92400e', mid: '#f59e0b', light: '#fef08a',
        belly: '#ffffff', glow: '#fbbf24', mane: '#fef9c3', eye: '#ef4444'
    }
};

function getDragonTheme(level) {
    return DRAGON_THEMES[level] || DRAGON_THEMES[8];
}

// =========================================================================
// 2. ÂM THANH ĐỘT PHÁ (SẤM RỀN + CHUÔNG CỔ)
// =========================================================================
function playBreakthroughAudio() {
    try {
        const AudioCtx = window.AudioContext || window.webkitAudioContext;
        if (!AudioCtx) return;
        const ctx = new AudioCtx();
        const now = ctx.currentTime;

        const subOsc = ctx.createOscillator();
        const subGain = ctx.createGain();
        subOsc.type = 'sine';
        subOsc.frequency.setValueAtTime(130, now);
        subOsc.frequency.exponentialRampToValueAtTime(32, now + 0.45);
        subGain.gain.setValueAtTime(0.65, now);
        subGain.gain.exponentialRampToValueAtTime(0.001, now + 0.55);
        subOsc.connect(subGain);
        subGain.connect(ctx.destination);
        subOsc.start(now);
        subOsc.stop(now + 0.58);

        const bufferSize = ctx.sampleRate * 0.95;
        const noiseBuffer = ctx.createBuffer(1, bufferSize, ctx.sampleRate);
        const output = noiseBuffer.getChannelData(0);
        for (let i = 0; i < bufferSize; i++) {
            output[i] = (Math.random() * 2 - 1) * Math.exp(-i / (ctx.sampleRate * 0.28));
        }
        const noise = ctx.createBufferSource();
        noise.buffer = noiseBuffer;

        const filter = ctx.createBiquadFilter();
        filter.type = 'lowpass';
        filter.frequency.setValueAtTime(620, now);
        filter.frequency.exponentialRampToValueAtTime(140, now + 0.85);

        const thunderGain = ctx.createGain();
        thunderGain.gain.setValueAtTime(0.55, now);
        thunderGain.gain.exponentialRampToValueAtTime(0.001, now + 0.92);

        noise.connect(filter);
        filter.connect(thunderGain);
        thunderGain.connect(ctx.destination);
        noise.start(now);

        const bellStart = now + 0.1;
        [392.0, 587.33, 783.99, 1174.66].forEach((freq, idx) => {
            const osc = ctx.createOscillator();
            const gain = ctx.createGain();
            osc.type = 'sine';
            osc.frequency.setValueAtTime(freq, bellStart);
            const peak = 0.13 / (idx + 1);
            gain.gain.setValueAtTime(0.0001, bellStart);
            gain.gain.linearRampToValueAtTime(peak, bellStart + 0.06);
            gain.gain.exponentialRampToValueAtTime(0.0001, bellStart + 3.2 - idx * 0.45);
            osc.connect(gain);
            gain.connect(ctx.destination);
            osc.start(bellStart);
            osc.stop(bellStart + 3.3);
        });
    } catch (e) {}
}

// =========================================================================
// 3. MÀN HÌNH CHỜ CỔ TRANG TU TIÊN (THỦY MẶC SƠN THỦY + HOA ĐÀO + KHAI MÔN)
// =========================================================================
function playXuyenKhongIntro(forceReplay, userId) {
    const seenKey = 'bookstore_xuyenkhong_seen_' + (userId || 'guest');
    if (document.getElementById('xuyenKhongOverlay')) return;
    try {
        if (!forceReplay && sessionStorage.getItem(seenKey)) return;
        sessionStorage.setItem(seenKey, '1');
    } catch {
        // Lớp mở đầu vẫn có thể hiển thị khi trình duyệt chặn lưu theo phiên.
    }

    const overlay = document.createElement('dialog');
    overlay.id = 'xuyenKhongOverlay';
    overlay.setAttribute('aria-label', 'Giới thiệu Tàng Kinh Các');
    overlay.className = 'xuyenkhong-overlay';
    overlay.innerHTML = `
        <div class="xk-door xk-door-left"></div>
        <div class="xk-door xk-door-right"></div>
        <canvas class="xuyenkhong-canvas" id="xkCanvas"></canvas>
        <button type="button" class="xuyenkhong-skip" id="xkSkipBtn">Bỏ qua</button>
        <div class="xuyenkhong-ui">
            <div class="xuyenkhong-badge">Vạn Quyển Tàng Kinh</div>
            <div class="xk-title-row">
                <div class="xuyenkhong-title">THƯ CÁC BOOKSTORE</div>
                <div class="xk-seal">Tiên<br>Các</div>
            </div>
            <div class="xuyenkhong-sub" id="xkStatus">Vén mây khai mở Tàng Kinh Các...</div>
            <div class="xuyenkhong-bar-wrap">
                <div class="xuyenkhong-bar-fill" id="xkBarFill"></div>
            </div>
            <div class="xuyenkhong-percent" id="xkPercent">0%</div>
        </div>
    `;
    document.body.appendChild(overlay);
    overlay.showModal();

    const canvas = document.getElementById('xkCanvas');
    const ctx = canvas.getContext('2d');
    if (!ctx) {
        overlay.close();
        overlay.remove();
        return;
    }
    const statusEl = document.getElementById('xkStatus');
    const barFill = document.getElementById('xkBarFill');
    const percentEl = document.getElementById('xkPercent');

    let w = (canvas.width = window.innerWidth);
    let h = (canvas.height = window.innerHeight);
    let closed = false;
    let rafId = null;

    const onResize = () => {
        w = canvas.width = window.innerWidth;
        h = canvas.height = window.innerHeight;
    };
    window.addEventListener('resize', onResize);

    const spiritMotes = Array.from({ length: 48 }, () => ({
        x: Math.random() * w, y: Math.random() * h,
        r: Math.random() * 2.2 + 0.8, vy: -(Math.random() * 0.55 + 0.25),
        vx: (Math.random() - 0.5) * 0.35, phase: Math.random() * Math.PI * 2
    }));
    const petals = Array.from({ length: 24 }, () => ({
        x: Math.random() * w, y: Math.random() * h, size: Math.random() * 6 + 4,
        vx: Math.random() * 0.9 + 0.4, vy: Math.random() * 0.8 + 0.5,
        rot: Math.random() * Math.PI * 2, vRot: (Math.random() - 0.5) * 0.035, sway: Math.random() * Math.PI * 2
    }));
    const mists = Array.from({ length: 7 }, (_, i) => ({
        x: (w / 6) * i, y: h * (0.68 + (i % 3) * 0.08),
        rx: w * (0.26 + (i % 2) * 0.12), ry: h * 0.11, speed: 0.25 + (i % 3) * 0.14
    }));

    const finishIntro = () => {
        if (closed) return;
        closed = true;
        window.removeEventListener('resize', onResize);
        overlay.classList.add('xk-exit');
        setTimeout(() => {
            if (rafId) cancelAnimationFrame(rafId);
            overlay.close();
            overlay.remove();
        }, 980);
    };
    overlay.addEventListener('cancel', (event) => {
        event.preventDefault();
        finishIntro();
    });
    document.getElementById('xkSkipBtn').addEventListener('click', finishIntro);

    const duration = 2700;
    const startTime = performance.now();

    function drawMountainLayer(baseY, amp, freq, phase, color) {
        ctx.beginPath();
        ctx.moveTo(0, h);
        for (let x = 0; x <= w; x += 24) {
            const y = baseY - Math.sin(x * freq + phase) * amp - Math.cos(x * freq * 2.3 + phase * 1.4) * (amp * 0.38);
            ctx.lineTo(x, y);
        }
        ctx.lineTo(w, h);
        ctx.closePath();
        ctx.fillStyle = color;
        ctx.fill();
    }

    function drawAncientSealRing(now, progress) {
        const r = Math.min(w, h) * 0.28;
        ctx.save();
        ctx.translate(w / 2, h / 2);

        const moonGrad = ctx.createRadialGradient(0, 0, r * 0.1, 0, 0, r * 1.25);
        moonGrad.addColorStop(0, `rgba(245, 217, 142, ${0.14 + progress * 0.1})`);
        moonGrad.addColorStop(0.55, 'rgba(212, 175, 55, 0.04)');
        moonGrad.addColorStop(1, 'rgba(0, 0, 0, 0)');
        ctx.fillStyle = moonGrad;
        ctx.beginPath();
        ctx.arc(0, 0, r * 1.25, 0, Math.PI * 2);
        ctx.fill();

        ctx.save();
        ctx.rotate(now * 0.00022);
        ctx.strokeStyle = 'rgba(212, 175, 55, 0.32)';
        ctx.lineWidth = 1.2;
        ctx.beginPath();
        ctx.arc(0, 0, r, 0, Math.PI * 2);
        ctx.stroke();

        ctx.setLineDash([4, 10]);
        ctx.strokeStyle = 'rgba(245, 217, 142, 0.26)';
        ctx.beginPath();
        ctx.arc(0, 0, r * 0.9, 0, Math.PI * 2);
        ctx.stroke();
        ctx.setLineDash([]);

        for (let i = 0; i < 8; i++) {
            ctx.save();
            ctx.rotate((i * Math.PI) / 4);
            ctx.strokeStyle = 'rgba(230, 193, 108, 0.42)';
            ctx.lineWidth = 1.6;
            for (let b = 0; b < 3; b++) {
                const y = -r * 0.96 + b * 4.5;
                ctx.beginPath();
                if ((i + b) % 2 === 0) {
                    ctx.moveTo(-8, y); ctx.lineTo(8, y);
                } else {
                    ctx.moveTo(-8, y); ctx.lineTo(-2, y);
                    ctx.moveTo(2, y); ctx.lineTo(8, y);
                }
                ctx.stroke();
            }
            ctx.restore();
        }
        ctx.restore();

        ctx.save();
        ctx.rotate(-now * 0.0003);
        ctx.strokeStyle = 'rgba(212, 175, 55, 0.18)';
        ctx.lineWidth = 1;
        ctx.beginPath();
        ctx.arc(0, 0, r * 0.74, 0, Math.PI * 2);
        ctx.stroke();
        ctx.restore();
        ctx.restore();
    }

    function animate(now) {
        if (closed) return;
        const elapsed = Math.max(0, now - startTime);
        const progress = Math.min(1, elapsed / duration);
        const pct = Math.floor(progress * 100);

        ctx.clearRect(0, 0, w, h);
        drawAncientSealRing(now, progress);
        drawMountainLayer(h * 0.77, h * 0.09, 0.0022, 0.8, 'rgba(22, 34, 31, 0.55)');
        drawMountainLayer(h * 0.84, h * 0.075, 0.0031, 2.5, 'rgba(14, 22, 20, 0.72)');
        drawMountainLayer(h * 0.91, h * 0.055, 0.0042, 4.1, 'rgba(8, 13, 12, 0.88)');

        for (const m of mists) {
            m.x += m.speed;
            if (m.x - m.rx > w) m.x = -m.rx;
            const mg = ctx.createRadialGradient(m.x, m.y, 10, m.x, m.y, m.rx);
            mg.addColorStop(0, 'rgba(226, 232, 224, 0.08)');
            mg.addColorStop(1, 'rgba(226, 232, 224, 0)');
            ctx.save();
            ctx.scale(1, m.ry / m.rx);
            ctx.fillStyle = mg;
            ctx.beginPath();
            ctx.arc(m.x, m.y * (m.rx / m.ry), m.rx, 0, Math.PI * 2);
            ctx.fill();
            ctx.restore();
        }

        for (const s of spiritMotes) {
            s.y += s.vy;
            s.x += s.vx + Math.sin(now * 0.0015 + s.phase) * 0.25;
            if (s.y < -10) { s.y = h + 10; s.x = Math.random() * w; }
            const alpha = 0.25 + 0.55 * (0.5 + 0.5 * Math.sin(now * 0.003 + s.phase));
            ctx.beginPath();
            ctx.arc(s.x, s.y, s.r, 0, Math.PI * 2);
            ctx.fillStyle = `rgba(245, 217, 142, ${alpha})`;
            ctx.shadowColor = '#f5d98e';
            ctx.shadowBlur = 8;
            ctx.fill();
        }
        ctx.shadowBlur = 0;

        for (const p of petals) {
            p.x += p.vx + Math.sin(now * 0.002 + p.sway) * 0.45;
            p.y += p.vy;
            p.rot += p.vRot;
            if (p.y > h + 20 || p.x > w + 20) { p.y = -15; p.x = Math.random() * w * 0.85; }
            ctx.save();
            ctx.translate(p.x, p.y);
            ctx.rotate(p.rot);
            ctx.beginPath();
            ctx.moveTo(0, 0);
            ctx.bezierCurveTo(p.size * 0.6, -p.size * 0.5, p.size, p.size * 0.3, 0, p.size);
            ctx.bezierCurveTo(-p.size, p.size * 0.3, -p.size * 0.6, -p.size * 0.5, 0, 0);
            ctx.fillStyle = 'rgba(251, 207, 232, 0.58)';
            ctx.fill();
            ctx.restore();
        }

        barFill.style.width = pct + '%';
        percentEl.textContent = pct + '%';
        statusEl.textContent = pct < 38
            ? 'Vén mây khai mở Tàng Kinh Các...'
            : (pct < 78 ? 'Tụ hội linh khí vạn quyển kỳ thư...' : 'Cổng Tiên Các đã mở — Mời Đạo Hữu nhập môn');

        if (progress < 1) rafId = requestAnimationFrame(animate);
        else finishIntro();
    }
    rafId = requestAnimationFrame(animate);
}

// =========================================================================
// 4. VẼ THIÊN LÔI PHÂN NHÁNH
// =========================================================================
function drawLightningBolt(ctx, x1, y1, x2, y2, displace, color, width) {
    if (displace < 6) {
        ctx.beginPath();
        ctx.moveTo(x1, y1);
        ctx.lineTo(x2, y2);
        ctx.strokeStyle = color;
        ctx.lineWidth = width;
        ctx.stroke();
        return;
    }
    const midX = (x1 + x2) / 2 + (Math.random() - 0.5) * displace;
    const midY = (y1 + y2) / 2 + (Math.random() - 0.5) * displace * 0.4;
    drawLightningBolt(ctx, x1, y1, midX, midY, displace / 1.9, color, width);
    drawLightningBolt(ctx, midX, midY, x2, y2, displace / 1.9, color, width);
    if (Math.random() < 0.38 && width > 1.2) {
        drawLightningBolt(ctx, midX, midY, midX + (Math.random() - 0.5) * displace * 1.4, midY + Math.abs((y2 - y1) * 0.35), displace / 2.2, color, width * 0.55);
    }
}

// =========================================================================
// 5. VẼ NGŨ ĐẠI THẦN THÚ: LONG - QUY - HỒ LY - KỲ LÂN - PHỤNG HOÀNG
// =========================================================================
function drawDivineHalo(ctx, radius, color, time, isActing) {
    ctx.save();
    ctx.rotate(time * 0.0012);
    ctx.strokeStyle = color;
    ctx.lineWidth = isActing ? 2.2 : 1.3;
    ctx.globalAlpha = isActing ? 0.85 : 0.32;
    ctx.shadowColor = color;
    ctx.shadowBlur = isActing ? 22 : 10;
    ctx.beginPath();
    ctx.arc(0, 0, radius, 0, Math.PI * 2);
    ctx.stroke();
    ctx.setLineDash([6, 8]);
    ctx.beginPath();
    ctx.arc(0, 0, radius * 0.84, 0, Math.PI * 2);
    ctx.stroke();
    ctx.setLineDash([]);
    ctx.restore();
}

// --- 5.1 KIM LONG CHÍ TÔN (Level 8) ---
function drawEasternDragon(ctx, segments, theme, scale, time, isRoaring = false) {
    const n = segments.length;
    if (n < 6) return;

    const angles = new Array(n);
    const radii = new Array(n);
    const leftPts = new Array(n);
    const rightPts = new Array(n);

    for (let i = 0; i < n; i++) {
        const prev = segments[Math.max(0, i - 1)];
        const next = segments[Math.min(n - 1, i + 1)];
        angles[i] = Math.atan2(prev.y - next.y, prev.x - next.x);
        const t = i / (n - 1);
        const profile = t < 0.1 ? 0.8 + (t / 0.1) * 0.25 : Math.pow(1 - (t - 0.1) / 0.9, 0.78);
        radii[i] = Math.max(1.8 * scale, 15.5 * scale * profile);
        const perp = angles[i] + Math.PI / 2;
        leftPts[i] = { x: segments[i].x + Math.cos(perp) * radii[i], y: segments[i].y + Math.sin(perp) * radii[i] };
        rightPts[i] = { x: segments[i].x - Math.cos(perp) * radii[i], y: segments[i].y - Math.sin(perp) * radii[i] };
    }

    ctx.save();
    ctx.lineCap = 'round';
    ctx.lineJoin = 'round';

    [-1, 1].forEach((dir) => {
        ctx.save();
        ctx.beginPath();
        for (let i = 2; i < n - 1; i++) {
            const wave = Math.sin(time * 0.008 - i * 0.42 + (dir > 0 ? 0 : Math.PI)) * radii[i] * 1.75;
            const perp = angles[i] + Math.PI / 2;
            const rx = segments[i].x + Math.cos(perp) * wave;
            const ry = segments[i].y + Math.sin(perp) * wave;
            if (i === 2) ctx.moveTo(rx, ry);
            else ctx.lineTo(rx, ry);
        }
        ctx.strokeStyle = dir > 0 ? theme.light : theme.belly;
        ctx.lineWidth = 2.2 * scale;
        ctx.shadowColor = theme.glow;
        ctx.shadowBlur = 14 * scale;
        ctx.globalAlpha = isRoaring ? 0.85 : 0.42;
        ctx.stroke();
        ctx.restore();
    });

    const tail = segments[n - 1];
    ctx.save();
    ctx.translate(tail.x, tail.y);
    ctx.rotate(angles[n - 1] + Math.PI);
    ctx.shadowColor = theme.glow;
    ctx.shadowBlur = 22 * scale;
    for (let f = -3; f <= 3; f++) {
        const len = (32 - Math.abs(f) * 4) * scale;
        const sway = Math.sin(time * 0.013 + f * 0.8) * 6 * scale;
        ctx.beginPath();
        ctx.moveTo(0, 0);
        ctx.quadraticCurveTo(len * 0.5, f * 5.5 * scale + sway, len, f * 3.8 * scale - sway * 0.6);
        ctx.strokeStyle = f === 0 ? '#ffffff' : (Math.abs(f) === 1 ? theme.belly : theme.light);
        ctx.lineWidth = (3.6 - Math.abs(f) * 0.4) * scale;
        ctx.globalAlpha = 0.92;
        ctx.stroke();
    }
    ctx.restore();

    [Math.floor(n * 0.24), Math.floor(n * 0.62)].forEach((idx, legOrder) => {
        if (idx <= 1 || idx >= n - 2) return;
        const base = segments[idx];
        const legScale = scale * (legOrder === 0 ? 1.1 : 0.9);
        [-1, 1].forEach(side => {
            const swing = Math.sin(time * 0.008 + legOrder * 2 + side) * 0.25;
            ctx.save();
            ctx.translate(base.x, base.y);
            ctx.rotate(angles[idx]);
            const hipY = side * radii[idx] * 0.7;
            const kneeX = (-9 + Math.cos(swing) * 3.5) * legScale;
            const kneeY = side * (radii[idx] + 12 * legScale);
            const pawX = (9 + Math.sin(swing) * 4.5) * legScale;
            const pawY = side * (radii[idx] + 18 * legScale);

            ctx.beginPath();
            ctx.moveTo(0, hipY);
            ctx.quadraticCurveTo(kneeX, kneeY, pawX, pawY);
            ctx.strokeStyle = theme.mid;
            ctx.lineWidth = 5 * legScale;
            ctx.shadowColor = theme.glow;
            ctx.shadowBlur = 10 * legScale;
            ctx.stroke();

            ctx.beginPath();
            ctx.moveTo(kneeX, kneeY);
            ctx.quadraticCurveTo(kneeX - 8 * legScale, kneeY + side * 6 * legScale, kneeX - 15 * legScale, kneeY + side * 3 * legScale);
            ctx.strokeStyle = theme.mane;
            ctx.lineWidth = 2.2 * legScale;
            ctx.stroke();

            ctx.strokeStyle = '#ffffff';
            ctx.lineWidth = 1.6 * legScale;
            [-0.5, -0.25, 0, 0.25, 0.5].forEach(c => {
                ctx.beginPath();
                ctx.moveTo(pawX, pawY);
                ctx.lineTo(pawX + Math.cos(c) * 8.5 * legScale, pawY + (Math.sin(c) * 6 + side * 2) * legScale);
                ctx.stroke();
            });
            ctx.restore();
        });
    });

    ctx.beginPath();
    ctx.moveTo(leftPts[0].x, leftPts[0].y);
    for (let i = 1; i < n; i++) ctx.lineTo(leftPts[i].x, leftPts[i].y);
    for (let i = n - 1; i >= 0; i--) ctx.lineTo(rightPts[i].x, rightPts[i].y);
    ctx.closePath();

    const bodyGrad = ctx.createLinearGradient(segments[0].x, segments[0].y, segments[n - 1].x, segments[n - 1].y);
    bodyGrad.addColorStop(0, theme.belly);
    bodyGrad.addColorStop(0.18, theme.light);
    bodyGrad.addColorStop(0.55, theme.mid);
    bodyGrad.addColorStop(0.85, theme.core);
    bodyGrad.addColorStop(1, theme.light);

    ctx.fillStyle = bodyGrad;
    ctx.shadowColor = theme.glow;
    ctx.shadowBlur = (isRoaring ? 30 : 20) * scale;
    ctx.fill();
    ctx.strokeStyle = theme.belly;
    ctx.lineWidth = 1.5 * scale;
    ctx.globalAlpha = 0.85;
    ctx.stroke();
    ctx.globalAlpha = 1;

    ctx.shadowBlur = 0;
    for (let i = n - 3; i >= 2; i--) {
        const s = segments[i];
        const r = radii[i];
        ctx.save();
        ctx.translate(s.x, s.y);
        ctx.rotate(angles[i]);
        ctx.beginPath();
        ctx.arc(0, 0, r * 0.8, -Math.PI * 0.68, Math.PI * 0.68);
        ctx.strokeStyle = i % 2 === 0 ? theme.belly : theme.light;
        ctx.lineWidth = Math.max(1, 1.5 * scale);
        ctx.globalAlpha = 0.72;
        ctx.stroke();

        if (i < n - 3) {
            const finWave = Math.sin(time * 0.016 - i * 0.5) * 3.5 * scale;
            ctx.beginPath();
            ctx.moveTo(r * 0.35, 0);
            ctx.quadraticCurveTo(-r * 0.3, finWave, -r * 1.45, finWave * 1.1);
            ctx.strokeStyle = i % 3 === 0 ? '#ffffff' : theme.mane;
            ctx.lineWidth = Math.max(1.2, 2.5 * scale * (1 - i / n));
            ctx.globalAlpha = 0.92;
            ctx.stroke();
        }
        ctx.restore();
    }

    const head = segments[0];
    ctx.save();
    ctx.translate(head.x, head.y);
    ctx.rotate(angles[0]);
    ctx.globalAlpha = 1;

    const pearlX = 44 * scale + Math.sin(time * 0.008) * 3 * scale;
    const pearlY = Math.cos(time * 0.008) * 4 * scale;
    const pearlGrad = ctx.createRadialGradient(pearlX, pearlY, 1, pearlX, pearlY, 9 * scale);
    pearlGrad.addColorStop(0, '#ffffff');
    pearlGrad.addColorStop(0.45, theme.light);
    pearlGrad.addColorStop(1, 'rgba(251, 191, 36, 0)');
    ctx.fillStyle = pearlGrad;
    ctx.beginPath();
    ctx.arc(pearlX, pearlY, 9 * scale, 0, Math.PI * 2);
    ctx.fill();

    if (isRoaring) {
        const breathGrad = ctx.createRadialGradient(28 * scale, 0, 2 * scale, 56 * scale, 0, 46 * scale);
        breathGrad.addColorStop(0, 'rgba(255, 255, 255, 0.95)');
        breathGrad.addColorStop(0.35, theme.light);
        breathGrad.addColorStop(1, 'rgba(255, 255, 255, 0)');
        ctx.save();
        ctx.globalCompositeOperation = 'lighter';
        ctx.fillStyle = breathGrad;
        ctx.beginPath();
        ctx.moveTo(22 * scale, 0);
        ctx.lineTo(88 * scale, -22 * scale);
        ctx.lineTo(88 * scale, 22 * scale);
        ctx.closePath();
        ctx.fill();
        ctx.restore();
    }

    ctx.shadowColor = theme.glow;
    ctx.shadowBlur = 18 * scale;
    for (let m = -5; m <= 5; m++) {
        const len = (28 - Math.abs(m) * 1.8) * scale;
        const wave = Math.sin(time * 0.015 + m) * 4.5 * scale;
        ctx.beginPath();
        ctx.moveTo(-4 * scale, m * 2.2 * scale);
        ctx.quadraticCurveTo(-len * 0.6, m * 5.5 * scale + wave, -len, Math.sin(m * 0.24) * len * 0.9 - wave * 0.5);
        ctx.strokeStyle = m === 0 ? '#ffffff' : (Math.abs(m) % 2 === 0 ? theme.mane : theme.light);
        ctx.lineWidth = (3.2 - Math.abs(m) * 0.28) * scale;
        ctx.stroke();
    }

    ctx.strokeStyle = '#fffbeb';
    ctx.lineWidth = 3 * scale;
    ctx.shadowColor = theme.light;
    ctx.shadowBlur = 14 * scale;
    [-1, 1].forEach(side => {
        ctx.beginPath();
        ctx.moveTo(-2 * scale, side * 5.5 * scale);
        ctx.bezierCurveTo(-14 * scale, side * 16 * scale, -26 * scale, side * 22 * scale, -40 * scale, side * 13 * scale);
        ctx.stroke();
        ctx.beginPath();
        ctx.moveTo(-16 * scale, side * 15 * scale);
        ctx.quadraticCurveTo(-22 * scale, side * 26 * scale, -30 * scale, side * 27 * scale);
        ctx.lineWidth = 2.1 * scale;
        ctx.stroke();
        ctx.lineWidth = 3 * scale;
    });

    const headGrad = ctx.createLinearGradient(-12 * scale, 0, 30 * scale, 0);
    headGrad.addColorStop(0, theme.core);
    headGrad.addColorStop(0.5, theme.mid);
    headGrad.addColorStop(1, theme.belly);

    ctx.beginPath();
    ctx.moveTo(29 * scale, 0);
    ctx.quadraticCurveTo(24 * scale, -7.5 * scale, 15 * scale, -7.5 * scale);
    ctx.quadraticCurveTo(6 * scale, -14 * scale, -6 * scale, -12 * scale);
    ctx.lineTo(-15 * scale, -6 * scale);
    ctx.lineTo(-11 * scale, 0);
    ctx.lineTo(-15 * scale, 6 * scale);
    ctx.lineTo(-6 * scale, 12 * scale);
    ctx.quadraticCurveTo(6 * scale, 14 * scale, 15 * scale, 7.5 * scale);
    ctx.quadraticCurveTo(24 * scale, 7.5 * scale, 29 * scale, 0);
    ctx.closePath();
    ctx.fillStyle = headGrad;
    ctx.shadowColor = theme.glow;
    ctx.shadowBlur = 22 * scale;
    ctx.fill();
    ctx.strokeStyle = '#ffffff';
    ctx.lineWidth = 1.4 * scale;
    ctx.stroke();

    ctx.fillStyle = theme.core;
    [-1, 1].forEach(side => {
        ctx.beginPath();
        ctx.ellipse(22 * scale, side * 2.8 * scale, 2.2 * scale, 1.1 * scale, side * 0.3, 0, Math.PI * 2);
        ctx.fill();
    });

    ctx.strokeStyle = theme.belly;
    ctx.lineWidth = 2 * scale;
    ctx.shadowColor = theme.glow;
    ctx.shadowBlur = 12 * scale;
    const w1 = Math.sin(time * 0.012) * 9 * scale;
    const w2 = Math.cos(time * 0.012) * 9 * scale;
    [-1, 1].forEach(side => {
        ctx.beginPath();
        ctx.moveTo(21 * scale, side * 5 * scale);
        ctx.bezierCurveTo(30 * scale, side * 16 * scale + w1, 10 * scale, side * 30 * scale + w2, -20 * scale, side * 38 * scale - w1);
        ctx.stroke();
    });

    ctx.shadowColor = '#ffffff';
    ctx.shadowBlur = (isRoaring ? 22 : 14) * scale;
    [-1, 1].forEach(side => {
        ctx.beginPath();
        ctx.moveTo(11 * scale, side * 3.4 * scale);
        ctx.lineTo(1 * scale, side * 9.2 * scale);
        ctx.strokeStyle = '#ffffff';
        ctx.lineWidth = 2.1 * scale;
        ctx.stroke();
        ctx.beginPath();
        ctx.ellipse(6 * scale, side * 5.6 * scale, 4 * scale, 2.1 * scale, side * 0.3, 0, Math.PI * 2);
        ctx.fillStyle = isRoaring ? '#ffffff' : theme.eye;
        ctx.fill();
        ctx.beginPath();
        ctx.ellipse(6.7 * scale, side * 5.6 * scale, 1.2 * scale, 1.8 * scale, 0, 0, Math.PI * 2);
        ctx.fillStyle = '#09090b';
        ctx.fill();
    });

    ctx.restore();
    ctx.restore();
}

// --- 5.2 HUYỀN VŨ THẦN QUY (Level 4) ---
function drawSpiritTortoise(ctx, segments, theme, scale, time, isActing = false) {
    const head = segments[0];
    const next = segments[1] || head;
    const angle = Math.atan2(head.y - next.y, head.x - next.x);

    ctx.save();
    ctx.lineCap = 'round';
    ctx.lineJoin = 'round';

    const snakeLen = Math.min(segments.length, 20);
    if (snakeLen > 5) {
        ctx.save();
        ctx.beginPath();
        for (let i = 2; i < snakeLen; i++) {
            const wave = Math.sin(time * 0.011 - i * 0.55) * 9 * scale;
            const perp = angle + Math.PI / 2;
            const sx = segments[i].x + Math.cos(perp) * wave;
            const sy = segments[i].y + Math.sin(perp) * wave;
            if (i === 2) ctx.moveTo(sx, sy);
            else ctx.lineTo(sx, sy);
        }
        ctx.strokeStyle = theme.mid;
        ctx.lineWidth = 7.5 * scale;
        ctx.shadowColor = theme.glow;
        ctx.shadowBlur = 16 * scale;
        ctx.stroke();
        ctx.strokeStyle = theme.belly;
        ctx.lineWidth = 2.4 * scale;
        ctx.stroke();

        const sTip = segments[snakeLen - 1];
        const sPrev = segments[snakeLen - 2];
        const endWave = Math.sin(time * 0.011 - (snakeLen - 1) * 0.55) * 9 * scale;
        const perp = angle + Math.PI / 2;
        ctx.translate(sTip.x + Math.cos(perp) * endWave, sTip.y + Math.sin(perp) * endWave);
        ctx.rotate(Math.atan2(sTip.y - sPrev.y, sTip.x - sPrev.x));
        ctx.beginPath();
        ctx.moveTo(11 * scale, 0);
        ctx.lineTo(-4 * scale, -5 * scale);
        ctx.lineTo(-2 * scale, 0);
        ctx.lineTo(-4 * scale, 5 * scale);
        ctx.closePath();
        ctx.fillStyle = theme.light;
        ctx.fill();
        ctx.fillStyle = '#fef08a';
        ctx.beginPath();
        ctx.arc(3 * scale, -2.2 * scale, 1.3 * scale, 0, Math.PI * 2);
        ctx.arc(3 * scale, 2.2 * scale, 1.3 * scale, 0, Math.PI * 2);
        ctx.fill();
        ctx.restore();
    }

    ctx.translate(head.x, head.y);
    ctx.rotate(angle);
    drawDivineHalo(ctx, 42 * scale, theme.light, time, isActing);

    if (isActing) {
        ctx.save();
        ctx.rotate(-time * 0.005);
        ctx.strokeStyle = '#fef08a';
        ctx.lineWidth = 2.2 * scale;
        ctx.shadowColor = theme.glow;
        ctx.shadowBlur = 24 * scale;
        ctx.beginPath();
        for (let k = 0; k < 8; k++) {
            const a = (k * Math.PI) / 4;
            if (k === 0) ctx.moveTo(Math.cos(a) * 46 * scale, Math.sin(a) * 46 * scale);
            else ctx.lineTo(Math.cos(a) * 46 * scale, Math.sin(a) * 46 * scale);
        }
        ctx.closePath();
        ctx.stroke();
        ctx.restore();
    }

    const swim = Math.sin(time * 0.008) * 0.28;
    [
        { x: 14, y: -21, a: -0.45 + swim }, { x: 14, y: 21, a: 0.45 - swim },
        { x: -16, y: -20, a: -2.45 - swim }, { x: -16, y: 20, a: 2.45 + swim }
    ].forEach(leg => {
        ctx.save();
        ctx.translate(leg.x * scale, leg.y * scale);
        ctx.rotate(leg.a);
        ctx.beginPath();
        ctx.moveTo(-4 * scale, -5 * scale);
        ctx.quadraticCurveTo(10 * scale, -7 * scale, 17 * scale, 0);
        ctx.quadraticCurveTo(10 * scale, 7 * scale, -4 * scale, 5 * scale);
        ctx.closePath();
        ctx.fillStyle = theme.core;
        ctx.strokeStyle = theme.light;
        ctx.lineWidth = 1.6 * scale;
        ctx.fill();
        ctx.stroke();
        ctx.strokeStyle = '#fef08a';
        [-0.35, 0, 0.35].forEach(c => {
            ctx.beginPath();
            ctx.moveTo(15 * scale, c * 9 * scale);
            ctx.lineTo(22 * scale, c * 12 * scale);
            ctx.stroke();
        });
        ctx.restore();
    });

    ctx.save();
    ctx.beginPath();
    ctx.moveTo(42 * scale, 0);
    ctx.quadraticCurveTo(36 * scale, -10 * scale, 22 * scale, -9 * scale);
    ctx.lineTo(18 * scale, 0);
    ctx.lineTo(22 * scale, 9 * scale);
    ctx.quadraticCurveTo(36 * scale, 10 * scale, 42 * scale, 0);
    ctx.closePath();
    ctx.fillStyle = theme.mid;
    ctx.shadowColor = theme.glow;
    ctx.shadowBlur = 16 * scale;
    ctx.fill();
    ctx.strokeStyle = '#fef08a';
    ctx.lineWidth = 1.5 * scale;
    ctx.stroke();

    const w = Math.sin(time * 0.01) * 4 * scale;
    [-1, 1].forEach(side => {
        ctx.beginPath();
        ctx.moveTo(35 * scale, side * 4.5 * scale);
        ctx.quadraticCurveTo(28 * scale, side * 16 * scale + w, 14 * scale, side * 20 * scale - w);
        ctx.strokeStyle = theme.belly;
        ctx.lineWidth = 1.6 * scale;
        ctx.stroke();
        ctx.beginPath();
        ctx.ellipse(30 * scale, side * 4.2 * scale, 3 * scale, 1.5 * scale, side * 0.25, 0, Math.PI * 2);
        ctx.fillStyle = '#fef08a';
        ctx.fill();
    });
    ctx.restore();

    ctx.beginPath();
    for (let k = 0; k < 10; k++) {
        const a = (k * Math.PI * 2) / 10;
        const spike = k % 2 === 0 ? 1.08 : 0.94;
        if (k === 0) ctx.moveTo(Math.cos(a) * 28 * scale * spike, Math.sin(a) * 23 * scale * spike);
        else ctx.lineTo(Math.cos(a) * 28 * scale * spike, Math.sin(a) * 23 * scale * spike);
    }
    ctx.closePath();
    const shellGrad = ctx.createRadialGradient(-4 * scale, -4 * scale, 3 * scale, 0, 0, 30 * scale);
    shellGrad.addColorStop(0, theme.light);
    shellGrad.addColorStop(0.45, theme.mid);
    shellGrad.addColorStop(1, theme.core);
    ctx.fillStyle = shellGrad;
    ctx.shadowColor = theme.glow;
    ctx.shadowBlur = (isActing ? 30 : 18) * scale;
    ctx.fill();
    ctx.strokeStyle = '#fef08a';
    ctx.lineWidth = 2.4 * scale;
    ctx.stroke();

    ctx.strokeStyle = 'rgba(254, 240, 138, 0.9)';
    ctx.lineWidth = 1.6 * scale;
    ctx.beginPath();
    for (let k = 0; k < 6; k++) {
        const a = (k * Math.PI) / 3;
        if (k === 0) ctx.moveTo(Math.cos(a) * 12 * scale, Math.sin(a) * 10 * scale);
        else ctx.lineTo(Math.cos(a) * 12 * scale, Math.sin(a) * 10 * scale);
    }
    ctx.closePath();
    ctx.stroke();
    for (let k = 0; k < 6; k++) {
        const a = (k * Math.PI) / 3;
        ctx.beginPath();
        ctx.moveTo(Math.cos(a) * 12 * scale, Math.sin(a) * 10 * scale);
        ctx.lineTo(Math.cos(a) * 25 * scale, Math.sin(a) * 20.5 * scale);
        ctx.stroke();
    }
    ctx.beginPath();
    ctx.arc(0, 0, 4.2 * scale, 0, Math.PI * 2);
    ctx.fillStyle = '#fef08a';
    ctx.fill();
    ctx.restore();
}

// --- 5.3 CỬU VĨ THIÊN HỒ (Level 5) ---
function drawNineTailedFox(ctx, segments, theme, scale, time, isActing = false) {
    const head = segments[0];
    const next = segments[1] || head;
    const angle = Math.atan2(head.y - next.y, head.x - next.x);

    ctx.save();
    ctx.lineCap = 'round';
    ctx.lineJoin = 'round';

    ctx.save();
    ctx.beginPath();
    for (let i = 1; i < Math.min(segments.length, 20); i++) {
        const perp = angle + Math.PI / 2;
        const wave = Math.sin(time * 0.008 - i * 0.35) * 14 * scale;
        const rx = segments[i].x + Math.cos(perp) * wave;
        const ry = segments[i].y + Math.sin(perp) * wave;
        if (i === 1) ctx.moveTo(rx, ry);
        else ctx.lineTo(rx, ry);
    }
    ctx.strokeStyle = 'rgba(251, 207, 232, 0.72)';
    ctx.lineWidth = 3.2 * scale;
    ctx.shadowColor = theme.glow;
    ctx.shadowBlur = 16 * scale;
    ctx.stroke();
    ctx.restore();

    ctx.translate(head.x, head.y);
    ctx.rotate(angle);
    drawDivineHalo(ctx, 40 * scale, theme.light, time, isActing);

    const fanSpread = isActing ? 0.3 : 0.23;
    for (let t = -4; t <= 4; t++) {
        const baseA = Math.PI + t * fanSpread;
        const sway = Math.sin(time * 0.0065 + t * 0.75) * (isActing ? 14 : 8) * scale;
        const len = (74 - Math.abs(t) * 4.5) * scale * (isActing ? 1.16 : 1);
        const thickness = (11 - Math.abs(t) * 0.6) * scale;
        const tipX = -12 * scale + Math.cos(baseA) * len;
        const tipY = Math.sin(baseA) * len + sway;
        const midX = -12 * scale + Math.cos(baseA) * (len * 0.56);
        const midY = Math.sin(baseA) * (len * 0.56) - sway * 0.55;
        const perp = baseA + Math.PI / 2;

        const tailGrad = ctx.createLinearGradient(-12 * scale, 0, tipX, tipY);
        tailGrad.addColorStop(0, '#ffffff');
        tailGrad.addColorStop(0.55, theme.light);
        tailGrad.addColorStop(0.85, theme.mid);
        tailGrad.addColorStop(1, '#fef08a');

        ctx.beginPath();
        ctx.moveTo(-10 * scale, 0);
        ctx.quadraticCurveTo(midX + Math.cos(perp) * thickness, midY + Math.sin(perp) * thickness, tipX, tipY);
        ctx.quadraticCurveTo(midX - Math.cos(perp) * thickness, midY - Math.sin(perp) * thickness, -10 * scale, 0);
        ctx.closePath();
        ctx.fillStyle = tailGrad;
        ctx.shadowColor = theme.glow;
        ctx.shadowBlur = (isActing ? 20 : 12) * scale;
        ctx.globalAlpha = 0.92;
        ctx.fill();
        ctx.strokeStyle = 'rgba(255, 255, 255, 0.75)';
        ctx.lineWidth = 1.1 * scale;
        ctx.stroke();
    }
    ctx.globalAlpha = 1;

    ctx.beginPath();
    ctx.ellipse(-5 * scale, 0, 20 * scale, 10.5 * scale, 0, 0, Math.PI * 2);
    ctx.fillStyle = '#ffffff';
    ctx.shadowColor = theme.glow;
    ctx.shadowBlur = 18 * scale;
    ctx.fill();
    ctx.strokeStyle = theme.light;
    ctx.lineWidth = 1.5 * scale;
    ctx.stroke();

    for (let k = -3; k <= 3; k++) {
        ctx.beginPath();
        ctx.moveTo(8 * scale, k * 3 * scale);
        ctx.lineTo(-2 * scale, k * 6.5 * scale);
        ctx.strokeStyle = '#ffffff';
        ctx.lineWidth = 3 * scale;
        ctx.stroke();
    }

    [-1, 1].forEach(side => {
        ctx.beginPath();
        ctx.moveTo(8 * scale, side * 6 * scale);
        ctx.lineTo(-8 * scale, side * 24 * scale);
        ctx.lineTo(18 * scale, side * 11 * scale);
        ctx.closePath();
        ctx.fillStyle = '#ffffff';
        ctx.fill();
        ctx.strokeStyle = theme.mid;
        ctx.lineWidth = 1.5 * scale;
        ctx.stroke();

        ctx.beginPath();
        ctx.moveTo(8 * scale, side * 8.5 * scale);
        ctx.lineTo(-3 * scale, side * 19 * scale);
        ctx.lineTo(15 * scale, side * 11 * scale);
        ctx.closePath();
        ctx.fillStyle = theme.mid;
        ctx.fill();
    });

    ctx.beginPath();
    ctx.moveTo(32 * scale, 0);
    ctx.quadraticCurveTo(22 * scale, -12 * scale, 7 * scale, -11.5 * scale);
    ctx.quadraticCurveTo(2 * scale, 0, 7 * scale, 11.5 * scale);
    ctx.quadraticCurveTo(22 * scale, 12 * scale, 32 * scale, 0);
    ctx.closePath();
    ctx.fillStyle = '#ffffff';
    ctx.fill();
    ctx.strokeStyle = theme.light;
    ctx.lineWidth = 1.5 * scale;
    ctx.stroke();

    ctx.fillStyle = '#ec4899';
    ctx.beginPath();
    ctx.moveTo(16 * scale, 0);
    ctx.lineTo(10 * scale, -3.6 * scale);
    ctx.lineTo(6 * scale, 0);
    ctx.lineTo(10 * scale, 3.6 * scale);
    ctx.closePath();
    ctx.fill();

    [-1, 1].forEach(side => {
        ctx.beginPath();
        ctx.ellipse(18 * scale, side * 5.2 * scale, 4.4 * scale, 1.8 * scale, side * 0.35, 0, Math.PI * 2);
        ctx.fillStyle = isActing ? '#f43f5e' : '#f59e0b';
        ctx.fill();
        ctx.beginPath();
        ctx.arc(19 * scale, side * 5.2 * scale, 1.1 * scale, 0, Math.PI * 2);
        ctx.fillStyle = '#ffffff';
        ctx.fill();
    });

    ctx.beginPath();
    ctx.arc(30.5 * scale, 0, 1.8 * scale, 0, Math.PI * 2);
    ctx.fillStyle = '#ec4899';
    ctx.fill();

    for (let o = 0; o < 3; o++) {
        const oa = time * 0.004 + (o * Math.PI * 2) / 3;
        const ox = Math.cos(oa) * 38 * scale;
        const oy = Math.sin(oa) * 32 * scale;
        const og = ctx.createRadialGradient(ox, oy, 1, ox, oy, 7 * scale);
        og.addColorStop(0, '#ffffff');
        og.addColorStop(0.5, '#f472b6');
        og.addColorStop(1, 'rgba(244, 114, 182, 0)');
        ctx.fillStyle = og;
        ctx.beginPath();
        ctx.arc(ox, oy, 7 * scale, 0, Math.PI * 2);
        ctx.fill();
    }
    ctx.restore();
}

// Tính hướng nhìn nghiêng trái/phải riêng cho từng linh thú (không bị lộn ngược)
function getSideProfilePose(segments) {
    const head = segments[0];
    const ref = segments[Math.min(5, segments.length - 1)] || head;
    const dx = head.x - ref.x;
    const dy = head.y - ref.y;
    if (segments._facing === undefined) segments._facing = 1;
    if (Math.abs(dx) > 2.2) {
        segments._facing = dx > 0 ? 1 : -1;
    }
    const tilt = Math.max(-0.32, Math.min(0.32, dy / 45));
    return { facing: segments._facing, tilt };
}

// --- 5.4 TỬ LÔI KỲ LÂN (Level 6 - Dáng Nghiêng Phi Nước Đại Đạp Mây Lôi) ---
function drawSpiritQilin(ctx, segments, theme, scale, time, isActing = false) {
    const head = segments[0];
    const { facing, tilt } = getSideProfilePose(segments);
    const gallopPhase = time * (isActing ? 0.016 : 0.011);
    const bobY = Math.sin(gallopPhase) * 3.5 * scale;

    ctx.save();
    ctx.translate(head.x, head.y + bobY);
    ctx.scale(facing, 1);
    ctx.rotate(tilt);
    ctx.lineCap = 'round';
    ctx.lineJoin = 'round';

    ctx.save();
    ctx.translate(-2 * scale, -10 * scale);
    drawDivineHalo(ctx, 42 * scale, theme.mane, time, isActing);
    ctx.restore();

    function drawQilinLeg(hipX, hipY, swing, isFront, isFar) {
        const s = Math.sin(swing);
        const c = Math.cos(swing);
        const kneeX = hipX + (isFront ? (8 + s * 9) : (-6 + s * 8)) * scale;
        const kneeY = hipY + (13 - Math.max(0, s) * 4) * scale;
        const hoofX = kneeX + (isFront ? (4 + c * 9) : (-7 + c * 8)) * scale;
        const hoofY = kneeY + (14 - (isFront ? Math.max(0, s) * 5 : 0)) * scale;

        ctx.save();
        ctx.beginPath();
        ctx.moveTo(hipX, hipY);
        ctx.lineTo(kneeX, kneeY);
        ctx.strokeStyle = isFar ? theme.core : theme.mid;
        ctx.lineWidth = (isFront ? 6.2 : 7.2) * scale;
        ctx.shadowColor = theme.glow;
        ctx.shadowBlur = isFar ? 4 : 10 * scale;
        ctx.stroke();

        ctx.beginPath();
        ctx.moveTo(kneeX, kneeY);
        ctx.lineTo(hoofX, hoofY);
        ctx.strokeStyle = isFar ? theme.mid : theme.light;
        ctx.lineWidth = 4.2 * scale;
        ctx.stroke();

        ctx.beginPath();
        ctx.moveTo(kneeX, kneeY);
        ctx.lineTo(kneeX - 7 * scale, kneeY + 5 * scale);
        ctx.strokeStyle = theme.mane;
        ctx.lineWidth = 2 * scale;
        ctx.stroke();

        ctx.beginPath();
        ctx.moveTo(hoofX - 2.5 * scale, hoofY);
        ctx.lineTo(hoofX + 4 * scale, hoofY + 1.5 * scale);
        ctx.lineTo(hoofX + 2.5 * scale, hoofY + 4.5 * scale);
        ctx.lineTo(hoofX - 3 * scale, hoofY + 3.5 * scale);
        ctx.closePath();
        ctx.fillStyle = '#e0f2fe';
        ctx.fill();

        if (!isFar || isActing) {
            ctx.fillStyle = 'rgba(56, 189, 248, 0.72)';
            ctx.shadowColor = '#38bdf8';
            ctx.shadowBlur = 10 * scale;
            ctx.beginPath();
            ctx.arc(hoofX - 2 * scale, hoofY + 5 * scale, 4 * scale, 0, Math.PI * 2);
            ctx.arc(hoofX + 3 * scale, hoofY + 5.5 * scale, 3 * scale, 0, Math.PI * 2);
            ctx.fill();
        }
        ctx.restore();
    }

    drawQilinLeg(-18 * scale, 2 * scale, gallopPhase + Math.PI, false, true);
    drawQilinLeg(12 * scale, 2 * scale, gallopPhase + 0.5, true, true);

    const tailWave = Math.sin(time * 0.012) * 8 * scale;
    ctx.save();
    ctx.beginPath();
    ctx.moveTo(-24 * scale, -4 * scale);
    ctx.bezierCurveTo(-38 * scale, -14 * scale + tailWave, -48 * scale, 4 * scale - tailWave, -60 * scale, -10 * scale + tailWave);
    ctx.strokeStyle = theme.mid;
    ctx.lineWidth = 4.2 * scale;
    ctx.shadowColor = theme.glow;
    ctx.shadowBlur = 14 * scale;
    ctx.stroke();

    for (let f = -2; f <= 2; f++) {
        ctx.beginPath();
        ctx.moveTo(-54 * scale, -6 * scale + tailWave * 0.7);
        ctx.quadraticCurveTo(
            -65 * scale, (-14 + f * 5) * scale + tailWave,
            (-74 + Math.abs(f) * 3) * scale, (-10 + f * 6) * scale + tailWave * 1.1
        );
        ctx.strokeStyle = f === 0 ? '#ffffff' : (Math.abs(f) === 1 ? theme.mane : theme.light);
        ctx.lineWidth = (3.4 - Math.abs(f) * 0.5) * scale;
        ctx.stroke();
    }
    ctx.restore();

    const bodyGrad = ctx.createLinearGradient(-28 * scale, 10 * scale, 26 * scale, -28 * scale);
    bodyGrad.addColorStop(0, theme.core);
    bodyGrad.addColorStop(0.5, theme.mid);
    bodyGrad.addColorStop(1, theme.light);

    ctx.beginPath();
    ctx.moveTo(-25 * scale, -4 * scale);
    ctx.quadraticCurveTo(-10 * scale, -13 * scale, 6 * scale, -9 * scale);
    ctx.quadraticCurveTo(14 * scale, -16 * scale, 18 * scale, -27 * scale);
    ctx.lineTo(27 * scale, -23 * scale);
    ctx.quadraticCurveTo(22 * scale, -6 * scale, 18 * scale, 5 * scale);
    ctx.quadraticCurveTo(4 * scale, 10 * scale, -8 * scale, 6 * scale);
    ctx.quadraticCurveTo(-22 * scale, 10 * scale, -25 * scale, -4 * scale);
    ctx.closePath();

    ctx.fillStyle = bodyGrad;
    ctx.shadowColor = theme.glow;
    ctx.shadowBlur = (isActing ? 26 : 14) * scale;
    ctx.fill();
    ctx.strokeStyle = theme.belly;
    ctx.lineWidth = 1.4 * scale;
    ctx.stroke();

    ctx.shadowBlur = 0;
    ctx.strokeStyle = 'rgba(224, 242, 254, 0.52)';
    ctx.lineWidth = 1.1 * scale;
    for (let sx = -15; sx <= 10; sx += 6) {
        ctx.beginPath();
        ctx.arc(sx * scale, -1 * scale, 5.5 * scale, -0.8, 0.9);
        ctx.stroke();
    }

    ctx.shadowColor = '#38bdf8';
    ctx.shadowBlur = 12 * scale;
    for (let m = 0; m < 7; m++) {
        const my = (-27 + m * 3.4) * scale;
        const mx = (18 - m * 2.2) * scale;
        const mWave = Math.sin(time * 0.016 + m) * 3.5 * scale;
        ctx.beginPath();
        ctx.moveTo(mx, my);
        ctx.quadraticCurveTo(mx - 10 * scale, my - 3 * scale + mWave, mx - (19 - m * 1.1) * scale, my + 2 * scale - mWave);
        ctx.strokeStyle = m % 2 === 0 ? theme.mane : theme.light;
        ctx.lineWidth = (3.0 - m * 0.2) * scale;
        ctx.stroke();
    }

    drawQilinLeg(-16 * scale, 4 * scale, gallopPhase, false, false);
    drawQilinLeg(14 * scale, 3 * scale, gallopPhase + Math.PI + 0.4, true, false);

    ctx.save();
    ctx.translate(22 * scale, -26 * scale);

    ctx.strokeStyle = '#ffffff';
    ctx.lineWidth = 3.2 * scale;
    ctx.shadowColor = '#38bdf8';
    ctx.shadowBlur = (isActing ? 26 : 14) * scale;
    ctx.beginPath();
    ctx.moveTo(2 * scale, -5 * scale);
    ctx.bezierCurveTo(-4 * scale, -18 * scale, -16 * scale, -24 * scale, -26 * scale, -22 * scale);
    ctx.stroke();
    ctx.lineWidth = 2.1 * scale;
    ctx.beginPath();
    ctx.moveTo(-7 * scale, -16 * scale);
    ctx.quadraticCurveTo(-5 * scale, -25 * scale, -11 * scale, -28 * scale);
    ctx.stroke();

    ctx.beginPath();
    ctx.moveTo(-3 * scale, -4 * scale);
    ctx.lineTo(-10 * scale, -11 * scale);
    ctx.lineTo(-1 * scale, -7 * scale);
    ctx.closePath();
    ctx.fillStyle = theme.light;
    ctx.fill();

    const jawOpen = isActing ? 4.5 * scale : 0;
    ctx.beginPath();
    ctx.moveTo(-5 * scale, -3 * scale);
    ctx.quadraticCurveTo(3 * scale, -10 * scale, 11 * scale, -6 * scale);
    ctx.quadraticCurveTo(18 * scale, -6 * scale, 21 * scale, -2 * scale);
    ctx.lineTo(19 * scale, 3 * scale);
    ctx.lineTo(7 * scale, 3 * scale);
    ctx.lineTo(16 * scale, 6 * scale + jawOpen);
    ctx.quadraticCurveTo(6 * scale, 9 * scale + jawOpen * 0.5, -4 * scale, 4 * scale);
    ctx.closePath();

    ctx.fillStyle = theme.mid;
    ctx.shadowColor = theme.glow;
    ctx.shadowBlur = 14 * scale;
    ctx.fill();
    ctx.strokeStyle = '#ffffff';
    ctx.lineWidth = 1.2 * scale;
    ctx.stroke();

    const wv = Math.sin(time * 0.013) * 4 * scale;
    ctx.beginPath();
    ctx.moveTo(16 * scale, 1 * scale);
    ctx.bezierCurveTo(10 * scale, 10 * scale + wv, -2 * scale, 12 * scale - wv, -14 * scale, 9 * scale + wv);
    ctx.strokeStyle = theme.mane;
    ctx.lineWidth = 1.6 * scale;
    ctx.stroke();

    ctx.beginPath();
    ctx.ellipse(6 * scale, -3 * scale, 3.2 * scale, 1.6 * scale, -0.25, 0, Math.PI * 2);
    ctx.fillStyle = '#fef08a';
    ctx.shadowColor = '#fef08a';
    ctx.shadowBlur = 10 * scale;
    ctx.fill();
    ctx.beginPath();
    ctx.arc(6.8 * scale, -3 * scale, 0.9 * scale, 0, Math.PI * 2);
    ctx.fillStyle = '#09090b';
    ctx.fill();

    ctx.restore();
    ctx.restore();
}

// --- 5.5 HỎA PHỤNG HOÀNG (Level 7 - Dáng Bay Nghiêng Sải Cánh 2 Tầng + Đuôi Công Lửa) ---
function drawSpiritPhoenix(ctx, segments, theme, scale, time, isActing = false) {
    const head = segments[0];
    const { facing, tilt } = getSideProfilePose(segments);
    const flapSpeed = isActing ? 0.02 : 0.01;
    const flap = Math.sin(time * flapSpeed);
    const flapLag = Math.sin(time * flapSpeed - 0.55);

    ctx.save();
    ctx.lineCap = 'round';
    ctx.lineJoin = 'round';

    const tailAnchorX = head.x - facing * 16 * scale;
    const tailAnchorY = head.y + 6 * scale;
    for (let f = -2; f <= 2; f++) {
        ctx.save();
        ctx.beginPath();
        ctx.moveTo(tailAnchorX, tailAnchorY);
        const maxSeg = Math.min(segments.length, 28 - Math.abs(f) * 3);
        let tipX = tailAnchorX;
        let tipY = tailAnchorY;

        for (let i = 2; i < maxSeg; i++) {
            const wave = Math.sin(time * 0.01 - i * 0.32 + f * 0.8) * (4 + i * 0.35) * scale;
            const spreadY = f * (2.5 + i * 0.72) * scale;
            const px = segments[i].x - facing * 10 * scale;
            const py = segments[i].y + 6 * scale + spreadY + wave;
            ctx.lineTo(px, py);
            tipX = px;
            tipY = py;
        }
        ctx.strokeStyle = f === 0 ? '#ffffff' : (Math.abs(f) === 1 ? theme.belly : theme.light);
        ctx.lineWidth = (3.4 - Math.abs(f) * 0.45) * scale;
        ctx.shadowColor = theme.glow;
        ctx.shadowBlur = 14 * scale;
        ctx.globalAlpha = 0.9;
        ctx.stroke();

        ctx.beginPath();
        ctx.ellipse(tipX, tipY, 6.2 * scale, 4.2 * scale, 0, 0, Math.PI * 2);
        ctx.fillStyle = theme.mid;
        ctx.fill();
        ctx.beginPath();
        ctx.ellipse(tipX, tipY, 3.8 * scale, 2.5 * scale, 0, 0, Math.PI * 2);
        ctx.fillStyle = '#fde047';
        ctx.fill();
        ctx.beginPath();
        ctx.arc(tipX, tipY, 1.5 * scale, 0, Math.PI * 2);
        ctx.fillStyle = '#ffffff';
        ctx.fill();
        ctx.restore();
    }

    ctx.translate(head.x, head.y - flap * 4 * scale);
    ctx.scale(facing, 1);
    ctx.rotate(tilt);

    ctx.save();
    ctx.translate(-2 * scale, -8 * scale);
    drawDivineHalo(ctx, 44 * scale, theme.belly, time, isActing);
    ctx.restore();

    function drawPhoenixWing(originX, originY, flapVal, isFar) {
        ctx.save();
        ctx.translate(originX, originY);
        const wingLift = flapVal * (isFar ? 24 : 30) * scale;
        const wingScale = isFar ? 0.84 : 1.04;

        for (let i = 0; i < 7; i++) {
            const ratio = i / 6;
            const len = (62 - ratio * 22) * scale * wingScale;
            const spreadAngle = (-1.15 - ratio * 0.72) + flapVal * 0.38;
            const tipX = Math.cos(spreadAngle) * len;
            const tipY = Math.sin(spreadAngle) * len - wingLift * 0.35;
            const ctrlX = Math.cos(spreadAngle + 0.25) * len * 0.58;
            const ctrlY = Math.sin(spreadAngle + 0.25) * len * 0.58 - wingLift * 0.2;

            const fGrad = ctx.createLinearGradient(0, 0, tipX, tipY);
            if (isFar) {
                fGrad.addColorStop(0, theme.core);
                fGrad.addColorStop(0.6, theme.mid);
                fGrad.addColorStop(1, theme.light);
            } else {
                fGrad.addColorStop(0, theme.mid);
                fGrad.addColorStop(0.55, theme.light);
                fGrad.addColorStop(0.88, theme.belly);
                fGrad.addColorStop(1, '#ffffff');
            }

            ctx.beginPath();
            ctx.moveTo(-ratio * 10 * scale, ratio * 3 * scale);
            ctx.quadraticCurveTo(ctrlX + 5 * scale, ctrlY - 4 * scale, tipX, tipY);
            ctx.quadraticCurveTo(ctrlX - 5 * scale, ctrlY + 5 * scale, (-ratio * 10 - 6) * scale, (ratio * 3 + 5) * scale);
            ctx.closePath();

            ctx.fillStyle = fGrad;
            ctx.shadowColor = theme.glow;
            ctx.shadowBlur = (isActing ? 20 : 12) * scale;
            ctx.fill();

            ctx.strokeStyle = isFar ? 'rgba(251, 146, 60, 0.55)' : 'rgba(254, 240, 138, 0.85)';
            ctx.lineWidth = 1 * scale;
            ctx.stroke();
        }
        ctx.restore();
    }

    drawPhoenixWing(4 * scale, -5 * scale, flapLag, true);

    const bodyGrad = ctx.createLinearGradient(-20 * scale, 10 * scale, 26 * scale, -24 * scale);
    bodyGrad.addColorStop(0, theme.core);
    bodyGrad.addColorStop(0.45, theme.mid);
    bodyGrad.addColorStop(0.82, theme.light);
    bodyGrad.addColorStop(1, theme.belly);

    ctx.beginPath();
    ctx.moveTo(-22 * scale, 7 * scale);
    ctx.quadraticCurveTo(-8 * scale, -6 * scale, 8 * scale, -4 * scale);
    ctx.bezierCurveTo(18 * scale, -6 * scale, 16 * scale, -20 * scale, 26 * scale, -23 * scale);
    ctx.quadraticCurveTo(32 * scale, -23 * scale, 31 * scale, -17 * scale);
    ctx.bezierCurveTo(23 * scale, -14 * scale, 24 * scale, -1 * scale, 14 * scale, 7 * scale);
    ctx.quadraticCurveTo(0, 14 * scale, -22 * scale, 7 * scale);
    ctx.closePath();

    ctx.fillStyle = bodyGrad;
    ctx.shadowColor = theme.glow;
    ctx.shadowBlur = (isActing ? 26 : 16) * scale;
    ctx.fill();
    ctx.strokeStyle = theme.belly;
    ctx.lineWidth = 1.3 * scale;
    ctx.stroke();

    ctx.save();
    ctx.translate(27 * scale, -21 * scale);

    [-1, 0, 1].forEach((k) => {
        const cWave = Math.sin(time * 0.012 + k) * 3.5 * scale;
        const len = (k === 0 ? 30 : 23) * scale;
        ctx.beginPath();
        ctx.moveTo(-1 * scale, -2 * scale);
        ctx.quadraticCurveTo(-len * 0.5, (-10 + k * 4) * scale + cWave, -len, (-6 + k * 6) * scale - cWave);
        ctx.strokeStyle = k === 0 ? '#ffffff' : theme.belly;
        ctx.lineWidth = (k === 0 ? 2.4 : 1.7) * scale;
        ctx.shadowColor = theme.glow;
        ctx.shadowBlur = 10 * scale;
        ctx.stroke();

        ctx.beginPath();
        ctx.arc(-len, (-6 + k * 6) * scale - cWave, 2.2 * scale, 0, Math.PI * 2);
        ctx.fillStyle = '#fef08a';
        ctx.fill();
    });

    const beakOpen = isActing ? 3 * scale : 0;
    ctx.fillStyle = '#fef08a';
    ctx.beginPath();
    ctx.moveTo(4 * scale, -1.5 * scale);
    ctx.quadraticCurveTo(13 * scale, -1 * scale, 16 * scale, 3.5 * scale);
    ctx.lineTo(4 * scale, 2 * scale);
    ctx.closePath();
    ctx.fill();

    if (beakOpen > 0) {
        ctx.beginPath();
        ctx.moveTo(4 * scale, 2.2 * scale);
        ctx.lineTo(13 * scale, 4.5 * scale + beakOpen);
        ctx.lineTo(4 * scale, 4.2 * scale + beakOpen * 0.5);
        ctx.closePath();
        ctx.fill();
    }

    ctx.beginPath();
    ctx.ellipse(1.5 * scale, -0.5 * scale, 2.5 * scale, 1.3 * scale, -0.2, 0, Math.PI * 2);
    ctx.fillStyle = '#ffffff';
    ctx.shadowColor = '#ffffff';
    ctx.shadowBlur = 8 * scale;
    ctx.fill();
    ctx.beginPath();
    ctx.arc(2 * scale, -0.5 * scale, 0.8 * scale, 0, Math.PI * 2);
    ctx.fillStyle = '#09090b';
    ctx.fill();
    ctx.restore();

    drawPhoenixWing(0, -1 * scale, flap, false);

    ctx.restore();
}

function drawSpiritBeast(ctx, level, segments, theme, scale, time, isActing) {
    switch (theme.beast) {
        case 'quy':   drawSpiritTortoise(ctx, segments, theme, scale * 1.15, time, isActing); break;
        case 'holy':  drawNineTailedFox(ctx, segments, theme, scale * 1.12, time, isActing); break;
        case 'lan':   drawSpiritQilin(ctx, segments, theme, scale * 1.15, time, isActing); break;
        case 'phung': drawSpiritPhoenix(ctx, segments, theme, scale * 1.12, time, isActing); break;
        default:      drawEasternDragon(ctx, segments, theme, scale * 1.08, time, isActing); break;
    }
}

// =========================================================================
// 6. ĐỘT PHÁ CẢNH GIỚI THEO TỪNG LINH THÚ & ĐẠI CẢNH NGŨ THÚ PHI THĂNG (LV 8)
// =========================================================================
function updateTrailSegments(segments, headX, headY, segDist) {
    segments[0].x = headX;
    segments[0].y = headY;
    for (let i = 1; i < segments.length; i++) {
        const prev = segments[i - 1];
        const curr = segments[i];
        const dx = prev.x - curr.x;
        const dy = prev.y - curr.y;
        const dist = Math.hypot(dx, dy) || 1;
        curr.x = prev.x - (dx / dist) * segDist;
        curr.y = prev.y - (dy / dist) * segDist;
    }
}

function playAscensionSymphonyAudio() {
    try {
        const AudioCtx = window.AudioContext || window.webkitAudioContext;
        if (!AudioCtx) return;
        const ctx = new AudioCtx();

        playBreakthroughAudio();
        setTimeout(() => playBeastClickAudio(8), 150);
        setTimeout(() => {
            playBeastClickAudio(7);
            const tAsc = ctx.currentTime;
            [523.25, 659.25, 783.99, 1046.5, 1318.5, 1567.98].forEach((freq, idx) => {
                const osc = ctx.createOscillator();
                const g = ctx.createGain();
                osc.type = 'sine';
                osc.frequency.setValueAtTime(freq, tAsc + idx * 0.07);
                g.gain.setValueAtTime(0.0001, tAsc + idx * 0.07);
                g.gain.linearRampToValueAtTime(0.11 / (1 + idx * 0.15), tAsc + idx * 0.07 + 0.08);
                g.gain.exponentialRampToValueAtTime(0.0001, tAsc + 2.4);
                osc.connect(g);
                g.connect(ctx.destination);
                osc.start(tAsc + idx * 0.07);
                osc.stop(tAsc + 2.5);
            });
        }, 1820);
    } catch (e) {}
}

function playDragonBreakthrough(level, onPeakCallback) {
    const lv = typeof level === 'number' && !isNaN(level) ? level : 8;
    const canvas = document.createElement('canvas');
    canvas.style.cssText = 'position:fixed;inset:0;width:100vw;height:100vh;pointer-events:none;z-index:10000;';
    document.body.appendChild(canvas);

    const ctx = canvas.getContext('2d');
    if (!ctx) {
        canvas.remove();
        onPeakCallback?.();
        return;
    }
    const w = (canvas.width = window.innerWidth);
    const h = (canvas.height = window.innerHeight);
    const cx = w * 0.5;
    const cy = h * 0.52;

    if (lv >= 8) {
        const beastConfigs = [
            { level: 4, startX: -120,    startY: h * 0.88, orbitAngle: Math.PI * 0.75,  laneX: -175, laneY: 95,  scale: 1.18 },
            { level: 5, startX: -120,    startY: h * 0.16, orbitAngle: -Math.PI * 0.75, laneX: -120, laneY: 45,  scale: 1.15 },
            { level: 6, startX: w + 120, startY: h * 0.88, orbitAngle: Math.PI * 0.25,  laneX: 175,  laneY: 95,  scale: 1.18 },
            { level: 7, startX: w + 120, startY: h * 0.16, orbitAngle: -Math.PI * 0.25, laneX: 120,  laneY: 45,  scale: 1.15 },
            { level: 8, startX: w * 0.5, startY: h + 140,  orbitAngle: Math.PI * 0.5,   laneX: 0,    laneY: -35, scale: 1.38 }
        ];

        const beasts = beastConfigs.map(cfg => {
            const theme = getDragonTheme(cfg.level);
            const segs = Array.from({ length: 34 }, () => ({ x: cfg.startX, y: cfg.startY }));
            return { ...cfg, theme, segments: segs };
        });

        const particles = [];
        playAscensionSymphonyAudio();

        const duration = 4400;
        const convergeEnd = 1950;
        const burstEnd = 2450;
        const startTime = performance.now();
        let modalTriggered = false;
        let burstShaken = false;

        const cleanupTimer = setTimeout(() => { if (canvas.parentNode) canvas.remove(); }, duration + 700);

        function animateAscension(now) {
            try {
                const elapsed = Math.max(0, now - startTime);
                const progress = Math.min(1, elapsed / duration);
                ctx.clearRect(0, 0, w, h);

                const skyAlpha = progress < 0.82 ? Math.min(0.42, progress * 1.4) : Math.max(0, (1 - progress) * 2.2);
                ctx.fillStyle = `rgba(6, 12, 16, ${skyAlpha})`;
                ctx.fillRect(0, 0, w, h);

                const arrayAlpha = elapsed < burstEnd
                    ? Math.min(0.9, elapsed / 900)
                    : Math.max(0, 1 - (elapsed - burstEnd) / 900);

                if (arrayAlpha > 0.02) {
                    const arrayR = Math.min(w, h) * (0.24 + Math.min(0.08, elapsed / 25000));
                    ctx.save();
                    ctx.translate(cx, cy);
                    ctx.globalAlpha = arrayAlpha;

                    const aura = ctx.createRadialGradient(0, 0, 10, 0, 0, arrayR * 1.45);
                    aura.addColorStop(0, 'rgba(254, 240, 138, 0.38)');
                    aura.addColorStop(0.55, 'rgba(245, 158, 11, 0.14)');
                    aura.addColorStop(1, 'rgba(0, 0, 0, 0)');
                    ctx.fillStyle = aura;
                    ctx.beginPath();
                    ctx.arc(0, 0, arrayR * 1.45, 0, Math.PI * 2);
                    ctx.fill();

                    ctx.rotate(now * 0.0018);
                    ctx.strokeStyle = '#fde047';
                    ctx.lineWidth = 2.2;
                    ctx.shadowColor = '#fbbf24';
                    ctx.shadowBlur = 20;
                    ctx.beginPath();
                    ctx.arc(0, 0, arrayR, 0, Math.PI * 2);
                    ctx.stroke();

                    ctx.beginPath();
                    for (let k = 0; k < 5; k++) {
                        const a = (k * 4 * Math.PI) / 5 - Math.PI / 2;
                        const px = Math.cos(a) * arrayR * 0.92;
                        const py = Math.sin(a) * arrayR * 0.92;
                        if (k === 0) ctx.moveTo(px, py);
                        else ctx.lineTo(px, py);
                    }
                    ctx.closePath();
                    ctx.strokeStyle = 'rgba(254, 249, 195, 0.78)';
                    ctx.lineWidth = 1.6;
                    ctx.stroke();
                    ctx.restore();
                }

                if (elapsed >= convergeEnd) {
                    if (!burstShaken) {
                        burstShaken = true;
                        document.body.classList.add('realm-shake');
                        setTimeout(() => document.body.classList.remove('realm-shake'), 420);
                    }

                    const postElapsed = elapsed - convergeEnd;
                    if (postElapsed < 520) {
                        const flash = Math.max(0, 0.58 * (1 - postElapsed / 520));
                        ctx.fillStyle = `rgba(254, 252, 232, ${flash})`;
                        ctx.fillRect(0, 0, w, h);

                        const shockR = (postElapsed / 520) * Math.max(w, h) * 0.75;
                        ctx.save();
                        ctx.beginPath();
                        ctx.arc(cx, cy, shockR, 0, Math.PI * 2);
                        ctx.strokeStyle = '#fef08a';
                        ctx.lineWidth = Math.max(1, 6 * (1 - postElapsed / 520));
                        ctx.globalAlpha = 1 - postElapsed / 520;
                        ctx.stroke();
                        ctx.restore();
                    }

                    const beamLife = elapsed < 3600 ? Math.min(1, postElapsed / 280) : Math.max(0, 1 - (elapsed - 3600) / 800);
                    const beamHalfW = (130 + Math.sin(now * 0.02) * 14) * beamLife;
                    if (beamHalfW > 2) {
                        ctx.save();
                        ctx.globalCompositeOperation = 'lighter';
                        const beamGrad = ctx.createLinearGradient(cx - beamHalfW, 0, cx + beamHalfW, 0);
                        beamGrad.addColorStop(0, 'rgba(251, 191, 36, 0)');
                        beamGrad.addColorStop(0.25, `rgba(251, 191, 36, ${0.22 * beamLife})`);
                        beamGrad.addColorStop(0.5, `rgba(255, 255, 255, ${0.52 * beamLife})`);
                        beamGrad.addColorStop(0.75, `rgba(251, 191, 36, ${0.22 * beamLife})`);
                        beamGrad.addColorStop(1, 'rgba(251, 191, 36, 0)');
                        ctx.fillStyle = beamGrad;
                        ctx.fillRect(cx - beamHalfW, 0, beamHalfW * 2, h);
                        ctx.restore();
                    }
                }

                const isConverging = elapsed < convergeEnd;
                const isAscending = elapsed >= burstEnd;

                beasts.forEach((b) => {
                    let hx, hy, beastScale = b.scale;

                    if (isConverging) {
                        const t = elapsed / convergeEnd;
                        const ease = 1 - Math.pow(1 - t, 2.2);
                        const spiralR = (1 - ease) * Math.min(w, h) * 0.36 + 58;
                        const curAngle = b.orbitAngle + ease * Math.PI * 1.65;
                        const baseX = b.startX + (cx - b.startX) * ease;
                        const baseY = b.startY + (cy - b.startY) * ease;
                        hx = baseX + Math.cos(curAngle) * (spiralR * 0.45);
                        hy = baseY + Math.sin(curAngle) * (spiralR * 0.45);
                    } else if (!isAscending) {
                        const t = (elapsed - convergeEnd) / (burstEnd - convergeEnd);
                        const spinAngle = b.orbitAngle + Math.PI * 1.65 + t * Math.PI * 1.4;
                        const gatherR = 54 * (1 - t * 0.35);
                        hx = cx + Math.cos(spinAngle) * gatherR;
                        hy = cy + Math.sin(spinAngle) * gatherR;
                        beastScale = b.scale * (1 + Math.sin(t * Math.PI) * 0.14);
                    } else {
                        const t = (elapsed - burstEnd) / (duration - burstEnd);
                        const ascendEase = Math.pow(t, 1.55);
                        const startFormX = cx + b.laneX * Math.min(1, t * 2.4);
                        const startFormY = cy + b.laneY * Math.min(1, t * 2.4);
                        hx = startFormX + Math.sin(t * Math.PI * 3 + b.level) * 14;
                        hy = startFormY - ascendEase * (h * 0.92 + 240);
                        beastScale = b.scale * (1.08 - t * 0.22);
                    }

                    updateTrailSegments(b.segments, hx, hy, 9.5);

                    for (let k = 0; k < 2; k++) {
                        const pick = b.segments[Math.floor(Math.random() * 14)];
                        particles.push({
                            x: pick.x + (Math.random() - 0.5) * 26,
                            y: pick.y + (Math.random() - 0.5) * 26,
                            vx: (Math.random() - 0.5) * 2.2,
                            vy: isAscending ? (1.2 + Math.random() * 2.2) : ((Math.random() - 0.5) * 2.2),
                            life: 1,
                            size: 2.4 + Math.random() * 3.4,
                            color: Math.random() > 0.35 ? b.theme.glow : '#fef08a'
                        });
                    }

                    drawSpiritBeast(ctx, b.level, b.segments, b.theme, beastScale, now, !isConverging);
                });

                ctx.save();
                ctx.globalCompositeOperation = 'lighter';
                for (let i = particles.length - 1; i >= 0; i--) {
                    const p = particles[i];
                    p.x += p.vx;
                    p.y += p.vy;
                    p.life -= 0.024;
                    if (p.life <= 0) { particles.splice(i, 1); continue; }
                    ctx.beginPath();
                    ctx.arc(p.x, p.y, Math.max(0.2, p.size * p.life), 0, Math.PI * 2);
                    ctx.fillStyle = p.color;
                    ctx.globalAlpha = Math.max(0, p.life * 0.88);
                    ctx.fill();
                }
                ctx.restore();

                if (!modalTriggered && elapsed >= burstEnd + 180) {
                    modalTriggered = true;
                    if (typeof onPeakCallback === 'function') onPeakCallback();
                }

                if (progress < 1) requestAnimationFrame(animateAscension);
                else { clearTimeout(cleanupTimer); canvas.remove(); }
            } catch (err) {
                clearTimeout(cleanupTimer);
                canvas.remove();
                if (!modalTriggered && typeof onPeakCallback === 'function') { modalTriggered = true; onPeakCallback(); }
            }
        }

        requestAnimationFrame(animateAscension);
        return;
    }

    const theme = getDragonTheme(lv);
    const hasBeast = lv >= 4;
    const numSegments = 36;
    const segDist = 10.5;
    const segments = Array.from({ length: numSegments }, () => ({ x: -180, y: h * 0.74 }));
    const particles = [];

    if (hasBeast) {
        playBeastClickAudio(lv);
    } else {
        playBreakthroughAudio();
    }

    if (lv === 6) {
        document.body.classList.add('realm-shake');
        setTimeout(() => document.body.classList.remove('realm-shake'), 360);
    }

    const duration = hasBeast ? 3000 : 2100;
    const startTime = performance.now();
    let modalTriggered = false;
    const cleanupTimer = setTimeout(() => { if (canvas.parentNode) canvas.remove(); }, duration + 600);

    function animateSingleRealm(now) {
        try {
            const elapsed = Math.max(0, now - startTime);
            const progress = Math.min(1, elapsed / duration);
            ctx.clearRect(0, 0, w, h);

            if (elapsed < 560) {
                const p1 = elapsed / 560;
                const flashColor = lv === 6 ? '224, 242, 254'
                    : (lv === 5 ? '253, 242, 248'
                        : (lv === 4 ? '204, 251, 241' : '254, 249, 195'));
                ctx.fillStyle = `rgba(${flashColor}, ${Math.max(0, 0.36 * (1 - p1))})`;
                ctx.fillRect(0, 0, w, h);

                if (lv === 6 && elapsed < 360 && Math.floor(elapsed / 55) % 2 === 0) {
                    ctx.save();
                    ctx.globalCompositeOperation = 'lighter';
                    ctx.shadowColor = '#38bdf8';
                    ctx.shadowBlur = 22;
                    drawLightningBolt(ctx, w * 0.34, 0, cx, cy, 95, '#e0f2fe', 3.4);
                    drawLightningBolt(ctx, w * 0.66, 0, cx, cy, 95, theme.light, 2.6);
                    ctx.restore();
                }

                const shockR = Math.max(1, p1 * Math.min(w, h) * 0.6);
                ctx.save();
                ctx.beginPath();
                ctx.arc(cx, cy, shockR, 0, Math.PI * 2);
                ctx.strokeStyle = hasBeast ? theme.light : '#fde047';
                ctx.lineWidth = Math.max(0.6, 3.8 * (1 - p1));
                ctx.globalAlpha = Math.max(0, 1 - p1);
                ctx.stroke();
                ctx.restore();
            }

            if (hasBeast) {
                const beastProg = Math.max(0, (elapsed - 120) / (duration - 120));
                if (beastProg > 0) {
                    const hx = -160 + (w + 460) * beastProg;
                    const baseY = h * (0.72 - 0.42 * beastProg);
                    const hy = baseY + Math.sin(beastProg * Math.PI * 3.2) * (h * 0.13);

                    updateTrailSegments(segments, hx, hy, segDist);

                    for (let k = 0; k < 4; k++) {
                        const pick = segments[Math.floor(Math.random() * 18)];
                        particles.push({
                            x: pick.x + (Math.random() - 0.5) * 32,
                            y: pick.y + (Math.random() - 0.5) * 32,
                            vx: (Math.random() - 0.5) * 2.5 - 0.6,
                            vy: (Math.random() - 0.5) * 2.5 - 0.7,
                            life: 1,
                            size: Math.random() * 4 + 1.5,
                            color: Math.random() > 0.4 ? theme.glow : theme.belly
                        });
                    }

                    ctx.save();
                    ctx.globalCompositeOperation = 'lighter';
                    for (let i = particles.length - 1; i >= 0; i--) {
                        const p = particles[i];
                        p.x += p.vx; p.y += p.vy; p.life -= 0.024;
                        if (p.life <= 0) { particles.splice(i, 1); continue; }
                        ctx.beginPath();
                        ctx.arc(p.x, p.y, Math.max(0.2, p.size * p.life), 0, Math.PI * 2);
                        ctx.fillStyle = p.color;
                        ctx.globalAlpha = Math.max(0, p.life * 0.85);
                        ctx.fill();
                    }
                    ctx.restore();

                    const isPeaking = beastProg > 0.3 && beastProg < 0.65;
                    drawSpiritBeast(ctx, lv, segments, theme, 1.48, now, isPeaking);
                }
            }

            if (!modalTriggered && progress >= (hasBeast ? 0.4 : 0.28)) {
                modalTriggered = true;
                if (typeof onPeakCallback === 'function') onPeakCallback();
            }

            if (progress < 1) requestAnimationFrame(animateSingleRealm);
            else { clearTimeout(cleanupTimer); canvas.remove(); }
        } catch (err) {
            clearTimeout(cleanupTimer);
            canvas.remove();
            if (!modalTriggered && typeof onPeakCallback === 'function') { modalTriggered = true; onPeakCallback(); }
        }
    }

    requestAnimationFrame(animateSingleRealm);
}

// =========================================================================
// 7. LINH THÚ HỘ MỆNH THEO CHUỘT + ÂM THANH & HIỆU ỨNG CLICK RIÊNG TỪNG LOÀI
// =========================================================================
let _cursorDragonLevel = 0;
let _dragonState = null;

function playBeastClickAudio(level) {
    try {
        const AudioCtx = window.AudioContext || window.webkitAudioContext;
        if (!AudioCtx) return;
        const ctx = new AudioCtx();
        const now = ctx.currentTime;

        const compressor = ctx.createDynamicsCompressor();
        compressor.threshold.setValueAtTime(-16, now);
        compressor.ratio.setValueAtTime(8, now);
        const master = ctx.createGain();
        master.gain.setValueAtTime(0.95, now);
        compressor.connect(master);
        master.connect(ctx.destination);

        const beast = getDragonTheme(level).beast;

        if (beast === 'quy') {
            [110, 165, 220, 330].forEach((freq, i) => {
                const osc = ctx.createOscillator(), g = ctx.createGain();
                osc.type = i === 0 ? 'sine' : 'triangle';
                osc.frequency.setValueAtTime(freq, now);
                osc.frequency.exponentialRampToValueAtTime(freq * 0.94, now + 0.95);
                g.gain.setValueAtTime(0.001, now);
                g.gain.linearRampToValueAtTime(0.42 / (i + 1), now + 0.04);
                g.gain.exponentialRampToValueAtTime(0.001, now + 1.15 - i * 0.15);
                osc.connect(g); g.connect(compressor);
                osc.start(now); osc.stop(now + 1.2);
            });
            return;
        }

        if (beast === 'holy') {
            [880, 1174.66, 1318.5, 1760].forEach((freq, i) => {
                const t0 = now + i * 0.055;
                const osc = ctx.createOscillator(), g = ctx.createGain();
                osc.type = 'sine';
                osc.frequency.setValueAtTime(freq, t0);
                osc.frequency.exponentialRampToValueAtTime(freq * 1.03, t0 + 0.38);
                g.gain.setValueAtTime(0.001, t0);
                g.gain.linearRampToValueAtTime(0.24, t0 + 0.02);
                g.gain.exponentialRampToValueAtTime(0.001, t0 + 0.55);
                osc.connect(g); g.connect(compressor);
                osc.start(t0); osc.stop(t0 + 0.58);
            });
            return;
        }

        if (beast === 'lan') {
            const osc = ctx.createOscillator(), g = ctx.createGain(), lp = ctx.createBiquadFilter();
            osc.type = 'sawtooth';
            osc.frequency.setValueAtTime(280, now);
            osc.frequency.exponentialRampToValueAtTime(490, now + 0.14);
            osc.frequency.exponentialRampToValueAtTime(210, now + 0.62);
            lp.type = 'lowpass'; lp.frequency.setValueAtTime(1400, now);
            g.gain.setValueAtTime(0.01, now);
            g.gain.linearRampToValueAtTime(0.42, now + 0.05);
            g.gain.exponentialRampToValueAtTime(0.001, now + 0.66);
            osc.connect(lp); lp.connect(g); g.connect(compressor);
            osc.start(now); osc.stop(now + 0.68);

            const bufSize = Math.floor(ctx.sampleRate * 0.25);
            const buf = ctx.createBuffer(1, bufSize, ctx.sampleRate);
            const d = buf.getChannelData(0);
            for (let i = 0; i < bufSize; i++) d[i] = (Math.random() * 2 - 1) * Math.exp(-i / (ctx.sampleRate * 0.07));
            const noise = ctx.createBufferSource(); noise.buffer = buf;
            const hp = ctx.createBiquadFilter(); hp.type = 'highpass'; hp.frequency.setValueAtTime(1800, now);
            const ng = ctx.createGain(); ng.gain.setValueAtTime(0.48, now); ng.gain.exponentialRampToValueAtTime(0.001, now + 0.24);
            noise.connect(hp); hp.connect(ng); ng.connect(compressor); noise.start(now);
            return;
        }

        if (beast === 'phung') {
            const osc = ctx.createOscillator(), lfo = ctx.createOscillator(), lfoGain = ctx.createGain(), g = ctx.createGain();
            osc.type = 'triangle';
            osc.frequency.setValueAtTime(920, now);
            osc.frequency.exponentialRampToValueAtTime(1680, now + 0.16);
            osc.frequency.exponentialRampToValueAtTime(1320, now + 0.36);
            osc.frequency.exponentialRampToValueAtTime(1880, now + 0.56);
            osc.frequency.exponentialRampToValueAtTime(1150, now + 0.85);
            lfo.frequency.setValueAtTime(22, now); lfoGain.gain.setValueAtTime(45, now);
            lfo.connect(lfoGain); lfoGain.connect(osc.frequency);
            g.gain.setValueAtTime(0.001, now); g.gain.linearRampToValueAtTime(0.4, now + 0.06); g.gain.exponentialRampToValueAtTime(0.001, now + 0.88);
            osc.connect(g); g.connect(compressor);
            osc.start(now); lfo.start(now); osc.stop(now + 0.9); lfo.stop(now + 0.9);

            const bufSize = Math.floor(ctx.sampleRate * 0.45);
            const buf = ctx.createBuffer(1, bufSize, ctx.sampleRate);
            const d = buf.getChannelData(0);
            for (let i = 0; i < bufSize; i++) d[i] = (Math.random() * 2 - 1) * Math.exp(-i / (ctx.sampleRate * 0.16));
            const noise = ctx.createBufferSource(); noise.buffer = buf;
            const bp = ctx.createBiquadFilter(); bp.type = 'bandpass'; bp.frequency.setValueAtTime(900, now);
            const ng = ctx.createGain(); ng.gain.setValueAtTime(0.28, now); ng.gain.exponentialRampToValueAtTime(0.001, now + 0.42);
            noise.connect(bp); bp.connect(ng); ng.connect(compressor); noise.start(now);
            return;
        }

        const shaper = ctx.createWaveShaper();
        const curve = new Float32Array(256);
        for (let i = 0; i < 256; i++) {
            const x = (i * 2) / 256 - 1;
            curve[i] = ((3 + 18) * x * 20 * (Math.PI / 180)) / (Math.PI + 18 * Math.abs(x));
        }
        shaper.curve = curve;

        const osc1 = ctx.createOscillator(), osc2 = ctx.createOscillator();
        osc1.type = 'sawtooth'; osc2.type = 'sawtooth';
        osc1.frequency.setValueAtTime(165, now); osc1.frequency.exponentialRampToValueAtTime(110, now + 0.14); osc1.frequency.exponentialRampToValueAtTime(52, now + 0.78);
        osc2.frequency.setValueAtTime(124, now); osc2.frequency.exponentialRampToValueAtTime(82, now + 0.16); osc2.frequency.exponentialRampToValueAtTime(38, now + 0.78);

        const roarFilter = ctx.createBiquadFilter();
        roarFilter.type = 'lowpass'; roarFilter.frequency.setValueAtTime(950, now); roarFilter.frequency.exponentialRampToValueAtTime(220, now + 0.75); roarFilter.Q.value = 4.2;
        const roarGain = ctx.createGain();
        roarGain.gain.setValueAtTime(0.01, now); roarGain.gain.linearRampToValueAtTime(0.58, now + 0.05); roarGain.gain.exponentialRampToValueAtTime(0.001, now + 0.82);

        osc1.connect(shaper); osc2.connect(shaper); shaper.connect(roarFilter); roarFilter.connect(roarGain); roarGain.connect(compressor);
        osc1.start(now); osc2.start(now); osc1.stop(now + 0.85); osc2.stop(now + 0.85);

        const subOsc = ctx.createOscillator(), subGain = ctx.createGain();
        subOsc.type = 'sine'; subOsc.frequency.setValueAtTime(95, now); subOsc.frequency.exponentialRampToValueAtTime(34, now + 0.65);
        subGain.gain.setValueAtTime(0.65, now); subGain.gain.exponentialRampToValueAtTime(0.001, now + 0.72);
        subOsc.connect(subGain); subGain.connect(compressor); subOsc.start(now); subOsc.stop(now + 0.75);
    } catch (e) {}
}

function triggerBeastAction(clickX, clickY) {
    if (!_dragonState || !_dragonState.active) return;
    const now = performance.now();
    if (now - _dragonState.lastActionTime < 650) return;

    _dragonState.lastActionTime = now;
    _dragonState.actUntil = now + 560;
    playBeastClickAudio(_dragonState.level);

    const theme = _dragonState.theme;
    const head = _dragonState.segments[0];
    const next = _dragonState.segments[1] || head;
    const angle = Math.atan2(head.y - next.y, head.x - next.x);
    const ox = clickX ?? head.x;
    const oy = clickY ?? head.y;

    _dragonState.waves.push({ x: ox, y: oy, r: 8, maxR: 72, life: 1, type: theme.beast, color: theme.light });
    if (theme.beast === 'lan') {
        _dragonState.bolts.push({ x1: head.x, y1: head.y, x2: ox, y2: oy, life: 1 });
    }

    const count = theme.beast === 'holy' ? 16 : 14;
    for (let i = 0; i < count; i++) {
        const a = theme.beast === 'long'
            ? angle + (Math.random() - 0.5) * 0.9
            : (Math.PI * 2 * i) / count + (Math.random() - 0.5) * 0.4;
        const speed = 1.8 + Math.random() * 3.4;
        _dragonState.sparks.push({
            x: theme.beast === 'long' ? head.x + Math.cos(angle) * 16 : ox,
            y: theme.beast === 'long' ? head.y + Math.sin(angle) * 16 : oy,
            vx: Math.cos(a) * speed, vy: Math.sin(a) * speed,
            life: 1, size: 2.5 + Math.random() * 3, rot: Math.random() * Math.PI * 2, kind: theme.beast
        });
    }
}

function initCursorDragon(level) {
    _cursorDragonLevel = level;
    if (level < 4 || window.innerWidth < 768) return;
    if (localStorage.getItem('bookstore_dragon_disabled') === '1') return;
    if (document.getElementById('cursorDragonCanvas')) return;

    const canvas = document.createElement('canvas');
    canvas.id = 'cursorDragonCanvas';
    canvas.style.cssText = 'position:fixed;inset:0;width:100vw;height:100vh;pointer-events:none;z-index:9998;';
    document.body.appendChild(canvas);

    const ctx = canvas.getContext('2d');
    const resize = () => { canvas.width = window.innerWidth; canvas.height = window.innerHeight; };
    resize();
    window.addEventListener('resize', resize);

    const theme = getDragonTheme(level);
    const numSegments = 32;
    const segDist = 7.4;
    const segments = Array.from({ length: numSegments }, () => ({ x: -100, y: -100 }));
    const sparks = [], waves = [], bolts = [];
    const mouse = { x: window.innerWidth / 2, y: window.innerHeight / 2 };

    _dragonState = { active: false, level, theme, segments, sparks, waves, bolts, actUntil: 0, lastActionTime: 0 };

    const onMouseMove = (e) => {
        if (!document.getElementById('cursorDragonCanvas')) {
            window.removeEventListener('mousemove', onMouseMove);
            window.removeEventListener('resize', resize);
            return;
        }
        mouse.x = e.clientX;
        mouse.y = e.clientY;
        if (!_dragonState.active) {
            _dragonState.active = true;
            segments.forEach(s => { s.x = mouse.x; s.y = mouse.y; });
        }
    };
    window.addEventListener('mousemove', onMouseMove);

    function animate(now) {
        if (!document.getElementById('cursorDragonCanvas')) { _dragonState = null; return; }
        ctx.clearRect(0, 0, canvas.width, canvas.height);

        if (_dragonState.active) {
            const isActing = now < _dragonState.actUntil;
            const shakeX = isActing && (theme.beast === 'long' || theme.beast === 'lan') ? (Math.random() - 0.5) * 4 : 0;
            const shakeY = isActing && (theme.beast === 'long' || theme.beast === 'lan') ? (Math.random() - 0.5) * 4 : 0;

            const orbitX = mouse.x + Math.cos(now * 0.0032) * 44 + shakeX;
            const orbitY = mouse.y + Math.sin(now * 0.0064) * 28 + shakeY;
            segments[0].x += (orbitX - segments[0].x) * 0.13;
            segments[0].y += (orbitY - segments[0].y) * 0.13;

            for (let i = 1; i < numSegments; i++) {
                const prev = segments[i - 1], curr = segments[i];
                const dx = prev.x - curr.x, dy = prev.y - curr.y, dist = Math.hypot(dx, dy) || 1;
                curr.x = prev.x - (dx / dist) * segDist;
                curr.y = prev.y - (dy / dist) * segDist;
            }

            if (Math.random() < 0.5) {
                const tail = segments[Math.floor(Math.random() * 10) + 4];
                sparks.push({
                    x: tail.x + (Math.random() - 0.5) * 10, y: tail.y + (Math.random() - 0.5) * 10,
                    vx: (Math.random() - 0.5) * 0.8, vy: (Math.random() - 0.5) * 0.8 - 0.35,
                    life: 1, size: Math.random() * 2.2 + 0.9, rot: Math.random() * Math.PI, kind: 'dot'
                });
            }

            ctx.save();
            ctx.globalCompositeOperation = 'lighter';

            for (let i = bolts.length - 1; i >= 0; i--) {
                const b = bolts[i];
                b.life -= 0.08;
                if (b.life <= 0) { bolts.splice(i, 1); continue; }
                ctx.globalAlpha = b.life;
                ctx.shadowColor = '#38bdf8';
                ctx.shadowBlur = 14;
                drawLightningBolt(ctx, b.x1, b.y1, b.x2, b.y2, 26, '#e0f2fe', 2.2 * b.life);
            }

            for (let i = waves.length - 1; i >= 0; i--) {
                const w = waves[i];
                w.r += 2.6; w.life -= 0.04;
                if (w.life <= 0) { waves.splice(i, 1); continue; }
                ctx.save();
                ctx.globalAlpha = w.life * 0.85;
                ctx.strokeStyle = w.color;
                ctx.lineWidth = 2.4 * w.life;
                ctx.beginPath();
                if (w.type === 'quy') {
                    for (let k = 0; k < 8; k++) {
                        const a = (k * Math.PI) / 4 + now * 0.002;
                        if (k === 0) ctx.moveTo(w.x + Math.cos(a) * w.r, w.y + Math.sin(a) * w.r);
                        else ctx.lineTo(w.x + Math.cos(a) * w.r, w.y + Math.sin(a) * w.r);
                    }
                    ctx.closePath();
                } else {
                    ctx.arc(w.x, w.y, w.r, 0, Math.PI * 2);
                }
                ctx.stroke();
                ctx.restore();
            }

            for (let i = sparks.length - 1; i >= 0; i--) {
                const s = sparks[i];
                s.x += s.vx; s.y += s.vy; s.rot += 0.08; s.life -= 0.03;
                if (s.life <= 0) { sparks.splice(i, 1); continue; }
                ctx.save();
                ctx.translate(s.x, s.y);
                ctx.rotate(s.rot);
                ctx.globalAlpha = Math.max(0, s.life * 0.9);
                if (s.kind === 'holy') {
                    ctx.fillStyle = '#fbcfe8';
                    ctx.beginPath(); ctx.ellipse(0, 0, s.size * 1.3, s.size * 0.65, 0, 0, Math.PI * 2); ctx.fill();
                } else if (s.kind === 'phung') {
                    ctx.fillStyle = '#fde047';
                    ctx.beginPath(); ctx.moveTo(s.size * 1.8, 0); ctx.lineTo(-s.size, -s.size * 0.5); ctx.lineTo(-s.size, s.size * 0.5); ctx.closePath(); ctx.fill();
                } else {
                    ctx.beginPath(); ctx.arc(0, 0, Math.max(0.2, s.size * s.life), 0, Math.PI * 2); ctx.fillStyle = theme.glow; ctx.fill();
                }
                ctx.restore();
            }
            ctx.restore();

            const beastScale = isActing ? 0.92 : 0.80;
            drawSpiritBeast(ctx, level, segments, theme, beastScale, now, isActing);
        }
        requestAnimationFrame(animate);
    }
    requestAnimationFrame(animate);
}

function toggleCursorDragon() {
    const isDisabled = localStorage.getItem('bookstore_dragon_disabled') === '1';
    if (isDisabled) {
        localStorage.removeItem('bookstore_dragon_disabled');
        initCursorDragon(_cursorDragonLevel || 8);
    } else {
        localStorage.setItem('bookstore_dragon_disabled', '1');
        const canvas = document.getElementById('cursorDragonCanvas');
        if (canvas) canvas.remove();
        _dragonState = null;
    }
    updateDragonToggleLabel();
}

function updateDragonToggleLabel() {
    const isDisabled = localStorage.getItem('bookstore_dragon_disabled') === '1';
    const beastName = getDragonTheme(_cursorDragonLevel || 8).label;
    const label = document.getElementById('dragonToggleText');
    if (label) label.textContent = isDisabled ? `Bật ${beastName}` : `Tắt ${beastName}`;
    const dockBtn = document.getElementById('dragonDockToggleBtn');
    if (dockBtn) {
        dockBtn.classList.toggle('dragon-off', isDisabled);
        dockBtn.title = isDisabled ? `Bật ${beastName}` : `Tắt ${beastName}`;
    }
}

function resolveRealmLevel(levelOrName) {
    if (typeof levelOrName === 'number' && !isNaN(levelOrName)) return levelOrName;
    if (levelOrName !== undefined && levelOrName !== null && !isNaN(parseInt(levelOrName, 10))) {
        return parseInt(levelOrName, 10);
    }
    const s = String(levelOrName || '').toLowerCase();
    if (s.includes('độ kiếp') || s.includes('phi thăng')) return 8;
    if (s.includes('đại thừa')) return 7;
    if (s.includes('luyện hư')) return 6;
    if (s.includes('hóa thần')) return 5;
    if (s.includes('nguyên anh')) return 4;
    if (s.includes('kim đan')) return 3;
    if (s.includes('trúc cơ')) return 2;
    if (s.includes('luyện khí')) return 1;
    return 0;
}

// =========================================================================
// 8. MODAL THÔNG BÁO ĐỘT PHÁ CẢNH GIỚI
// =========================================================================
function showBreakthroughModal(realmName, realmTitle, perks, customSubtitle, level) {
    if (document.getElementById('btOverlay')) return;
    const renderModal = () => {
        if (document.getElementById('btOverlay')) return;
        const overlay = document.createElement('dialog');
        overlay.id = 'btOverlay';
        overlay.setAttribute('aria-labelledby', 'breakthrough-heading');
        overlay.className = 'breakthrough-overlay';
        overlay.innerHTML = `
            <div class="breakthrough-ring"></div>
            <div class="breakthrough-card">
                <div id="breakthrough-heading" class="breakthrough-heading">
                    <i class="bi bi-stars me-1" aria-hidden="true"></i>
                    <span></span>
                    <i class="bi bi-stars ms-1" aria-hidden="true"></i>
                </div>
                <div class="breakthrough-realm my-2"></div>
                <div class="mb-3"><span class="realm-title-tag"></span></div>
                <p class="small text-light opacity-75 mb-4"></p>
                <button type="button" class="btn btn-warning btn-sm fw-semibold px-4">Lĩnh Ngộ</button>
            </div>
        `;
        overlay.querySelector('#breakthrough-heading span').textContent = customSubtitle || 'Đột Phá Cảnh Giới Thành Công';
        overlay.querySelector('.breakthrough-realm').textContent = realmName;
        overlay.querySelector('.realm-title-tag').textContent = 'Danh hiệu: 「' + realmTitle + '」';
        overlay.querySelector('p').textContent = perks || '';
        overlay.querySelector('button').addEventListener('click', () => overlay.close());
        overlay.addEventListener('click', event => { if (event.target === overlay) overlay.close(); });
        overlay.addEventListener('close', () => overlay.remove(), { once: true });
        document.body.appendChild(overlay);
        overlay.showModal();
    };
    playDragonBreakthrough(resolveRealmLevel(level !== undefined ? level : realmName), renderModal);
}

// =========================================================================
// 9. TỰ ĐỘNG KÍCH HOẠT KHI TẢI TRANG
// =========================================================================
document.addEventListener('DOMContentLoaded', function () {
    const adminTrigger = document.getElementById('admin-levelup-trigger');
    const reducedMotion = window.matchMedia('(prefers-reduced-motion: reduce)').matches;
    if (adminTrigger) {
        const { viewerId, viewerLevel, name, title, perks, targetUser, level } = adminTrigger.dataset;
        if (viewerId && viewerLevel != null && viewerLevel !== '') {
            try {
                localStorage.setItem('bookstore_realm_level_' + viewerId, viewerLevel);
            } catch {
                // Thông báo cập nhật vẫn hiển thị khi trình duyệt chặn lưu.
            }
        }
        if (!reducedMotion && typeof HTMLDialogElement !== 'undefined') {
            showBreakthroughModal(name, title, perks, 'Đã cập nhật cảnh giới cho ' + targetUser, level);
        }
        return;
    }

    const tracker = document.getElementById('realm-tracker');
    const currentUserId = tracker ? (tracker.dataset.userId || 'guest') : 'guest';
    const currentLevel = tracker ? parseInt(tracker.dataset.level, 10) : 0;
    if (reducedMotion) return;
    const catalog = document.body.hasAttribute('data-book-catalog');

    if (typeof HTMLDialogElement !== 'undefined' && document.body.hasAttribute('data-realm-intro')) {
        playXuyenKhongIntro(false, currentUserId);
    }

    if (tracker && Number.isFinite(currentLevel)) {
        try {
            initCursorDragon(currentLevel);
            if (tracker.dataset.userId) {
                const key = 'bookstore_realm_level_' + tracker.dataset.userId;
                const saved = localStorage.getItem(key);
                if (saved !== null && currentLevel !== parseInt(saved, 10) && typeof HTMLDialogElement !== 'undefined') {
                    const subtitle = currentLevel > parseInt(saved, 10) ? 'Đột Phá Cảnh Giới Thành Công' : 'Cảnh Giới Đã Được Điều Chỉnh';
                    const show = () => showBreakthroughModal(tracker.dataset.name, tracker.dataset.title, tracker.dataset.perks, subtitle, currentLevel);
                    const intro = document.getElementById('xuyenKhongOverlay');
                    if (intro) intro.addEventListener('close', show, { once: true });
                    else show();
                }
                localStorage.setItem(key, String(currentLevel));
            }
        } catch {
            // Hiệu ứng theo tài khoản cần quyền dùng bộ nhớ cục bộ.
        }
    }

    // Cụm nút góc phải: Bật/Tắt Linh Thú + Ngự Kiếm Về Đỉnh
    const dock = document.createElement('div');
    dock.className = 'xian-floating-dock';

    if (currentLevel >= 4 && window.innerWidth >= 768) {
        const dragonBtn = document.createElement('button');
        dragonBtn.type = 'button';
        dragonBtn.id = 'dragonDockToggleBtn';
        dragonBtn.className = 'xian-dock-btn';
        dragonBtn.title = 'Tắt Linh Thú Hộ Mệnh';
        dragonBtn.innerHTML = '<i class="bi bi-fire fs-5"></i>';
        dragonBtn.addEventListener('click', (e) => { e.stopPropagation(); toggleCursorDragon(); });
        dock.appendChild(dragonBtn);
    }

    const topBtn = document.createElement('button');
    topBtn.type = 'button';
    topBtn.className = 'xian-dock-btn sword-top-btn';
    topBtn.title = 'Ngự Kiếm Về Đỉnh';
    topBtn.innerHTML = `
        <svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
            <path d="M12 2L15 8L13.5 16H10.5L9 8L12 2Z" fill="rgba(245,217,142,0.22)"/>
            <path d="M7 16H17"/>
            <path d="M12 16V22"/>
            <circle cx="12" cy="22" r="1.2" fill="currentColor"/>
        </svg>
    `;
    topBtn.addEventListener('click', (e) => {
        e.stopPropagation();
        topBtn.classList.add('launching');
        window.scrollTo({ top: 0, behavior: 'smooth' });
        setTimeout(() => topBtn.classList.remove('launching'), 500);
    });
    dock.appendChild(topBtn);
    document.body.appendChild(dock);

    if (document.getElementById('dragonDockToggleBtn')) {
        try {
            updateDragonToggleLabel();
        } catch {
            document.getElementById('dragonDockToggleBtn').remove();
        }
    }

    const checkScrollBtn = () => {
        const scrollY = window.scrollY || document.documentElement.scrollTop;
        topBtn.classList.toggle('show', scrollY > 120);
    };
    window.addEventListener('scroll', checkScrollBtn, { passive: true });
    checkScrollBtn();

    if (catalog) {
        const cards = document.querySelectorAll('.card');
        if ('IntersectionObserver' in window && cards.length > 0) {
            const observer = new IntersectionObserver((entries, obs) => {
                entries.forEach((entry) => {
                    if (entry.isIntersecting) { entry.target.classList.add('is-visible'); obs.unobserve(entry.target); }
                });
            }, { threshold: 0.05 });
            cards.forEach((card, idx) => {
                card.classList.add('realm-reveal');
                card.style.transitionDelay = Math.min((idx % 4) * 55, 165) + 'ms';
                observer.observe(card);
            });
        }
    }

    if (catalog && window.matchMedia('(pointer: fine)').matches) {
        document.querySelectorAll('.card').forEach((card) => {
            if (!card.querySelector('.book-img-wrapper')) return;
            card.addEventListener('mousemove', function (e) {
                const rect = card.getBoundingClientRect();
                const x = (e.clientX - rect.left) / rect.width - 0.5;
                const y = (e.clientY - rect.top) / rect.height - 0.5;
                card.style.transition = 'transform 0.12s ease-out, border-color 0.25s ease, box-shadow 0.25s ease';
                card.style.transform = `perspective(750px) rotateX(${(-y * 8).toFixed(2)}deg) rotateY(${(x * 8).toFixed(2)}deg) translateY(-4px)`;
            });
            card.addEventListener('mouseleave', function () {
                card.style.transition = 'transform 0.35s ease, border-color 0.25s ease, box-shadow 0.25s ease';
                card.style.transform = '';
            });
        });
    }
});

// =========================================================================
// 10. CLICK CHUỘT: GỢN SÓNG LINH KHÍ + KỸ NĂNG LINH THÚ
// =========================================================================
document.addEventListener('click', function (e) {
    if (!document.body.hasAttribute('data-book-catalog') || window.matchMedia('(prefers-reduced-motion: reduce)').matches
        || e.target.closest('dialog, .xian-floating-dock')) return;

    const ring = document.createElement('span');
    ring.className = 'spirit-click-ring';
    ring.style.left = e.clientX + 'px';
    ring.style.top = e.clientY + 'px';
    document.body.appendChild(ring);
    setTimeout(() => ring.remove(), 560);

    for (let i = 0; i < 4; i++) {
        const dot = document.createElement('span');
        dot.className = 'spirit-click-dot';
        const angle = (Math.PI / 2) * i + (Math.random() - 0.5) * 0.6;
        const dist = 16 + Math.random() * 14;
        dot.style.left = e.clientX + 'px';
        dot.style.top = e.clientY + 'px';
        dot.style.setProperty('--dx', (Math.cos(angle) * dist).toFixed(1) + 'px');
        dot.style.setProperty('--dy', (Math.sin(angle) * dist).toFixed(1) + 'px');
        document.body.appendChild(dot);
        setTimeout(() => dot.remove(), 520);
    }

    if (_dragonState && _dragonState.active) {
        triggerBeastAction(e.clientX, e.clientY);
    }
});

// =========================================================================
// 11. SÁCH BAY VÀO KỆ SÁCH (FLY-TO-CART)
// =========================================================================
document.addEventListener('submit', function (e) {
    const form = e.target;
    if (!form || !form.matches || !form.matches('form[action*="/cart/add"]')) return;
    if (form.dataset.flying === 'ready') {
        form.dataset.flying = 'submitted';
        return;
    }
    if (form.dataset.flying) {
        e.preventDefault();
        return;
    }
    if (e.defaultPrevented || window.matchMedia('(prefers-reduced-motion: reduce)').matches) return;

    const cartBtn = document.querySelector('a[href*="/shop/cart"], a[href*="/cart"]');
    if (!cartBtn) return;

    const card = form.closest('.card') || form.closest('.row') || document;
    const img = card.querySelector('.book-img-wrapper img') || card.querySelector('img');
    if (!img || !img.complete || !img.naturalWidth) return;

    const submitter = e.submitter;
    e.preventDefault();
    form.dataset.flying = '1';

    const imgRect = img.getBoundingClientRect();
    const rawCartRect = cartBtn.getBoundingClientRect();
    const cartTarget = rawCartRect.width > 0
        ? { x: rawCartRect.left + rawCartRect.width / 2 - 14, y: rawCartRect.top + rawCartRect.height / 2 - 18 }
        : { x: window.innerWidth - 60, y: 24 };

    const clone = document.createElement('img');
    clone.src = img.currentSrc || img.src;
    clone.className = 'flying-book-clone';
    clone.style.left = imgRect.left + 'px';
    clone.style.top = imgRect.top + 'px';
    clone.style.width = Math.max(40, imgRect.width) + 'px';
    clone.style.height = Math.max(52, imgRect.height) + 'px';
    clone.style.opacity = '0.96';
    clone.style.transform = 'scale(1.05)';
    document.body.appendChild(clone);

    void clone.offsetWidth;

    requestAnimationFrame(() => {
        clone.style.left = cartTarget.x + 'px';
        clone.style.top = cartTarget.y + 'px';
        clone.style.width = '28px';
        clone.style.height = '36px';
        clone.style.opacity = '0.18';
        clone.style.transform = 'rotate(20deg) scale(0.7)';
    });

    setTimeout(() => {
        clone.remove();
        cartBtn.classList.remove('cart-btn-bounce');
        void cartBtn.offsetWidth;
        cartBtn.classList.add('cart-btn-bounce');
        form.dataset.flying = 'ready';
        form.requestSubmit(submitter || undefined);
        if (form.dataset.flying === 'ready') delete form.dataset.flying;
    }, 620);
});

window.addEventListener('pageshow', event => {
    if (!event.persisted) return;
    document.querySelectorAll('form[data-flying]').forEach(form => delete form.dataset.flying);
});

// =========================================================================
// 12. CHUYỂN NỀN SÁNG/TỐI NHẬT NGUYỆT LUÂN CHUYỂN
// =========================================================================
function toggleThemeWithRipple(e, applyTheme) {
    if (!document.startViewTransition) { applyTheme(); return; }

    const x = e && e.clientX ? e.clientX : window.innerWidth - 60;
    const y = e && e.clientY ? e.clientY : 30;
    const maxRadius = Math.hypot(Math.max(x, window.innerWidth - x), Math.max(y, window.innerHeight - y));

    const transition = document.startViewTransition(applyTheme);
    transition.ready.then(() => {
        document.documentElement.animate(
            { clipPath: [`circle(0px at ${x}px ${y}px)`, `circle(${maxRadius}px at ${x}px ${y}px)`] },
            { duration: 520, easing: 'cubic-bezier(0.22, 1, 0.36, 1)', pseudoElement: '::view-transition-new(root)' }
        );
    }).catch(() => {});
}
