const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const ProductEditForm = require('../../main/resources/static/js/product-edit-form.js');

const resources = path.resolve(__dirname, '../../main/resources');
const editTemplate = fs.readFileSync(path.join(resources, 'templates/admin/san-pham/view.html'), 'utf8');

function classes(initial = '') {
    const names = new Set(initial.split(/\s+/).filter(Boolean));
    return {
        add: (...vals) => vals.forEach(v => names.add(v)),
        remove: (...vals) => vals.forEach(v => names.delete(v)),
        toggle(val, force) {
            const next = force === undefined ? !names.has(val) : Boolean(force);
            if (next) names.add(val);
            else names.delete(val);
            return next;
        },
        contains: val => names.has(val)
    };
}

function mockEl(initial = {}) {
    const listeners = new Map();
    const attrs = new Map(Object.entries(initial.attrs || {}));
    return {
        id: initial.id || '',
        value: initial.value ?? '',
        src: initial.src ?? '',
        alt: initial.alt ?? '',
        textContent: initial.textContent ?? '',
        dataset: { ...(initial.dataset || {}) },
        classList: classes(initial.className || ''),
        focused: false,
        open: Boolean(initial.open),
        addEventListener(type, fn) {
            if (!listeners.has(type)) listeners.set(type, []);
            listeners.get(type).push(fn);
        },
        dispatch(type, event = {}) {
            const evt = {
                defaultPrevented: false,
                preventDefault() { this.defaultPrevented = true; },
                stopPropagation() {},
                ...event
            };
            for (const fn of listeners.get(type) || []) fn(evt);
            return evt;
        },
        setAttribute: (k, v) => attrs.set(k, String(v)),
        removeAttribute(k) { attrs.delete(k); },
        getAttribute: k => attrs.get(k) ?? null,
        focus() { this.focused = true; },
        showModal() { this.open = true; },
        close() { this.open = false; },
        querySelector: initial.querySelector || (() => null),
        querySelectorAll: initial.querySelectorAll || (() => [])
    };
}

test('product edit page uses Shopify-style 8fr/4fr Admin Centre grid, top save CTA, and dialog pickers', () => {
    assert.match(editTemplate, /<th:block th:replace="~\{admin\/fragments\/admin-centre-shell :: styles\}"><\/th:block>/);
    assert.match(editTemplate, /<th:block th:replace="~\{admin\/fragments\/admin-centre-shell :: layout\(~\{::productDetailContent\}, 'san-pham'\)\}">/);
    assert.match(editTemplate, /<th:block th:fragment="productDetailContent">/);
    assert.doesNotMatch(editTemplate, /menu-quan-tri|Top Announcement Bar|lg:pl-64|lg:grid-cols-12/);
    assert.match(editTemplate, /\.product-detail-grid\s*\{[^}]*grid-template-columns:\s*minmax\(0,\s*8fr\)\s+minmax\(300px,\s*4fr\);/s);
    assert.match(editTemplate, /\.product-detail-header\s*\{[^}]*position:\s*sticky;/s);
    assert.match(editTemplate, /<button type="submit" form="productEditForm" class="btn-navy/);
    assert.equal((editTemplate.match(/type="submit"/g) || []).length, 1, 'exactly one submit button on product edit page');
    assert.doesNotMatch(editTemplate, /product-size-guide|huongDanChonSize|action="\/admin\/san-pham\/upload-anh"|Tải ảnh lên Album/);
    assert.doesNotMatch(editTemplate, /Sản phẩm này chưa có hình ảnh nào/, 'no redundant empty dashed box stacked above dropzone');

    const editStart = editTemplate.indexOf('<form id="productEditForm"');
    const editEnd = editTemplate.indexOf('</form>', editStart);
    const editForm = editTemplate.slice(editStart, editEnd);
    assert.ok(editStart >= 0 && editEnd > editStart);
    assert.match(editForm, /enctype="multipart\/form-data"/);
    assert.doesNotMatch(editForm, /th:field="\*\{giaCoBan\}"|th:field="\*\{chatLieu\}"|th:field="\*\{formDang\}"|th:field="\*\{huongDanChonSize\}"/);
    for (const field of ['id', 'maDanhMucId', 'maBoSuuTapId', 'tenSanPham', 'maSanPham', 'duongDanSlug', 'moTaChiTiet']) {
        assert.ok(editForm.includes(`th:field="*{${field}}"`), `edit form binds ${field}`);
    }
    assert.match(editForm, /name="_kichHoat" value="on"/);
    assert.match(editForm, /name="_noiBat" value="on"/);
    assert.match(editForm, /id="productEditActive"/);
    assert.match(editForm, /id="productEditFeatured"/);
    assert.match(editForm, /<button type="button"[^>]*data-selected-collection-thumb/);
    assert.match(editTemplate, /th:href="\$\{sanPhamReturnUrl != null \? sanPhamReturnUrl : '\/admin\/san-pham\/hien-thi'\}"[\s\S]*?data-product-back-to-list/);
    assert.match(editTemplate, /th:href="@\{\/admin\/bien-the\/hien-thi\(maSanPhamId=\$\{sanPham\.id\}, returnUrl=\$\{currentProductViewUrl != null \? currentProductViewUrl : '\/admin\/san-pham\/view\?id=' \+ sanPham\.id\}\)\}"/);
    assert.match(editForm, /name="returnUrl" th:value="\$\{sanPhamReturnUrl\}"/);
    assert.match(editForm, /admin\/fragments\/media-album-uploader :: uploader\('productDetailMedia', 'filesAnhProductView', 'duongDanAnhUrlProductView'/);
    assert.match(editForm, /data-saved-image-grid[\s\S]*?data-saved-image-action="cover"[\s\S]*?data-saved-image-action="move"[\s\S]*?data-saved-image-action="delete"/);
    assert.doesNotMatch(editTemplate, /\/admin\/san-pham\/chon-anh-dai-dien|\/admin\/san-pham\/doi-thu-tu-anh|\/admin\/san-pham\/xoa-anh/);
    assert.match(editTemplate, /id="productCategoryDialog"[\s\S]*?data-category-breadcrumb[\s\S]*?data-category-node/);
    assert.match(editTemplate, /id="productCollectionDialog"[\s\S]*?data-image-gallery-trigger[\s\S]*?bst\.hinhBannerUrl/);
    assert.match(editForm, /data-regenerate-slug/);

    assert.match(editTemplate, /data-image-gallery-trigger[\s\S]*?data-gallery-item/);
    assert.ok(editTemplate.includes('product-edit-form.js?v=5'));
    const inlineScripts = [...editTemplate.matchAll(/<script>([\s\S]*?)<\/script>/g)];
    assert.ok(inlineScripts.length >= 1);
    for (const [, code] of inlineScripts) assert.doesNotThrow(() => new Function(code));
});

test('ProductEditForm opens dialog pickers, updates summary cards, regenerates slug on demand, and validates fields', () => {
    const errorBanner = mockEl({ className: 'hidden' });
    const errorText = mockEl();
    const catErr = mockEl({ className: 'hidden', dataset: { clientFieldError: 'maDanhMucId' } });
    const nameErr = mockEl({ className: 'hidden', dataset: { clientFieldError: 'tenSanPham' } });
    const slugErr = mockEl({ className: 'hidden', dataset: { clientFieldError: 'duongDanSlug' } });
    const codeErr = mockEl({ className: 'hidden', dataset: { clientFieldError: 'maSanPham' } });
    const descErr = mockEl({ className: 'hidden', dataset: { clientFieldError: 'moTaChiTiet' } });

    const catInput = mockEl({ id: 'inputDanhMucEdit', value: '10' });
    const colInput = mockEl({ id: 'inputBoSuuTapEdit', value: '5' });
    const openCatBtn = mockEl();
    const closeCatBtn = mockEl();
    const openColBtn = mockEl();
    const closeColBtn = mockEl();
    const catLabel = mockEl();
    const colLabel = mockEl();
    const colSlug = mockEl();
    const thumbImg = mockEl({ className: 'hidden' });
    const thumbPlaceholder = mockEl();
    const colThumb = mockEl({
        querySelector: s => ({ img: thumbImg, '[data-collection-thumb-placeholder]': thumbPlaceholder }[s] || null)
    });

    const catSearch = mockEl();
    const catBreadcrumb = mockEl({ className: 'hidden' });
    const catBreadcrumbText = mockEl();
    const catClear = mockEl();
    const catEmpty = mockEl({ className: 'hidden' });
    const toggle1 = mockEl({ dataset: { categoryId: '1' }, attrs: { 'aria-expanded': 'false' } });
    const node1 = mockEl({ dataset: { categoryId: '1', parentId: '', level: '1', searchText: 'Áo Nam' }, querySelector: s => s === '[data-category-toggle]' ? toggle1 : null });
    const path10 = mockEl({ className: 'hidden' });
    const node10 = mockEl({ className: 'hidden', dataset: { categoryId: '10', parentId: '1', level: '2', searchText: 'Áo Polo Áo Nam › Áo Polo' }, querySelector: s => s === '[data-category-path]' ? path10 : null });
    const opt1 = mockEl({ dataset: { categoryId: '1', categoryLabel: 'Áo Nam' } });
    const opt10 = mockEl({ dataset: { categoryId: '10', categoryLabel: 'Áo Nam › Áo Polo' } });

    const colSearch = mockEl();
    const colEmpty = mockEl({ className: 'hidden' });
    const colNone = mockEl({ dataset: { collectionId: '', collectionLabel: 'Không gắn bộ sưu tập', collectionSlug: '', collectionBanner: '', searchText: 'không gắn bộ sưu tập' } });
    const colSummer = mockEl({ dataset: { collectionId: '5', collectionLabel: 'BST Thu Đông', collectionSlug: 'thu-dong', collectionBanner: '/img/td.jpg', searchText: 'BST Thu Đông' } });

    const categoryDialog = mockEl({
        id: 'productCategoryDialog',
        querySelector: s => ({
            '[data-category-search]': catSearch,
            '[data-category-breadcrumb]': catBreadcrumb,
            '[data-category-breadcrumb-text]': catBreadcrumbText,
            '[data-category-clear]': catClear,
            '[data-category-empty]': catEmpty
        }[s] || null),
        querySelectorAll: s => ({
            '[data-category-node]': [node1, node10],
            '[data-category-toggle]': [toggle1],
            '[data-category-option]': [opt1, opt10]
        }[s] || [])
    });

    const collectionDialog = mockEl({
        id: 'productCollectionDialog',
        querySelector: s => ({
            '[data-collection-search]': colSearch,
            '[data-collection-empty]': colEmpty
        }[s] || null),
        querySelectorAll: s => ({
            '[data-collection-option]': [colNone, colSummer]
        }[s] || [])
    });

    const nameInput = mockEl({ id: 'tenSanPhamInput', value: 'Áo Polo Mới' });
    const slugInput = mockEl({ id: 'duongDanSlugInput', value: 'slug-seo-cu' });
    const codeInput = mockEl({ id: 'maSanPhamInput', value: 'SP-01' });
    const descInput = mockEl({ id: 'moTaChiTietInput', value: 'Mô tả chi tiết sản phẩm đầy đủ' });
    const regenBtn = mockEl();
    const descCounter = mockEl();

    const form = mockEl({
        querySelector: s => ({ '[data-regenerate-slug]': regenBtn, '[data-desc-counter]': descCounter }[s] || null)
    });

    const byId = {
        productCategoryDialog: categoryDialog,
        productCollectionDialog: collectionDialog,
        inputDanhMucEdit: catInput,
        inputBoSuuTapEdit: colInput,
        tenSanPhamInput: nameInput,
        duongDanSlugInput: slugInput,
        maSanPhamInput: codeInput,
        moTaChiTietInput: descInput
    };

    const mockDoc = {
        getElementById: id => byId[id] || null,
        querySelector: s => ({
            '[data-edit-error-banner]': errorBanner,
            '[data-edit-error-text]': errorText,
            '[data-open-category-dialog]': openCatBtn,
            '[data-open-collection-dialog]': openColBtn,
            '[data-selected-category-label]': catLabel,
            '[data-selected-collection-label]': colLabel,
            '[data-selected-collection-slug]': colSlug,
            '[data-selected-collection-thumb]': colThumb
        }[s] || null),
        querySelectorAll: s => ({
            '[data-client-field-error]': [catErr, nameErr, slugErr, codeErr, descErr],
            '[data-close-category-dialog]': [closeCatBtn],
            '[data-close-collection-dialog]': [closeColBtn]
        }[s] || [])
    };

    const instance = ProductEditForm.create(form, { document: mockDoc });

    // Initial persisted category & collection pre-populate dialog + summary cards
    assert.equal(node10.classList.contains('hidden'), false);
    assert.equal(toggle1.getAttribute('aria-expanded'), 'true');
    assert.equal(catLabel.textContent, 'Áo Nam › Áo Polo');
    assert.equal(colLabel.textContent, 'BST Thu Đông');
    assert.equal(colSlug.textContent, '/thu-dong');
    assert.equal(thumbImg.src, '/img/td.jpg');
    assert.equal(thumbImg.classList.contains('hidden'), false);
    assert.equal(colThumb.disabled, false);
    assert.equal(colThumb.classList.contains('is-zoomable'), true);
    assert.equal(colThumb.getAttribute('data-image-gallery-trigger'), '');
    assert.equal(colThumb.getAttribute('data-gallery-src'), '/img/td.jpg');
    assert.equal(colThumb.getAttribute('data-gallery-title'), 'BST Thu Đông');

    // Open category dialog -> pick root -> updates summary & closes dialog
    openCatBtn.dispatch('click');
    assert.equal(categoryDialog.open, true);
    opt1.dispatch('click');
    assert.equal(categoryDialog.open, false);
    assert.equal(catInput.value, '1');
    assert.equal(catLabel.textContent, 'Áo Nam');

    // Open collection dialog -> zoom thumbnail does NOT select or close dialog -> clear updates summary thumb & closes dialog
    openColBtn.dispatch('click');
    assert.equal(collectionDialog.open, true);
    colSummer.dispatch('click', {
        target: { closest: selector => selector === '[data-image-gallery-trigger]' ? {} : null }
    });
    assert.equal(collectionDialog.open, true);
    assert.equal(colInput.value, '5');
    colNone.dispatch('click');
    assert.equal(collectionDialog.open, false);
    assert.equal(colInput.value, '');
    assert.equal(colLabel.textContent, 'Không gắn bộ sưu tập');
    assert.equal(thumbImg.classList.contains('hidden'), true);
    assert.equal(colThumb.disabled, true);
    assert.equal(colThumb.classList.contains('is-zoomable'), false);
    assert.equal(colThumb.getAttribute('data-image-gallery-trigger'), null);
    assert.equal(colThumb.getAttribute('data-gallery-src'), null);

    // Editing name preserves existing SEO slug until explicit regenerate click
    nameInput.value = 'Áo Polo Excool Mát Lạnh';
    nameInput.dispatch('input');
    assert.equal(slugInput.value, 'slug-seo-cu');
    regenBtn.dispatch('click');
    assert.equal(slugInput.value, 'ao-polo-excool-mat-lanh');

    // Invalid code blocks submit with inline error; fixing allows submit
    codeInput.value = 'x';
    const badSubmit = form.dispatch('submit');
    assert.equal(badSubmit.defaultPrevented, true);
    assert.equal(errorBanner.classList.contains('hidden'), false);
    assert.match(codeErr.textContent, /3 đến 50/);

    codeInput.value = 'SP-01-EDIT';
    codeInput.dispatch('input');
    assert.equal(codeErr.textContent, '');
    const goodSubmit = form.dispatch('submit');
    assert.equal(goodSubmit.defaultPrevented, false);
    assert.equal(instance.validateAll(), true);
});

test('ProductEditForm updates saved images via AJAX (cover, move, delete) without reloading the page', async () => {
    const savedStatus = mockEl({ className: 'hidden' });
    const savedCount = mockEl({ textContent: '2 ảnh' });
    const savedGrid = mockEl({
        dataset: { productId: '7', productName: 'Áo Polo' }
    });
    const fetchCalls = [];
    let confirmResult = false;

    const form = mockEl();
    const mockDoc = {
        getElementById: () => null,
        querySelector: s => ({
            '[data-saved-image-grid]': savedGrid,
            '[data-saved-image-count]': savedCount,
            '[data-saved-image-status]': savedStatus
        }[s] || null),
        querySelectorAll: () => []
    };

    ProductEditForm.create(form, {
        document: mockDoc,
        confirm: () => confirmResult,
        fetch: async (url, opts) => {
            fetchCalls.push({ url, method: opts.method, body: opts.body.toString() });
            return {
                ok: true,
                json: async () => ({
                    success: true,
                    message: 'Đã cập nhật hình ảnh!',
                    danhSachHinhAnh: [{ id: 12, duongDanAnh: '/img/2.jpg', laAnhDaiDien: true }]
                })
            };
        }
    });

    const flushAsync = () => new Promise(resolve => setTimeout(resolve, 0));

    savedGrid.dispatch('click', {
        target: { closest: s => s === '[data-saved-image-action]' ? { dataset: { savedImageAction: 'cover', imageId: '12' } } : null }
    });
    await flushAsync();
    assert.equal(fetchCalls.length, 1);
    assert.equal(fetchCalls[0].url, '/admin/san-pham/api/chon-anh-dai-dien');
    assert.equal(savedCount.textContent, '1 ảnh');
    assert.equal(savedStatus.textContent, 'Đã cập nhật hình ảnh!');

    savedGrid.dispatch('click', {
        target: { closest: s => s === '[data-saved-image-action]' ? { dataset: { savedImageAction: 'delete', imageId: '12' } } : null }
    });
    await flushAsync();
    assert.equal(fetchCalls.length, 1, 'cancelled confirm skips delete call');

    confirmResult = true;
    savedGrid.dispatch('click', {
        target: { closest: s => s === '[data-saved-image-action]' ? { dataset: { savedImageAction: 'move', imageId: '12', direction: 'trai' } } : null }
    });
    await flushAsync();
    assert.equal(fetchCalls[1].url, '/admin/san-pham/api/doi-thu-tu-anh');
    assert.match(fetchCalls[1].body, /huongDi=trai/);
});
