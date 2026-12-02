const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const resources = path.resolve(__dirname, '../../main/resources');
const statusScript = fs.readFileSync(path.join(resources, 'static/js/collection-status-toggle.js'), 'utf8');
const paginationScript = require('../../main/resources/static/js/collection-table-pagination.js');
const detailTemplate = fs.readFileSync(path.join(resources, 'templates/admin/bo-suu-tap/view.html'), 'utf8');

function classes(initial = '') {
    const names = new Set(initial.split(/\s+/).filter(Boolean));
    return {
        add: (...values) => values.forEach(value => names.add(value)),
        remove: (...values) => values.forEach(value => names.delete(value)),
        toggle(value, force) {
            const next = force === undefined ? !names.has(value) : force;
            if (next) names.add(value);
            else names.delete(value);
            return next;
        },
        contains: value => names.has(value)
    };
}

test('collection status toggle POSTs JSON, updates badge and web-link visibility', async () => {
    const label = { textContent: 'Còn hoạt động' };
    const dot = { className: 'pulse-dot bg-emerald-500' };
    const webLink = { classList: classes(''), hidden: false };
    const row = {
        querySelector: selector => selector === '[data-collection-web-link]' ? webLink : null
    };
    const button = {
        disabled: false,
        dataset: {
            statusUrl: '/admin/bo-suu-tap/api/trang-thai',
            collectionId: '9',
            collectionName: 'Thu Đông 2026'
        },
        attributes: { 'aria-pressed': 'true' },
        classList: classes('status-badge-toggle status-badge-active'),
        closest: selector => selector === '[data-collection-row-id]' ? row : null,
        setAttribute(name, value) { this.attributes[name] = value; },
        removeAttribute(name) { delete this.attributes[name]; },
        querySelector(selector) {
            if (selector === '[data-status-label]') return label;
            if (selector === '[data-status-dot]') return dot;
            return null;
        }
    };
    const announcement = { textContent: '' };
    const listeners = {};
    let fetchRequest;
    const window = {
        fetch: async (url, options) => {
            fetchRequest = { url, options };
            return {
                ok: true,
                json: async () => ({ id: 9, kichHoat: false, tenBoSuuTap: 'Thu Đông 2026' })
            };
        }
    };
    const document = {
        getElementById: id => id === 'collectionStatusAnnouncement' ? announcement : null,
        addEventListener(name, handler) { listeners[name] = handler; }
    };

    vm.runInNewContext(statusScript, { window, document });

    let prevented = false;
    await listeners.click({
        target: { closest: selector => selector === '[data-collection-status-toggle]' ? button : null },
        preventDefault() { prevented = true; }
    });

    assert.equal(prevented, true);
    assert.equal(fetchRequest.url, '/admin/bo-suu-tap/api/trang-thai');
    assert.equal(fetchRequest.options.method, 'POST');
    assert.deepEqual(JSON.parse(fetchRequest.options.body), { id: 9 });
    assert.equal(button.classList.contains('status-badge-inactive'), true);
    assert.equal(button.attributes['aria-pressed'], 'false');
    assert.equal(label.textContent, 'Tạm ngưng');
    assert.equal(webLink.hidden, true);
    assert.equal(webLink.classList.contains('hidden'), true);
    assert.match(announcement.textContent, /Tạm ngưng/);
});

test('collection table pagination clamps page sizes 1..10 and retains search params', () => {
    assert.equal(paginationScript.clampPageSize(0), 1);
    assert.equal(paginationScript.clampPageSize(25), 10);
    assert.equal(paginationScript.calculatePageSize({
        viewportHeight: 900,
        tableTop: 320,
        headerHeight: 44,
        rowHeight: 60,
        paginationHeight: 50,
        totalResults: 18
    }), 7);

    const nextUrl = paginationScript.buildPageSizeUrl(
        'https://example.test/admin/bo-suu-tap/hien-thi?page=2&size=5&ten=thu&kichHoat=true',
        8,
        10,
        5
    );
    const parsed = new URL(nextUrl);
    assert.equal(parsed.searchParams.get('size'), '8');
    assert.equal(parsed.searchParams.get('page'), '1');
    assert.equal(parsed.searchParams.get('ten'), 'thu');
    assert.equal(parsed.searchParams.get('kichHoat'), 'true');

    assert.equal(
        paginationScript.buildPageSizeUrl('https://example.test/admin/bo-suu-tap/add', 5, 0, 10),
        null
    );

    const openModal = { classList: classes('collection-modal flex') };
    let assigned = false;
    const controller = paginationScript.create(
        {
            querySelectorAll: selector => (selector === '[data-modal]' ? [openModal] : []),
            querySelector: () => {
                throw new Error('should not query table while modal is open');
            }
        },
        {
            clearTimeout() {},
            setTimeout() { return 1; },
            addEventListener() {},
            location: { href: 'https://example.test/admin/bo-suu-tap/hien-thi', assign() { assigned = true; } }
        }
    );
    assert.equal(controller.adjustPageSize(), null);
    assert.equal(assigned, false);
});

test('collection detail modal filters 3-level category descendants and warns on cross-collection transfer', () => {
    const selectDm = {
        value: '1',
        options: [
            { value: '', dataset: {} },
            { value: '1', dataset: { parentId: '' } },
            { value: '2', dataset: { parentId: '1' } },
            { value: '3', dataset: { parentId: '2' } },
            { value: '4', dataset: { parentId: '' } }
        ]
    };
    const rowLevel3 = {
        classList: classes(),
        attributes: { 'data-ten': 'ao polo', 'data-ma': 'sp01', 'data-danhmuc': '3', 'data-current-collection': 'BST Cũ' },
        getAttribute(name) { return this.attributes[name] || ''; }
    };
    const rowOtherRoot = {
        classList: classes(),
        attributes: { 'data-ten': 'quan short', 'data-ma': 'sp02', 'data-danhmuc': '4', 'data-current-collection': '' },
        getAttribute(name) { return this.attributes[name] || ''; }
    };
    const warning = { textContent: '', classList: classes('hidden') };
    const countText = { innerText: '0' };
    const submitBtn = { disabled: true, classList: classes('opacity-50 cursor-not-allowed') };
    const checkedBoxes = [{
        checked: true,
        closest: () => rowLevel3
    }];

    const document = {
        getElementById(id) {
            if (id === 'modalTimKiemSpInput') return { value: '' };
            if (id === 'modalLocDanhMucSelect') return selectDm;
            if (id === 'soSpDaChonText') return countText;
            if (id === 'btnSubmitThemSp') return submitBtn;
            if (id === 'modalChuyenBstWarning') return warning;
            return null;
        },
        querySelectorAll(selector) {
            if (selector === '.modal-sp-row') return [rowLevel3, rowOtherRoot];
            if (selector === '.modal-sp-checkbox:checked') return checkedBoxes;
            return [];
        },
        addEventListener() {}
    };

    const scripts = [...detailTemplate.matchAll(/<script(?:\s[^>]*)?>([\s\S]*?)<\/script>/g)];
    const inlineScript = scripts.find(([, code]) => code.includes('function locDanhSachModalSp'))[1];
    const context = { document, Set, Array, String, Boolean };
    vm.runInNewContext(inlineScript, context);

    context.locDanhSachModalSp();
    assert.equal(rowLevel3.classList.contains('hidden'), false, 'grandchild category matches selected root');
    assert.equal(rowOtherRoot.classList.contains('hidden'), true, 'unrelated root category is hidden');

    context.capNhatSoLuongChonModal();
    assert.equal(countText.innerText, 1);
    assert.equal(submitBtn.disabled, false);
    assert.equal(warning.classList.contains('hidden'), false);
    assert.match(warning.textContent, /1 sản phẩm đã chọn đang thuộc bộ sưu tập khác/);
});

function createBannerMockElement(initial = {}) {
    const listeners = new Map();
    const attrs = new Map(Object.entries(initial.attrs || {}));
    return {
        value: initial.value ?? '',
        src: initial.src ?? '',
        textContent: initial.textContent ?? '',
        disabled: Boolean(initial.disabled),
        focused: false,
        files: initial.files ?? [],
        dataset: { ...(initial.dataset || {}) },
        classList: classes(initial.className || ''),
        addEventListener: (type, fn) => {
            if (!listeners.has(type)) listeners.set(type, []);
            listeners.get(type).push(fn);
        },
        dispatch: async (type, event = {}) => {
            for (const fn of listeners.get(type) || []) {
                await fn(event);
            }
        },
        setAttribute: (name, value) => attrs.set(name, String(value)),
        getAttribute: name => attrs.get(name),
        focus() {
            this.focused = true;
        }
    };
}

function createBannerPickerFixture(options = {}) {
    const fileTab = createBannerMockElement({
        className: 'banner-source-tab is-active',
        dataset: { bannerTab: 'file' },
        attrs: { 'aria-selected': 'true' }
    });
    const urlTab = createBannerMockElement({
        className: 'banner-source-tab',
        dataset: { bannerTab: 'url' },
        attrs: { 'aria-selected': 'false' }
    });
    const filePanel = createBannerMockElement({ dataset: { bannerPanel: 'file' } });
    const urlPanel = createBannerMockElement({ className: 'hidden', dataset: { bannerPanel: 'url' } });
    const fileInput = createBannerMockElement();
    const urlInput = createBannerMockElement({ value: options.initialUrl || '' });
    const verifyBtn = createBannerMockElement();
    const urlClearBtn = createBannerMockElement();
    const urlStatus = createBannerMockElement({ className: 'hidden' });
    const removeFlag = createBannerMockElement({ value: 'false' });
    const previewWrap = createBannerMockElement({ className: 'hidden' });
    const previewTrigger = createBannerMockElement({ dataset: { gallerySrc: '' } });
    const previewImg = createBannerMockElement({ src: '' });
    const removeBtn = createBannerMockElement();
    const emptyState = createBannerMockElement();
    const form = createBannerMockElement();

    const selectors = {
        'input[type="file"][name="fileBanner"]': fileInput,
        'input[name="hinhBannerUrl"]': urlInput,
        '[data-banner-verify]': verifyBtn,
        '[data-banner-url-clear]': urlClearBtn,
        '[data-banner-url-status]': urlStatus,
        '[data-banner-remove-flag]': removeFlag,
        '[data-banner-preview-wrap]': previewWrap,
        '[data-banner-preview-trigger]': previewTrigger,
        '[data-banner-preview-img]': previewImg,
        '[data-banner-remove-btn]': removeBtn,
        '[data-banner-empty]': emptyState
    };

    const container = {
        id: 'collectionAddBannerPicker',
        querySelector: selector => selectors[selector] || null,
        querySelectorAll: selector => {
            if (selector === '[data-banner-tab]') return [fileTab, urlTab];
            if (selector === '[data-banner-panel]') return [filePanel, urlPanel];
            return [];
        },
        closest: selector => (selector === 'form' ? form : null)
    };

    const bannerPicker = require('../../main/resources/static/js/collection-banner-picker.js');
    const instance = bannerPicker.create(container, {
        document: {},
        window: {},
        probeImage: options.probeImage || (async url => url)
    });

    return {
        instance,
        fileTab,
        urlTab,
        filePanel,
        urlPanel,
        fileInput,
        urlInput,
        verifyBtn,
        urlClearBtn,
        urlStatus,
        removeFlag,
        previewWrap,
        previewTrigger,
        previewImg,
        removeBtn,
        emptyState,
        form
    };
}

test('collection banner picker switches tabs, verifies URLs, guards submit, and removes banner', async () => {
    let shouldFailProbe = false;
    const fx = createBannerPickerFixture({
        probeImage: async url => {
            if (shouldFailProbe) throw new Error('Không tải được ảnh');
            return url;
        }
    });

    assert.equal(fx.instance.getActiveTab(), 'file');
    assert.equal(fx.urlPanel.classList.contains('hidden'), true);

    await fx.urlTab.dispatch('click');
    assert.equal(fx.instance.getActiveTab(), 'url');
    assert.equal(fx.urlTab.getAttribute('aria-selected'), 'true');
    assert.equal(fx.fileTab.getAttribute('aria-selected'), 'false');
    assert.equal(fx.filePanel.classList.contains('hidden'), true);
    assert.equal(fx.urlPanel.classList.contains('hidden'), false);

    fx.urlInput.value = 'not-a-valid-url';
    await fx.urlInput.dispatch('input');
    const invalidOk = await fx.instance.verifyUrl();
    assert.equal(invalidOk, false);
    assert.equal(fx.urlStatus.classList.contains('text-rose-600'), true);
    assert.equal(fx.previewWrap.classList.contains('hidden'), true);

    shouldFailProbe = true;
    fx.urlInput.value = 'https://cdn.example.com/broken.jpg';
    await fx.urlInput.dispatch('input');
    const brokenOk = await fx.instance.verifyUrl();
    assert.equal(brokenOk, false);
    assert.equal(fx.previewWrap.classList.contains('hidden'), true);

    let prevented = false;
    await fx.form.dispatch('submit', { preventDefault: () => { prevented = true; } });
    assert.equal(prevented, true);
    assert.match(fx.urlStatus.textContent, /kiểm tra link ảnh/i);

    shouldFailProbe = false;
    fx.urlInput.value = 'https://cdn.example.com/banner.jpg';
    await fx.urlInput.dispatch('input');
    const validOk = await fx.instance.verifyUrl();
    assert.equal(validOk, true);
    assert.equal(fx.instance.getVerifiedUrl(), 'https://cdn.example.com/banner.jpg');
    assert.equal(fx.previewWrap.classList.contains('hidden'), false);
    assert.equal(fx.emptyState.classList.contains('hidden'), true);
    assert.equal(fx.previewImg.src, 'https://cdn.example.com/banner.jpg');
    assert.equal(fx.previewTrigger.dataset.gallerySrc, 'https://cdn.example.com/banner.jpg');
    assert.equal(fx.removeFlag.value, 'false');

    prevented = false;
    await fx.form.dispatch('submit', { preventDefault: () => { prevented = true; } });
    assert.equal(prevented, false);

    fx.fileInput.value = 'picked.jpg';
    await fx.removeBtn.dispatch('click');
    assert.equal(fx.fileInput.value, '');
    assert.equal(fx.urlInput.value, '');
    assert.equal(fx.removeFlag.value, 'true');
    assert.equal(fx.previewWrap.classList.contains('hidden'), true);
    assert.equal(fx.emptyState.classList.contains('hidden'), false);
    assert.equal(fx.previewTrigger.dataset.gallerySrc, '');
});

test('collection add modal submits via AJAX, keeps image on error, and stores flash on success', async () => {
    const addModal = require('../../main/resources/static/js/collection-add-modal.js');

    const errorBanner = createBannerMockElement({ className: 'hidden' });
    const errorText = createBannerMockElement();
    const nameFieldErr = createBannerMockElement({ className: 'hidden', dataset: { clientFieldError: 'tenBoSuuTap' } });
    const submitBtn = createBannerMockElement();
    const nameInput = createBannerMockElement({ value: 'BST Trùng Tên' });
    const fileInput = createBannerMockElement({ value: 'local-banner.png' });

    const form = createBannerMockElement();
    form.action = '/admin/bo-suu-tap/add';
    form.getAttribute = name => (name === 'action' ? '/admin/bo-suu-tap/add' : '');
    form.checkValidity = () => true;
    form.querySelector = selector => ({
        '[data-modal-error-banner]': errorBanner,
        '[data-modal-error-text]': errorText,
        'button[type="submit"]': submitBtn
    }[selector] || null);
    form.querySelectorAll = selector => (selector === '[data-client-field-error]' ? [nameFieldErr] : []);

    let fetchCalls = 0;
    let nextResponse = { ok: false, status: 400, json: async () => ({ ok: false, message: 'Tên bộ sưu tập [BST Trùng Tên] đã tồn tại!', fieldErrors: { tenBoSuuTap: 'Tên bị trùng' } }) };
    let redirectedTo = '';
    const storage = new Map();
    const mockWin = {
        sessionStorage: {
            setItem: (k, v) => storage.set(k, v),
            getItem: k => storage.get(k) || null,
            removeItem: k => storage.delete(k)
        },
        location: { assign: url => { redirectedTo = url; } }
    };
    const mockDoc = {
        getElementById: id => (id === 'tenBoSuuTapInput' ? nameInput : null)
    };

    function FakeFormData(passedForm) {
        this.passedForm = passedForm;
    }

    addModal.create(form, {
        window: mockWin,
        document: mockDoc,
        FormData: FakeFormData,
        fetch: async () => {
            fetchCalls++;
            return nextResponse;
        }
    });

    // Respects defaultPrevented from collection-banner-picker.js
    await form.dispatch('submit', { defaultPrevented: true, preventDefault() {} });
    assert.equal(fetchCalls, 0);

    // Duplicate-name error keeps modal open + preserves file input
    let submitPrevented = false;
    await form.dispatch('submit', {
        defaultPrevented: false,
        preventDefault() { submitPrevented = true; }
    });
    assert.equal(submitPrevented, true);
    assert.equal(fetchCalls, 1);
    assert.equal(redirectedTo, '');
    assert.equal(errorBanner.classList.contains('hidden'), false);
    assert.equal(errorText.textContent, 'Tên bộ sưu tập [BST Trùng Tên] đã tồn tại!');
    assert.equal(nameFieldErr.classList.contains('hidden'), false);
    assert.equal(nameFieldErr.textContent, 'Tên bị trùng');
    assert.equal(nameInput.focused, true);
    assert.equal(fileInput.value, 'local-banner.png');
    assert.equal(submitBtn.disabled, false);

    // Success redirects and restores flash banner on next load
    nextResponse = {
        ok: true,
        status: 200,
        json: async () => ({
            ok: true,
            message: 'Thêm mới bộ sưu tập [BST Mới] thành công!',
            redirectUrl: '/admin/bo-suu-tap/hien-thi'
        })
    };
    await form.dispatch('submit', { defaultPrevented: false, preventDefault() {} });
    assert.equal(redirectedTo, '/admin/bo-suu-tap/hien-thi');
    assert.equal(storage.get(addModal.FLASH_KEY), 'Thêm mới bộ sưu tập [BST Mới] thành công!');

    const flashBanner = createBannerMockElement({ className: 'hidden' });
    const flashText = createBannerMockElement();
    addModal.consumeFlashSuccess(
        {
            querySelector: selector => ({
                '[data-client-flash-success]': flashBanner,
                '[data-client-flash-success-text]': flashText
            }[selector] || null)
        },
        mockWin
    );
    assert.equal(flashBanner.classList.contains('hidden'), false);
    assert.equal(flashText.textContent, 'Thêm mới bộ sưu tập [BST Mới] thành công!');
    assert.equal(storage.has(addModal.FLASH_KEY), false);
});
