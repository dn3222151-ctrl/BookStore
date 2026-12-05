const assert = require('node:assert/strict');
const { spawn } = require('node:child_process');
const { readFile } = require('node:fs/promises');
const path = require('node:path');

const [chrome, temp, port, bookId, username, relatedId] = process.argv.slice(2);
const base = 'http://127.0.0.1:' + port;
const profile = path.join(temp, 'profile');
const browser = spawn(chrome, ['--headless', '--window-size=1280,900', '--no-first-run', '--disable-background-networking',
    '--remote-debugging-port=0', '--user-data-dir=' + profile, 'about:blank'], { stdio: 'ignore' });
let socket;
let seq = 0;
const pending = new Map();

async function until(check, description) {
    for (let i = 0; i < 75; i++) {
        try {
            if (await check()) return;
        } catch (error) {
            if (!/execution context|Cannot find context|Inspected target navigated/i.test(error.message)) throw error;
        }
        await new Promise(resolve => setTimeout(resolve, 100));
    }
    throw new Error('Timed out waiting for ' + description);
}

function cdp(method, params = {}) {
    return new Promise((resolve, reject) => {
        const id = ++seq;
        pending.set(id, { resolve, reject });
        socket.send(JSON.stringify({ id, method, params }));
    });
}

async function evaluate(expression) {
    const result = await cdp('Runtime.evaluate', { expression, returnByValue: true });
    if (result.exceptionDetails) throw new Error('Browser script failed: ' + result.result.description);
    return result.result.value;
}

function click(selector) {
    return evaluate('document.querySelector(' + JSON.stringify(selector) + ').click()');
}

function fill(fields) {
    return evaluate('Object.entries(' + JSON.stringify(fields)
        + ').forEach(([name, value]) => document.querySelector("[name=" + name + "]").value = value)');
}

async function page(route, selector) {
    await until(() => evaluate('location.pathname.startsWith(' + JSON.stringify(route)
        + ') && !!document.querySelector(' + JSON.stringify(selector) + ')'),
    route + ' ' + selector);
}

async function test() {
    let debugPort;
    await until(async () => {
        try {
            debugPort = (await readFile(path.join(profile, 'DevToolsActivePort'), 'utf8')).split(/\r?\n/)[0];
            return Boolean(debugPort);
        } catch {
            return false;
        }
    }, 'Chrome DevTools');
    const tabs = await (await fetch('http://127.0.0.1:' + debugPort + '/json/list')).json();
    socket = new WebSocket(tabs.find(tab => tab.type === 'page').webSocketDebuggerUrl);
    socket.addEventListener('message', ({ data }) => {
        const { id, result, error } = JSON.parse(data);
        if (!pending.has(id)) return;
        const { resolve, reject } = pending.get(id);
        pending.delete(id);
        if (error) reject(new Error(error.message));
        else resolve(result);
    });
    await new Promise((resolve, reject) => {
        socket.addEventListener('open', resolve, { once: true });
        socket.addEventListener('error', reject, { once: true });
    });
    await cdp('Network.enable');
    await cdp('Network.setBlockedURLs', { urls: ['https://*', 'http://cdn.*'] });
    if (relatedId) {
        await testCatalogDiscount();
        return;
    }
    await cdp('Page.navigate', { url: base + '/shop/book/' + bookId });
    await page('/shop/book/', '#book-quantity');
    await evaluate('const quantity = document.querySelector("#book-quantity");'
        + 'quantity.value = 4; quantity.form.requestSubmit();');
    await page('/shop/cart', '[data-cart-checkout]');
    await click('[data-cart-checkout]');
    await page('/login', '#username');
    assert.match(await evaluate('document.body.innerText'), /Vui lòng đăng nhập để tiếp tục thanh toán/);
    await cdp('Page.navigate', { url: base + '/register' });
    await page('/register', 'input[name=confirmPassword]');
    const password = 'temporary_qa_password';
    await fill({ username, fullName: 'Khách Kiểm Thử', email: username + '@example.test', password, confirmPassword: password });
    await click('form button[type=submit]');
    await page('/login', '#username');
    assert.equal(await evaluate('location.search'), '?registered=true');
    await fill({ username, password: 'wrong_password' });
    await click('form button[type=submit]');
    await until(() => evaluate('document.body?.innerText.includes("Mật khẩu không chính xác")'), 'failed login message');
    await fill({ username, password });
    await click('form button[type=submit]');
    await page('/shop/checkout', '#checkoutForm');
    assert.match(await evaluate('document.body.innerText'), /980[.,]000/);
    await fill({ fullName: 'Khách Kiểm Thử', phone: '0912345678', address: 'Địa chỉ kiểm thử' });
    await click('button[form=checkoutForm]');
    await page('/shop/order-success/', 'a[href$="/shop/my-orders"]');
    const orderId = (await evaluate('location.pathname')).split('/').pop();
    await click('a[href$="/shop/my-orders"]');
    const trigger = '[data-order-id="' + orderId + '"]';
    await page('/shop/my-orders', trigger);
    await until(() => evaluate('!!window.bootstrap && typeof cancellationSubmitting === "boolean"'),
        'modal script');
    await evaluate('document.querySelector("#cancelOrderModal").addEventListener("shown.bs.modal",'
        + ' event => event.target.dataset.ready = "yes");'
        + 'document.querySelector("#cancelOrderModal").addEventListener("hidden.bs.modal",'
        + ' event => delete event.target.dataset.ready);');
    await click(trigger);
    await until(() => evaluate('!!document.querySelector("#cancelOrderModal[data-ready=yes]")'), 'light confirmation modal');
    assert.equal(await evaluate('document.querySelector("#cancelOrderNumber").textContent'), '#' + orderId);
    const light = await evaluate('getComputedStyle(document.querySelector("#cancelOrderForm")).backgroundColor');
    await click('#cancelOrderModal [data-bs-dismiss=modal]');
    await until(() => evaluate('!document.querySelector("#cancelOrderModal[data-ready=yes]")'), 'modal closes');
    await click('[data-theme-toggle]');
    await click(trigger);
    await until(() => evaluate('!!document.querySelector("#cancelOrderModal[data-ready=yes]")'), 'dark confirmation modal');
    assert.equal(await evaluate('document.documentElement.dataset.bsTheme'), 'dark');
    assert.notEqual(await evaluate('getComputedStyle(document.querySelector("#cancelOrderForm")).backgroundColor'), light);
    assert.equal(await evaluate('const button = document.querySelector("#confirmCancelOrder"); button.click(); button.disabled;'), true);
    await page('/shop/my-orders', '[role=status]');
    assert.match(await evaluate('document.querySelector("[role=status]").textContent'), /Đã hủy đơn hàng/);
    assert.equal(await evaluate('!!document.querySelector(' + JSON.stringify(trigger) + ')'), false);
    assert.match(await evaluate('document.body.innerText'), /Đã hủy/);
    await click('a[href$="/shop/orders/' + orderId + '"]');
    await page('/shop/orders/' + orderId, '.order-items');
    assert.equal(await evaluate('!!document.querySelector("#orderStatus")'), false);
    assert.match(await evaluate('document.body.innerText'), /980[.,]000/);
    console.log('Chrome E2E: register, failed login, checkout, light/dark modal, cancel, historical detail verified');
}

async function testCatalogDiscount() {
    await cdp('Page.navigate', { url: base + '/login' });
    await page('/login', '#username');
    await fill({ username, password: 'temporary_qa_password' });
    await click('form button[type=submit]');
    const cardSelector = '.card:has(a[href="/shop/book/' + bookId + '"])';
    const card = 'document.querySelector(' + JSON.stringify(cardSelector) + ')';
    await page('/shop', cardSelector + ' [data-offer-price]');
    assert.equal(await evaluate(card + '.querySelector("[data-original-price]").textContent'), '245.000 đ');
    assert.equal(await evaluate(card + '.querySelector("[data-offer-price]").textContent'), '183.750 đ');
    assert.equal(await evaluate(card + '.querySelector("[data-offer-percent]").textContent'), '−25%');
    assert.match(await evaluate('document.body.textContent'), /ước tính cho một cuốn/);
    await until(() => evaluate('!!document.querySelector("#xuyenKhongOverlay[open]")'), 'shop intro');
    await click('#xkSkipBtn');
    await until(() => evaluate('!document.querySelector("#xuyenKhongOverlay")'), 'intro dismissed');
    await until(() => evaluate('!!document.querySelector("#cursorDragonCanvas")'), 'guardian canvas');
    await click('#dragonDockToggleBtn');
    assert.equal(await evaluate('!!document.querySelector("#cursorDragonCanvas")'), false);
    await click('#dragonDockToggleBtn');
    assert.equal(await evaluate('!!document.querySelector("#cursorDragonCanvas")'), true);

    await evaluate('showBreakthroughModal("Kim Đan", "Kiểm thử", "Ưu đãi", "Kiểm tra đột phá", 3)');
    await until(() => evaluate('!!document.querySelector("#btOverlay[open]")'), 'breakthrough dialog');
    assert.match(await evaluate('document.querySelector("#breakthrough-heading").textContent'), /Kiểm tra đột phá/);
    await cdp('Input.dispatchKeyEvent', { type: 'keyDown', key: 'Escape', code: 'Escape', windowsVirtualKeyCode: 27 });
    await cdp('Input.dispatchKeyEvent', { type: 'keyUp', key: 'Escape', code: 'Escape', windowsVirtualKeyCode: 27 });
    await until(() => evaluate('!document.querySelector("#btOverlay")'), 'breakthrough dismissed with Escape');

    await cdp('Emulation.setEmulatedMedia', { features: [{ name: 'prefers-reduced-motion', value: 'reduce' }] });
    await evaluate('sessionStorage.clear()');
    await cdp('Page.navigate', { url: base + '/shop?categoryId=0' });
    await page('/shop', '[data-offer-price]');
    await until(() => evaluate('location.search === "?categoryId=0" && document.readyState === "complete"'), 'reduced motion reload');
    assert.equal(await evaluate('!!document.querySelector("#xuyenKhongOverlay, #cursorDragonCanvas")'), false);
    await click('[data-theme-toggle]');
    assert.equal(await evaluate('document.documentElement.dataset.bsTheme'), 'dark');
    assert.equal(await evaluate(card + '.querySelector("[data-offer-price]").textContent'), '183.750 đ');
    await cdp('Page.navigate', { url: base + '/shop/book/' + bookId });
    await page('/shop/book/', '.detail-price-panel [data-offer-price]');
    assert.equal(await evaluate('document.querySelector(".detail-price-panel [data-offer-price]").textContent'), '183.750 đ');
    assert.equal(await evaluate('document.querySelector(".detail-price-panel [data-original-price]").textContent'), '245.000 đ');
    const relatedSelector = '.card:has(a[href="/shop/book/' + relatedId + '"])';
    const related = 'document.querySelector(' + JSON.stringify(relatedSelector) + ')';
    await page('/shop/book/', relatedSelector + ' [data-offer-price]');
    assert.equal(await evaluate(related + '.querySelector("[data-offer-price]").textContent'), '7,20 đ');
    assert.equal(await evaluate(related + '.querySelector("[data-original-price]").textContent'), '9,20 đ');

    await evaluate('document.querySelector("#book-quantity").form.requestSubmit()');
    await page('/shop/cart', '[data-cart-total]');
    await expectCartTotal('183.750 đ');
    await click('[data-cart-step="1"]');
    await expectCartTotal('367.500 đ');
    await click('[data-cart-step="-1"]');
    await expectCartTotal('183.750 đ');
    assert.equal(await evaluate('document.querySelector("[data-unit-price]").textContent'), '245.000 đ');
    assert.equal(await evaluate('document.querySelectorAll("[data-cart-total]").length'), 1);

    // Let the server update the session before simulating a lost response.
    await evaluate('const originalFetch = window.fetch; window.fetch = async (...args) => {'
        + 'await originalFetch(...args); throw new TypeError("Simulated lost cart response"); };');
    await click('[data-cart-step="1"]');
    await until(() => evaluate('!document.querySelector("[data-cart-reload]").hidden'), 'cart recovery link');
    assert.equal(await evaluate('document.querySelector("[data-cart-checkout]").disabled'), true);
    await click('[data-cart-reload]');
    await expectCartTotal('367.500 đ');
    await click('[data-cart-step="-1"]');
    await expectCartTotal('183.750 đ');
    await click('[data-cart-checkout]');
    await page('/shop/checkout', '#checkoutForm');
    assert.match(await evaluate('document.body.innerText'), /183\.750/);
    await fill({ fullName: 'Khách Kiểm Thử', phone: '0912345678', address: 'Địa chỉ kiểm thử' });
    await click('button[form=checkoutForm]');
    await page('/shop/order-success/', 'a[href$="/shop/my-orders"]');
    assert.match(await evaluate('document.body.innerText'), /183\.750/);
    console.log('Chrome pricing E2E: catalog, decimal related title, AJAX loss and recovery, exact checkout, theme, intro, realm modal, guardian and reduced motion verified');
}

async function expectCartTotal(amount) {
    await until(() => evaluate('document.querySelector("[data-cart-total]")?.textContent === ' + JSON.stringify(amount)
        + ' && !document.querySelector("[data-cart-checkout]").disabled'), 'cart total ' + amount);
}

test().catch(async error => {
    console.error(error);
    if (socket?.readyState === WebSocket.OPEN) {
        console.error(await evaluate('location.pathname + " " + document.readyState + " " + document.body.innerText.slice(0, 350)').catch(() => ''));
    }
    process.exitCode = 1;
}).finally(async () => {
    if (socket?.readyState === WebSocket.OPEN) await cdp('Browser.close').catch(() => {});
    socket?.close();
    browser.kill();
});
