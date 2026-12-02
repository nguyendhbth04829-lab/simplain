const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const resources = path.resolve(__dirname, '../../main/resources');
const statusScript = fs.readFileSync(path.join(resources, 'static/js/product-status-toggle.js'), 'utf8');
const paginationScript = require('../../main/resources/static/js/product-table-pagination.js');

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

test('product status toggle POSTs JSON and updates badge in place', async () => {
    const label = { textContent: 'Đang mở bán' };
    const dot = { className: 'pulse-dot bg-emerald-500' };
    const button = {
        disabled: false,
        title: 'Nhấn để ngưng bán',
        dataset: { statusUrl: '/admin/san-pham/api/trang-thai', productId: '5', productName: 'Áo Polo Excool' },
        classList: classes('status-badge-toggle status-badge-active'),
        attributes: { 'aria-pressed': 'true' },
        setAttribute(name, value) { this.attributes[name] = value; },
        removeAttribute(name) { delete this.attributes[name]; },
        querySelector: selector => ({ '[data-status-label]': label, '[data-status-dot]': dot }[selector] || null)
    };
    const announcement = { textContent: '' };
    const listeners = {};
    let fetchRequest;

    const window = {
        async fetch(url, options) {
            fetchRequest = { url, options };
            return {
                ok: true,
                async json() { return { id: 5, kichHoat: false }; }
            };
        }
    };
    const document = {
        getElementById: id => id === 'productStatusAnnouncement' ? announcement : null,
        addEventListener(name, handler) { listeners[name] = handler; }
    };

    vm.runInNewContext(statusScript, { window, document });

    let prevented = false;
    await listeners.click({
        target: { closest: selector => selector === '[data-product-status-toggle]' ? button : null },
        preventDefault() { prevented = true; }
    });

    assert.equal(prevented, true);
    assert.equal(fetchRequest.url, '/admin/san-pham/api/trang-thai');
    assert.equal(fetchRequest.options.method, 'POST');
    assert.deepEqual(JSON.parse(fetchRequest.options.body), { id: 5 });
    assert.equal(button.classList.contains('status-badge-inactive'), true);
    assert.equal(button.attributes['aria-pressed'], 'false');
    assert.equal(label.textContent, 'Ngưng bán');
    assert.match(announcement.textContent, /Ngưng bán/);
});

test('product table pagination clamps 1..10, guards non-list routes, and skips when modal is open', () => {
    assert.equal(paginationScript.clampPageSize(0), 1);
    assert.equal(paginationScript.clampPageSize(50), 10);
    assert.equal(paginationScript.calculatePageSize({
        viewportHeight: 900,
        tableTop: 290,
        headerHeight: 44,
        rowHeight: 68,
        paginationHeight: 56,
        footerHeight: 60,
        totalResults: 46
    }), 6);

    const nextUrl = paginationScript.buildPageSizeUrl(
        'https://example.test/admin/san-pham/hien-thi?page=2&size=5&tuKhoa=polo&kichHoat=true',
        8,
        10,
        5
    );
    const parsed = new URL(nextUrl);
    assert.equal(parsed.searchParams.get('size'), '8');
    assert.equal(parsed.searchParams.get('page'), '1');
    assert.equal(parsed.searchParams.get('tuKhoa'), 'polo');

    assert.equal(
        paginationScript.buildPageSizeUrl('https://example.test/admin/san-pham/add', 5, 0, 10),
        null
    );

    const openModal = { classList: classes('product-page-modal flex') };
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
            location: { href: 'https://example.test/admin/san-pham/hien-thi', assign() { assigned = true; } }
        }
    );
    assert.equal(controller.adjustPageSize(), null);
    assert.equal(assigned, false);
});

function createProductMockEl(initial = {}) {
    const listeners = new Map();
    const attrs = new Map(Object.entries(initial.attrs || {}));
    return {
        id: initial.id || '',
        value: initial.value ?? '',
        src: initial.src ?? '',
        textContent: initial.textContent ?? '',
        disabled: Boolean(initial.disabled),
        checked: Boolean(initial.checked),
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
        removeAttribute: name => attrs.delete(name),
        getAttribute: name => attrs.get(name) ?? null,
        focus() {
            this.focused = true;
        },
        checkValidity: initial.checkValidity || (() => true)
    };
}

test('product add modal wizard validates 3 steps with single primary action, collapsible category tree, preserves images on AJAX error, and redirects on success', async () => {
    const productAddModal = require('../../main/resources/static/js/product-add-modal.js');

    const step1Btn = createProductMockEl({ className: 'product-wizard-step is-active', dataset: { wizardStep: '1' }, attrs: { 'aria-selected': 'true' } });
    const step2Btn = createProductMockEl({ className: 'product-wizard-step', dataset: { wizardStep: '2' }, attrs: { 'aria-selected': 'false' } });
    const step3Btn = createProductMockEl({ className: 'product-wizard-step', dataset: { wizardStep: '3' }, attrs: { 'aria-selected': 'false' } });
    const panel1 = createProductMockEl({ dataset: { wizardPanel: '1' } });
    const panel2 = createProductMockEl({ className: 'hidden', dataset: { wizardPanel: '2' } });
    const panel3 = createProductMockEl({ className: 'hidden', dataset: { wizardPanel: '3' } });

    const cancelBtn = createProductMockEl();
    const prevBtn = createProductMockEl({ className: 'hidden' });
    const primaryBtn = createProductMockEl({ textContent: 'Tiếp tục →' });

    const errorBanner = createProductMockEl({ className: 'hidden' });
    const errorText = createProductMockEl();
    const catFieldErr = createProductMockEl({ className: 'hidden', dataset: { clientFieldError: 'maDanhMucId' } });
    const nameFieldErr = createProductMockEl({ className: 'hidden', dataset: { clientFieldError: 'tenSanPham' } });
    const slugFieldErr = createProductMockEl({ className: 'hidden', dataset: { clientFieldError: 'duongDanSlug' } });
    const codeFieldErr = createProductMockEl({ className: 'hidden', dataset: { clientFieldError: 'maSanPham' } });
    const descFieldErr = createProductMockEl({ className: 'hidden', dataset: { clientFieldError: 'moTaChiTiet' } });

    const categoryInput = createProductMockEl({ id: 'inputDanhMucSP', value: '' });
    const categorySearch = createProductMockEl();
    const categoryBreadcrumb = createProductMockEl({ className: 'hidden' });
    const categoryBreadcrumbText = createProductMockEl();
    const categoryClear = createProductMockEl();

    const rootToggle = createProductMockEl({ dataset: { categoryId: '1' }, attrs: { 'aria-expanded': 'false' } });
    const rootPath = createProductMockEl({ className: 'hidden' });
    const childPath = createProductMockEl({ className: 'hidden' });
    const rootNode = createProductMockEl({ dataset: { categoryId: '1', parentId: '', level: '1', searchText: 'Áo Nam' } });
    rootNode.querySelector = s => ({ '[data-category-toggle]': rootToggle, '[data-category-path]': rootPath }[s] || null);
    const childNode = createProductMockEl({ className: 'hidden', dataset: { categoryId: '10', parentId: '1', level: '2', searchText: 'Áo Polo Áo Nam › Áo Polo' } });
    childNode.querySelector = s => ({ '[data-category-path]': childPath }[s] || null);
    const otherRootNode = createProductMockEl({ dataset: { categoryId: '11', parentId: '', level: '1', searchText: 'Quần Short' } });
    otherRootNode.querySelector = () => null;

    const catRootOpt = createProductMockEl({ dataset: { categoryId: '1', categoryLabel: 'Áo Nam' } });
    const catOpt1 = createProductMockEl({ dataset: { categoryId: '10', categoryLabel: 'Áo Nam › Áo Polo' } });
    const catOpt2 = createProductMockEl({ dataset: { categoryId: '11', categoryLabel: 'Quần Short' } });
    const categoryEmpty = createProductMockEl({ className: 'hidden' });
    const selectedCategoryLabel = createProductMockEl({ textContent: 'Chưa chọn danh mục' });

    const collectionInput = createProductMockEl({ id: 'inputBoSuuTapSP', value: '' });
    const collectionSearch = createProductMockEl();
    const colNone = createProductMockEl({ className: 'is-selected', dataset: { collectionId: '', collectionLabel: 'Không gắn bộ sưu tập', searchText: 'không gắn bộ sưu tập' } });
    const colSummer = createProductMockEl({ dataset: { collectionId: '7', collectionLabel: 'BST Hè 2026', searchText: 'BST Hè 2026 bst-he-2026' } });
    const collectionEmpty = createProductMockEl({ className: 'hidden' });
    const selectedCollectionLabel = createProductMockEl({ textContent: 'Không gắn bộ sưu tập' });

    const nameInput = createProductMockEl({ id: 'inputTenSP', value: 'Áo Polo Excool' });
    const slugInput = createProductMockEl({ id: 'inputSlugSP', value: 'ao-polo-excool' });
    const codeInput = createProductMockEl({ id: 'inputMaSP', value: 'SP-POLO-01' });
    const descInput = createProductMockEl({ id: 'inputMoTa', value: 'Mô tả áo polo thoáng mát' });
    const descCounter = createProductMockEl({ textContent: '0 / tối thiểu 10 ký tự' });
    const activeToggle = createProductMockEl({ id: 'productAddActive', checked: true });
    const featuredToggle = createProductMockEl({ id: 'productAddFeatured', checked: false });
    const filesInput = createProductMockEl({ id: 'filesAnhAdd', files: [{ name: 'p1.png' }], value: 'p1.png' });
    const mediaBox = createProductMockEl({ dataset: { mediaUploader: '' } });
    let clearedMedia = 0;

    panel2.querySelectorAll = () => [nameInput, slugInput, codeInput, descInput];

    const form = createProductMockEl({
        dataset: { validateUrl: '/admin/san-pham/api/kiem-tra-buoc-2' },
        attrs: { action: '/admin/san-pham/add', 'data-validate-url': '/admin/san-pham/api/kiem-tra-buoc-2' }
    });
    form.reset = () => {};
    form.querySelector = s => ({
        '[data-wizard-cancel]': cancelBtn,
        '[data-wizard-prev]': prevBtn,
        '[data-wizard-primary]': primaryBtn,
        '[data-modal-error-banner]': errorBanner,
        '[data-modal-error-text]': errorText,
        '[data-category-search]': categorySearch,
        '[data-category-empty]': categoryEmpty,
        '[data-selected-category-label]': selectedCategoryLabel,
        '[data-category-breadcrumb]': categoryBreadcrumb,
        '[data-category-breadcrumb-text]': categoryBreadcrumbText,
        '[data-category-clear]': categoryClear,
        '[data-collection-search]': collectionSearch,
        '[data-collection-empty]': collectionEmpty,
        '[data-selected-collection-label]': selectedCollectionLabel,
        '[data-desc-counter]': descCounter,
        '[data-media-uploader]': mediaBox
    }[s] || null);
    form.querySelectorAll = s => ({
        '[data-wizard-step]': [step1Btn, step2Btn, step3Btn],
        '[data-wizard-panel]': [panel1, panel2, panel3],
        '[data-client-field-error]': [catFieldErr, nameFieldErr, slugFieldErr, codeFieldErr, descFieldErr],
        '[data-category-node]': [rootNode, childNode, otherRootNode],
        '[data-category-toggle]': [rootToggle],
        '[data-category-option]': [catRootOpt, catOpt1, catOpt2],
        '[data-collection-option]': [colNone, colSummer]
    }[s] || []);

    const byId = {
        inputDanhMucSP: categoryInput,
        inputBoSuuTapSP: collectionInput,
        inputTenSP: nameInput,
        inputSlugSP: slugInput,
        inputMaSP: codeInput,
        inputMoTa: descInput,
        productAddActive: activeToggle,
        productAddFeatured: featuredToggle,
        filesAnhAdd: filesInput
    };

    let fetchCalls = 0;
    let validateResponse = { ok: true, status: 200, json: async () => ({ ok: true, fieldErrors: {} }) };
    let nextResponse = {
        ok: false,
        status: 400,
        json: async () => ({
            ok: false,
            message: 'Mã sản phẩm [SP-POLO-01] đã tồn tại!',
            fieldErrors: { maSanPham: 'Mã đã tồn tại' }
        })
    };
    let redirectedTo = '';
    const storage = new Map();
    const mockWin = {
        sessionStorage: {
            setItem: (k, v) => storage.set(k, v),
            getItem: k => storage.get(k) || null,
            removeItem: k => storage.delete(k)
        },
        location: { assign: url => { redirectedTo = url; } },
        addEventListener() {}
    };
    function FakeFormData() {}

    const instance = productAddModal.create(form, {
        window: mockWin,
        document: { getElementById: id => byId[id] || null },
        FormData: FakeFormData,
        MediaAlbumUploader: {
            create: () => ({
                clear: () => { clearedMedia++; },
                revokePreviewUrls() {}
            })
        },
        fetch: async url => {
            if (url === '/admin/san-pham/api/kiem-tra-buoc-2') {
                return validateResponse;
            }
            fetchCalls++;
            return nextResponse;
        }
    });

    assert.equal(instance.getCurrentStep(), 1);
    assert.equal(cancelBtn.classList.contains('hidden'), false);
    assert.equal(prevBtn.classList.contains('hidden'), true);
    assert.equal(primaryBtn.type, 'button');
    assert.equal(primaryBtn.textContent, 'Tiếp tục →');
    assert.equal(childNode.classList.contains('hidden'), true, 'child category starts collapsed');

    // Step 1: cannot advance without selecting a category
    await primaryBtn.dispatch('click', { preventDefault() {} });
    assert.equal(instance.getCurrentStep(), 1);
    assert.equal(catFieldErr.classList.contains('hidden'), false);

    // Search auto-expands matching child and shows path; clearing search collapses back unless expanded
    categorySearch.value = 'ao polo';
    await categorySearch.dispatch('input');
    assert.equal(rootNode.classList.contains('hidden'), false);
    assert.equal(childNode.classList.contains('hidden'), false);
    assert.equal(otherRootNode.classList.contains('hidden'), true);
    assert.equal(childPath.classList.contains('hidden'), false);
    assert.equal(rootToggle.getAttribute('aria-expanded'), 'true');

    // Pick category + visual collection card, clear search, confirm breadcrumb + ancestor stays expanded
    await catOpt1.dispatch('click');
    await colSummer.dispatch('click');
    await colNone.dispatch('click', {
        target: { closest: selector => selector === '[data-image-gallery-trigger]' ? {} : null }
    });
    categorySearch.value = '';
    await categorySearch.dispatch('input');
    assert.equal(childNode.classList.contains('hidden'), false);
    assert.equal(categoryInput.value, '10');
    assert.equal(collectionInput.value, '7');
    assert.equal(categoryBreadcrumb.classList.contains('hidden'), false);
    assert.equal(categoryBreadcrumbText.textContent, 'Áo Nam › Áo Polo');
    assert.equal(selectedCollectionLabel.textContent, 'BST Hè 2026');

    await primaryBtn.dispatch('click', { preventDefault() {} });
    assert.equal(instance.getCurrentStep(), 2);
    assert.equal(primaryBtn.type, 'button');
    assert.equal(primaryBtn.textContent, 'Tiếp tục →');

    // Step 2 rejects too-short fields and invalid slug immediately before advancing to Step 3
    nameInput.value = '2';
    codeInput.value = 'S';
    slugInput.value = 'BAD SLUG!';
    descInput.value = 'ngắn';
    await primaryBtn.dispatch('click', { preventDefault() {} });
    assert.equal(instance.getCurrentStep(), 2);
    assert.equal(errorBanner.classList.contains('hidden'), false);
    assert.match(nameFieldErr.textContent, /3 đến 255/);
    assert.match(codeFieldErr.textContent, /3 đến 50/);
    assert.match(slugFieldErr.textContent, /Slug chỉ gồm/);
    assert.match(descFieldErr.textContent, /10 đến 5000/);

    // Typing clears field errors
    nameInput.value = 'Áo Polo Excool';
    await nameInput.dispatch('input');
    assert.equal(nameFieldErr.textContent, '');
    codeInput.value = 'SP-POLO-01';
    slugInput.value = 'ao-polo-excool';
    descInput.value = 'Mô tả áo polo thoáng mát';

    // Step 2 duplicate check from backend blocks advancing to Step 3 immediately
    validateResponse = {
        ok: false,
        status: 400,
        json: async () => ({
            ok: false,
            message: 'Thông tin sản phẩm bị trùng lặp!',
            fieldErrors: { maSanPham: 'Mã đã tồn tại trên hệ thống!' }
        })
    };
    await primaryBtn.dispatch('click', { preventDefault() {} });
    assert.equal(instance.getCurrentStep(), 2);
    assert.equal(codeFieldErr.textContent, 'Mã đã tồn tại trên hệ thống!');

    // Once unique, Step 2 advances cleanly to Step 3
    validateResponse = { ok: true, status: 200, json: async () => ({ ok: true, fieldErrors: {} }) };
    await primaryBtn.dispatch('click', { preventDefault() {} });
    assert.equal(instance.getCurrentStep(), 3);
    assert.equal(primaryBtn.type, 'submit');
    assert.equal(primaryBtn.textContent, 'Lưu sản phẩm');

    // Unverified URL in MediaAlbumUploader (event.defaultPrevented = true) skips AJAX and stays on Step 3
    await form.dispatch('submit', { defaultPrevented: true, preventDefault() {} });
    assert.equal(fetchCalls, 0);
    assert.equal(instance.getCurrentStep(), 3);

    // Duplicate code error via AJAX jumps to Step 2 and preserves selections & files
    let prevented = false;
    await form.dispatch('submit', { defaultPrevented: false, preventDefault: () => { prevented = true; } });
    assert.equal(prevented, true);
    assert.equal(fetchCalls, 1);
    assert.equal(redirectedTo, '');
    assert.equal(instance.getCurrentStep(), 2);
    assert.equal(primaryBtn.type, 'button');
    assert.equal(errorBanner.classList.contains('hidden'), false);
    assert.equal(errorText.textContent, 'Mã sản phẩm [SP-POLO-01] đã tồn tại!');
    assert.equal(codeFieldErr.textContent, 'Mã đã tồn tại');
    assert.equal(categoryInput.value, '10');
    assert.equal(collectionInput.value, '7');
    assert.equal(filesInput.value, 'p1.png');

    // Success saves flash and redirects
    nextResponse = {
        ok: true,
        status: 200,
        json: async () => ({
            ok: true,
            message: 'Thêm mới sản phẩm [SP-POLO-02] thành công!',
            redirectUrl: '/admin/san-pham/hien-thi'
        })
    };
    await form.dispatch('submit', { defaultPrevented: false, preventDefault: () => {} });
    assert.equal(redirectedTo, '/admin/san-pham/hien-thi');
    assert.equal(storage.get(productAddModal.FLASH_KEY), 'Thêm mới sản phẩm [SP-POLO-02] thành công!');

    instance.resetAll();
    assert.equal(clearedMedia, 1);
    assert.equal(categoryBreadcrumb.classList.contains('hidden'), true);
});

test('ProductListInteractions filters via category/collection dialogs, keeps zoom triggers clickable, and navigates row click to SKU page', () => {
    const productListInteractions = require('../../main/resources/static/js/product-list-interactions.js');

    let submitCount = 0;
    const filterForm = createProductMockEl();
    filterForm.submit = () => { submitCount++; };

    const catInput = createProductMockEl({ id: 'filterMaDanhMucId', value: '' });
    const colInput = createProductMockEl({ id: 'filterMaBoSuuTapId', value: '' });
    const openCatBtn = createProductMockEl();
    const openColBtn = createProductMockEl();
    const closeCatBtn = createProductMockEl();
    const closeColBtn = createProductMockEl();
    const catLabel = createProductMockEl({ textContent: 'Tất cả chuyên mục' });
    const colLabel = createProductMockEl({ textContent: 'Tất cả bộ sưu tập' });

    const catSearch = createProductMockEl();
    const catEmpty = createProductMockEl({ className: 'hidden' });
    const catBreadcrumb = createProductMockEl({ className: 'hidden' });
    const catBreadcrumbText = createProductMockEl();
    const catClear = createProductMockEl();
    const toggle1 = createProductMockEl({ dataset: { categoryId: '1' }, attrs: { 'aria-expanded': 'false' } });
    const node1 = createProductMockEl({ dataset: { categoryId: '1', parentId: '', level: '1', searchText: 'Áo Nam' } });
    node1.querySelector = s => s === '[data-filter-category-toggle]' ? toggle1 : null;
    const path10 = createProductMockEl({ className: 'hidden' });
    const node10 = createProductMockEl({ className: 'hidden', dataset: { categoryId: '10', parentId: '1', level: '2', searchText: 'Áo Polo Áo Nam › Áo Polo' } });
    node10.querySelector = s => s === '[data-category-path]' ? path10 : null;
    const catAllOpt = createProductMockEl({ dataset: { categoryId: '', categoryLabel: 'Tất cả chuyên mục' } });
    const catOpt10 = createProductMockEl({ dataset: { categoryId: '10', categoryLabel: 'Áo Nam › Áo Polo' } });

    const colSearch = createProductMockEl();
    const colEmpty = createProductMockEl({ className: 'hidden' });
    const colAllOpt = createProductMockEl({ dataset: { collectionId: '', collectionLabel: 'Tất cả bộ sưu tập', searchText: 'tất cả bộ sưu tập' } });
    const colSummerOpt = createProductMockEl({ dataset: { collectionId: '7', collectionLabel: 'BST Hè 2026', searchText: 'BST Hè 2026 bst-he-2026' } });

    const catDialog = createProductMockEl({ id: 'productFilterCategoryDialog' });
    catDialog.open = false;
    catDialog.showModal = () => { catDialog.open = true; };
    catDialog.close = () => { catDialog.open = false; };
    catDialog.querySelector = s => ({
        '[data-filter-category-search]': catSearch,
        '[data-filter-category-empty]': catEmpty,
        '[data-filter-category-breadcrumb]': catBreadcrumb,
        '[data-filter-category-breadcrumb-text]': catBreadcrumbText,
        '[data-filter-category-clear]': catClear
    }[s] || null);
    catDialog.querySelectorAll = s => ({
        '[data-filter-category-node]': [node1, node10],
        '[data-filter-category-toggle]': [toggle1],
        '[data-filter-category-option]': [catAllOpt, catOpt10]
    }[s] || []);

    const colDialog = createProductMockEl({ id: 'productFilterCollectionDialog' });
    colDialog.open = false;
    colDialog.showModal = () => { colDialog.open = true; };
    colDialog.close = () => { colDialog.open = false; };
    colDialog.querySelector = s => ({
        '[data-filter-collection-search]': colSearch,
        '[data-filter-collection-empty]': colEmpty
    }[s] || null);
    colDialog.querySelectorAll = s => ({
        '[data-filter-collection-option]': [colAllOpt, colSummerOpt]
    }[s] || []);

    const byId = {
        boLocContent: filterForm,
        filterMaDanhMucId: catInput,
        filterMaBoSuuTapId: colInput,
        productFilterCategoryDialog: catDialog,
        productFilterCollectionDialog: colDialog
    };
    const docListeners = new Map();
    const mockDoc = {
        getElementById: id => byId[id] || null,
        querySelector: s => ({
            '[data-open-filter-category-dialog]': openCatBtn,
            '[data-filter-category-label]': catLabel,
            '[data-open-filter-collection-dialog]': openColBtn,
            '[data-filter-collection-label]': colLabel
        }[s] || null),
        querySelectorAll: s => ({
            '[data-close-filter-category-dialog]': [closeCatBtn],
            '[data-close-filter-collection-dialog]': [closeColBtn]
        }[s] || []),
        addEventListener: (type, fn) => {
            if (!docListeners.has(type)) docListeners.set(type, []);
            docListeners.get(type).push(fn);
        }
    };
    const dispatchDoc = async (type, event) => {
        for (const fn of docListeners.get(type) || []) await fn(event);
    };

    const assigned = [];
    const opened = [];
    let selectionText = '';
    const mockWin = {
        location: { assign: url => assigned.push(url) },
        open: (url, target) => opened.push({ url, target }),
        getSelection: () => ({ toString: () => selectionText })
    };

    productListInteractions.create(mockDoc, mockWin);

    // 1. Category filter dialog: open -> search -> select child -> closes + submits; clear resets + submits
    openCatBtn.dispatch('click');
    assert.equal(catDialog.open, true);
    catSearch.value = 'polo';
    catSearch.dispatch('input');
    assert.equal(node10.classList.contains('hidden'), false);
    assert.equal(node1.classList.contains('hidden'), false);
    catOpt10.dispatch('click');
    assert.equal(catDialog.open, false);
    assert.equal(catInput.value, '10');
    assert.equal(catLabel.textContent, 'Áo Nam › Áo Polo');
    assert.equal(openCatBtn.classList.contains('is-active'), true);
    assert.equal(submitCount, 1);

    catClear.dispatch('click');
    assert.equal(catInput.value, '');
    assert.equal(catLabel.textContent, 'Tất cả chuyên mục');
    assert.equal(submitCount, 2);

    // 2. Collection filter dialog: clicking zoom thumbnail leaves collection & dialog untouched; clicking card submits
    openColBtn.dispatch('click');
    assert.equal(colDialog.open, true);
    colSummerOpt.dispatch('click', {
        target: { closest: s => s === '[data-image-gallery-trigger]' ? {} : null }
    });
    assert.equal(colDialog.open, true);
    assert.equal(colInput.value, '');
    assert.equal(submitCount, 2);

    colSummerOpt.dispatch('click', { target: { closest: () => null } });
    assert.equal(colDialog.open, false);
    assert.equal(colInput.value, '7');
    assert.equal(colLabel.textContent, 'BST Hè 2026');
    assert.equal(openColBtn.classList.contains('is-active'), true);
    assert.equal(submitCount, 3);

    // 3. Clicking row navigates to SKU URL; interactive controls & text selection do not
    const skuRow = { dataset: { skuUrl: '/admin/bien-the/hien-thi?maSanPhamId=2569' } };
    dispatchDoc('click', {
        button: 0,
        defaultPrevented: false,
        target: {
            closest: s => s === 'tr[data-sku-url]' ? skuRow : null
        }
    });
    assert.deepEqual(assigned, ['/admin/bien-the/hien-thi?maSanPhamId=2569']);

    dispatchDoc('click', {
        button: 0,
        ctrlKey: true,
        defaultPrevented: false,
        target: {
            closest: s => s === 'tr[data-sku-url]' ? skuRow : null
        }
    });
    assert.deepEqual(opened, [{ url: '/admin/bien-the/hien-thi?maSanPhamId=2569', target: '_blank' }]);

    dispatchDoc('click', {
        button: 0,
        defaultPrevented: false,
        target: {
            closest: s => s.includes('a') ? {} : (s === 'tr[data-sku-url]' ? skuRow : null)
        }
    });
    assert.equal(assigned.length, 1);

    selectionText = 'Copied text';
    dispatchDoc('click', {
        button: 0,
        defaultPrevented: false,
        target: {
            closest: s => s === 'tr[data-sku-url]' ? skuRow : null
        }
    });
    assert.equal(assigned.length, 1);
});

test('ProductListInteractions toggles featured star via POST JSON without triggering row navigation', async () => {
    const productListInteractions = require('../../main/resources/static/js/product-list-interactions.js');

    const starIcon = { className: 'fa-regular fa-star' };
    const featuredBtn = createProductMockEl({
        dataset: {
            featuredUrl: '/admin/san-pham/api/noi-bat',
            productId: '42',
            productName: 'Áo Polo Star'
        },
        className: 'product-featured-star',
        attrs: { 'aria-pressed': 'false' }
    });
    featuredBtn.querySelector = s => s === '[data-featured-icon]' ? starIcon : null;
    const announcement = { textContent: '' };
    const featuredCountEl = { textContent: '38' };

    const docListeners = new Map();
    const mockDoc = {
        getElementById: id => id === 'productStatusAnnouncement' ? announcement : null,
        querySelector: s => s === '[data-featured-count]' ? featuredCountEl : null,
        querySelectorAll: () => [],
        addEventListener: (type, fn) => {
            if (!docListeners.has(type)) docListeners.set(type, []);
            docListeners.get(type).push(fn);
        }
    };

    const assigned = [];
    let fetchReq = null;
    const mockWin = {
        location: { assign: url => assigned.push(url) },
        getSelection: () => ({ toString: () => '' }),
        fetch: async (url, opts) => {
            fetchReq = { url, opts };
            return {
                ok: true,
                json: async () => ({ id: 42, tenSanPham: 'Áo Polo Star', noiBat: true, sanPhamNoiBat: 39 })
            };
        }
    };

    productListInteractions.create(mockDoc, mockWin);

    let prevented = false;
    for (const fn of docListeners.get('click') || []) {
        await fn({
            button: 0,
            defaultPrevented: false,
            preventDefault() { prevented = true; },
            target: {
                closest: s => s === '[data-product-featured-toggle]' ? featuredBtn : (s === 'tr[data-sku-url]' ? { dataset: { skuUrl: '/admin/bien-the/hien-thi?maSanPhamId=42' } } : null)
            }
        });
    }

    assert.equal(prevented, true);
    assert.equal(fetchReq.url, '/admin/san-pham/api/noi-bat');
    assert.equal(fetchReq.opts.method, 'POST');
    assert.deepEqual(JSON.parse(fetchReq.opts.body), { id: 42 });
    assert.equal(featuredBtn.classList.contains('is-featured'), true);
    assert.equal(featuredBtn.getAttribute('aria-pressed'), 'true');
    assert.equal(starIcon.className, 'fa-solid fa-star');
    assert.equal(featuredCountEl.textContent, '39');
    assert.match(announcement.textContent, /nổi bật/);
    assert.equal(assigned.length, 0);
});
