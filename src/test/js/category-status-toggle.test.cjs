const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const script = fs.readFileSync(
    path.resolve(__dirname, '../../main/resources/static/js/category-status-toggle.js'),
    'utf8'
);

function createPage(fetch, view = 'tree') {
    let clickHandler;
    const announcement = { textContent: '' };
    const warningClasses = new Set(['hidden']);
    const warningAttributes = {};
    const warning = {
        classList: {
            toggle(name, force) {
                if (force) warningClasses.add(name);
                else warningClasses.delete(name);
            },
            contains: name => warningClasses.has(name)
        },
        setAttribute: (name, value) => { warningAttributes[name] = value; }
    };
    const label = { textContent: 'Còn hoạt động' };
    const dot = { className: 'pulse-dot bg-emerald-500' };
    const attributes = { 'aria-pressed': 'true' };
    const classes = new Set(['status-badge-toggle', 'status-badge-active']);
    const button = {
        disabled: false,
        dataset: { categoryId: '27', categoryName: 'Áo Polo', statusUrl: '/admin/danh-muc/api/trang-thai' },
        classList: {
            toggle(name, force) {
                if (force) classes.add(name);
                else classes.delete(name);
            },
            contains: name => classes.has(name)
        },
        setAttribute: (name, value) => { attributes[name] = value; },
        removeAttribute: name => { delete attributes[name]; },
        querySelector: selector => selector === '[data-status-label]' ? label : dot,
        getAttribute: name => attributes[name],
        title: ''
    };
    const categories = [
        { dataset: { categoryId: '27', categoryParentId: '', categoryActive: 'true' } },
        { dataset: { categoryId: '28', categoryParentId: '27', categoryActive: 'true' } },
        { dataset: { categoryId: '29', categoryParentId: '', categoryActive: 'false' } }
    ];
    const document = {
        addEventListener(type, handler) {
            assert.equal(type, 'click');
            clickHandler = handler;
        },
        getElementById: id => id === 'categoryStatusAnnouncement'
            ? announcement : id === 'pausedParentWarning' ? warning : null,
        querySelectorAll(selector) {
            if (selector === '[data-category-state]') return categories;
            if (selector === '[data-category-status-toggle]') return [button];
            if (selector === '[data-category-status-toggle][data-category-id="27"]') return [button];
            return [];
        }
    };
    const window = { fetch, categoryStatusState: new Map(), categoryParentState: new Map() };
    vm.runInNewContext(script, { window, document });
    const event = {
        target: { closest: selector => selector === '[data-category-status-toggle]' ? button : null },
        defaultPrevented: false,
        preventDefault() { this.defaultPrevented = true; }
    };
    return {
        announcement, attributes, button, classes, dot, event, state: window.categoryStatusState,
        categories, parentState: window.categoryParentState, view, warning, warningAttributes, warningClasses,
        get clickHandler() { return clickHandler; }, label
    };
}

test('status toggle POSTs JSON and updates the button in place accessibly', async () => {
    let request;
    let loadingText;
    let busyState;
    const page = createPage(async (url, options) => {
        request = { url, options };
        loadingText = page.announcement.textContent;
        busyState = { disabled: page.button.disabled, ariaBusy: page.attributes['aria-busy'] };
        return { ok: true, json: async () => ({ id: 27, kichHoat: false, tenDanhMuc: 'Áo Polo' }) };
    });

    await page.clickHandler(page.event);

    assert.equal(page.event.defaultPrevented, true);
    assert.equal(loadingText, 'Đang cập nhật trạng thái danh mục Áo Polo...');
    assert.deepEqual(busyState, { disabled: true, ariaBusy: 'true' });
    assert.equal(request.url, '/admin/danh-muc/api/trang-thai');
    assert.equal(request.options.method, 'POST');
    assert.equal(request.options.headers['Content-Type'], 'application/json');
    assert.deepEqual(JSON.parse(request.options.body), { id: 27 });
    assert.equal(page.label.textContent, 'Tạm ngưng');
    assert.equal(page.dot.className, 'pulse-dot bg-slate-400');
    assert.equal(page.button.classList.contains('status-badge-active'), false);
    assert.equal(page.button.classList.contains('status-badge-inactive'), true);
    assert.equal(page.attributes['aria-pressed'], 'false');
    assert.match(page.attributes['aria-label'], /Tạm ngưng.*Áo Polo/);
    assert.equal(page.attributes['aria-busy'], undefined);
    assert.equal(page.button.disabled, false);
    assert.equal(page.state.get('27'), false);
    assert.equal(page.announcement.textContent, 'Đã cập nhật trạng thái danh mục Áo Polo: Tạm ngưng.');
    assert.equal(page.categories[0].dataset.categoryActive, 'false');
    assert.equal(page.categories[1].dataset.categoryActive, 'true');
    assert.equal(page.state.get('28'), true);
    assert.equal(page.warningClasses.has('hidden'), false);
    assert.equal(page.warningAttributes['aria-hidden'], 'false');
});

test('paused-parent warning appears and disappears immediately in table mode', async () => {
    const statuses = [false, true];
    const page = createPage(async () => ({
        ok: true,
        json: async () => ({ id: 27, kichHoat: statuses.shift(), tenDanhMuc: 'Áo Polo' })
    }), 'table');

    assert.equal(page.view, 'table');
    assert.equal(page.warningClasses.has('hidden'), true);
    assert.equal(page.warningAttributes['aria-hidden'], 'true');
    await page.clickHandler(page.event);
    assert.equal(page.warningClasses.has('hidden'), false);
    assert.equal(page.categories[1].dataset.categoryActive, 'true');
    await page.clickHandler(page.event);
    assert.equal(page.warningClasses.has('hidden'), true);
    assert.equal(page.warningAttributes['aria-hidden'], 'true');
    assert.equal(page.state.get('28'), true);
});

test('status toggle announces API errors and keeps the prior status when the request fails', async () => {
    const page = createPage(async () => ({
        ok: false,
        json: async () => ({ message: 'Không thể cập nhật trạng thái danh mục.' })
    }));

    await page.clickHandler(page.event);

    assert.equal(page.announcement.textContent, 'Không thể cập nhật trạng thái danh mục.');
    assert.equal(page.attributes['aria-pressed'], 'true');
    assert.equal(page.button.classList.contains('status-badge-active'), true);
    assert.equal(page.label.textContent, 'Còn hoạt động');
    assert.equal(page.button.disabled, false);
    assert.equal(page.warningClasses.has('hidden'), true);
});
