const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const SkuListFilter = require('../../main/resources/static/js/sku-list-filter.js');

const resources = path.resolve(__dirname, '../../main/resources');
const filterScript = fs.readFileSync(path.join(resources, 'static/js/sku-list-filter.js'), 'utf8');

test('attribute summary names dynamic groups and clips the trigger text', () => {
    const summary = SkuListFilter.attributeSummary([
        { attribute: 'Màu sắc', value: 'Đen' },
        { attribute: 'Kích thước', value: 'M' },
        { attribute: 'Chất liệu', value: 'Cotton hữu cơ' }
    ]);

    assert.equal(summary, 'Màu sắc: Đen · Kích thước: M · Chất liệu: Cotton hữu cơ');
    const clipped = SkuListFilter.clipSummary(summary, 26);
    assert.equal(Array.from(clipped).length, 26);
    assert.ok(clipped.endsWith('…'));
    assert.equal(SkuListFilter.clipSummary('Màu sắc: Đen'), 'Màu sắc: Đen');
});

test('reset state clears product, option IDs, and the text query', () => {
    assert.deepEqual(SkuListFilter.resetState(), { productId: '', optionIds: [], query: '' });
    assert.ok(filterScript.includes("query.value = cleared.query"));
    assert.ok(filterScript.includes("optionInputs.replaceChildren()"));
    assert.ok(filterScript.includes("productDialog.close()"));
    assert.ok(filterScript.includes("attributeDialog.close()"));
});

test('product and attribute apply commit filters before submitting; cancel only closes', () => {
    const productApplyStart = filterScript.indexOf("productDialog.querySelector('[data-filter-product-apply]')");
    const productApplyEnd = filterScript.indexOf("attributeDialog.querySelectorAll('[data-filter-option-search]')", productApplyStart);
    const productApply = filterScript.slice(productApplyStart, productApplyEnd);
    assert.match(productApply, /productId\.value = selected\?\.value \|\| '';\s*renderProductLabel\(\);\s*productDialog\.close\(\);\s*filterForm\.requestSubmit\(\);/);

    const attributeApplyStart = filterScript.indexOf("attributeDialog.querySelector('[data-filter-attribute-apply]')");
    const attributeApplyEnd = filterScript.indexOf("rootElement.querySelectorAll('[data-filter-dialog-close]')", attributeApplyStart);
    const attributeApply = filterScript.slice(attributeApplyStart, attributeApplyEnd);
    assert.match(attributeApply, /optionInputs\.replaceChildren\(\);[\s\S]*?optionInputs\.appendChild\(input\);[\s\S]*?renderAttributeLabel\(selected\);\s*attributeDialog\.close\(\);\s*filterForm\.requestSubmit\(\);/);

    const closeHandlerEnd = filterScript.indexOf("rootElement.querySelector('[data-filter-reset]')");
    const closeHandler = filterScript.slice(attributeApplyEnd, closeHandlerEnd);
    assert.match(closeHandler, /button\.closest\('dialog'\)\?\.close\(\)/);
    assert.doesNotMatch(closeHandler, /requestSubmit|\.submit\(/);
});

test('SKU list exposes only the three requested filter controls and isolated dialogs', () => {
    const template = fs.readFileSync(path.join(resources, 'templates/admin/bien-the/hien-thi.html'), 'utf8');
    const filterStart = template.indexOf('data-sku-list-filter');
    const filterEnd = template.indexOf('<!-- Thanh Thao Tác Hàng Loạt', filterStart);
    const filterMarkup = template.slice(filterStart, filterEnd);

    assert.equal((filterMarkup.match(/data-filter-product-trigger|data-filter-attribute-trigger|data-filter-query/g) || []).length, 3);
    assert.ok(filterMarkup.includes('Tất cả sản phẩm'));
    assert.ok(filterMarkup.includes('data-filter-product-card'));
    assert.ok(filterMarkup.includes('data-filter-product-search'));
    assert.ok(filterMarkup.includes('data-filter-attribute-dialog'));
    assert.ok(filterMarkup.includes("th:name=\"${'skuFilterAttribute-' + thuocTinh.id}\""));
    assert.ok(filterMarkup.includes('th:value="${catalogOption.option.id}"'));
    assert.ok(filterMarkup.includes('action="/admin/bien-the/hien-thi" method="get"'));
    assert.ok(template.includes('data-sku-back-to-products'));
    assert.match(template, /th:if="\$\{sanPhamReturnUrl != null\}"[\s\S]*?data-sku-back-to-products/);
    assert.ok(filterMarkup.includes('<input type="hidden" th:if="${sanPhamReturnUrl != null}" name="returnUrl" th:value="${sanPhamReturnUrl}">'));
    assert.ok(filterMarkup.includes('<input type="hidden" th:if="${sanPhamReturnUrl != null and sanPhamOriginId != null}" name="originSanPhamId" th:value="${sanPhamOriginId}">'));
    assert.ok(template.includes('name="originSanPhamId" th:value="${sanPhamOriginId}"'));
    assert.ok(template.includes('th:href="@{/admin/bien-the/view(id=${bt.id}, backUrl=${currentSkuListUrl})}"'));
    assert.ok(template.includes("payload.danhSachBienThe.every(item => String(item.maSanPhamId) === originId)"));
    assert.ok(template.includes('/js/sku-list-filter.js(v=2)'));
    assert.ok(filterMarkup.includes('<button type="submit"'));
    assert.ok(filterMarkup.includes('<span>Lọc</span>'));
    assert.ok(!filterMarkup.includes('name="maMauSacId"'));
    assert.ok(!filterMarkup.includes('name="maKichThuocId"'));
    assert.ok(!filterMarkup.includes('id="skuWizardStep1"'));
    assert.ok(!filterMarkup.includes('id="skuWizardStep2"'));
    assert.ok(filterMarkup.includes('data-filter-reset'));
    assert.ok(filterScript.includes('attributeTrigger.title = fullSummary'));
    assert.ok(filterScript.includes('Thuộc tính đã chọn: ${fullSummary}'));
});

test('filter dialogs center in the viewport and keep content inside scrollable bounds', () => {
    const template = fs.readFileSync(path.join(resources, 'templates/admin/bien-the/hien-thi.html'), 'utf8');
    const dialogStyleStart = template.indexOf('.sku-filter-dialog {');
    const dialogStyleEnd = template.indexOf('.sku-filter-dialog[open]', dialogStyleStart);
    const dialogStyles = template.slice(dialogStyleStart, dialogStyleEnd);

    assert.match(dialogStyles, /position:\s*fixed/);
    assert.match(dialogStyles, /inset:\s*50% auto auto 50%/);
    assert.match(dialogStyles, /transform:\s*translate\(-50%, -50%\)/);
    assert.match(dialogStyles, /max-height:\s*calc\(100vh - 32px\)/);
    assert.match(dialogStyles, /max-height:\s*calc\(100dvh - 32px\)/);
    assert.match(dialogStyles, /overflow:\s*hidden/);
    assert.ok(template.includes('.sku-filter-dialog-body { min-height: 0; flex: 1 1 auto; padding: 16px 18px; overflow-y: auto; }'));

    const mobileStart = template.indexOf('@media (max-width: 700px)');
    const mobileEnd = template.indexOf('@media (max-width: 420px)', mobileStart);
    const mobileStyles = template.slice(mobileStart, mobileEnd);
    assert.match(mobileStyles, /width:\s*calc\(100vw - 16px\)/);
    assert.match(mobileStyles, /max-height:\s*calc\(100vh - 16px\)/);
    assert.match(mobileStyles, /max-height:\s*calc\(100dvh - 16px\)/);
});

test('product-filter and SKU-detail close controls are borderless, named, and keyboard-visible', () => {
    const template = fs.readFileSync(path.join(resources, 'templates/admin/bien-the/hien-thi.html'), 'utf8');
    const filterClose = template.match(/\.sku-filter-dialog-close\s*\{([^}]+)\}/)?.[1] || '';
    const attributeClose = template.match(/\.sku-attribute-dialog-close\s*\{([^}]+)\}/)?.[1] || '';

    assert.match(filterClose, /border:\s*0/);
    assert.match(filterClose, /background:\s*transparent/);
    assert.match(attributeClose, /border:\s*0/);
    assert.match(attributeClose, /background:\s*transparent/);
    assert.match(template, /\.sku-filter-dialog-close:focus-visible,[\s\S]*?\.sku-attribute-dialog-close:focus-visible\s*\{[^}]*outline:\s*3px solid/s);
    assert.match(template, /class="sku-filter-dialog-close" aria-label="Đóng chọn sản phẩm"/);
    assert.match(template, /class="sku-attribute-dialog-close" data-sku-attribute-close\s+aria-label="Đóng chi tiết thuộc tính"/);
});

test('pagination retains product, dynamic values, text query, and current status', () => {
    const template = fs.readFileSync(path.join(resources, 'templates/admin/bien-the/hien-thi.html'), 'utf8');
    const controller = fs.readFileSync(path.join(resources, '../java/vn/fpoly/simplain/controller/BienTheSanPhamController.java'), 'utf8');

    assert.ok(template.includes('th:href="${previousPageUrl}"'));
    assert.ok(template.includes('th:href="${nextPageUrl}"'));
    assert.ok(controller.includes('link.queryParam("tuKhoa", tuKhoa)'));
    assert.ok(controller.includes('queryParam("size", size)'));
    assert.ok(controller.includes('link.queryParam("maSanPhamId", maSanPhamId)'));
    assert.ok(controller.includes('selectedOptionIds.forEach(optionId -> link.queryParam("thuocTinhOptionLoc", optionId))'));
    assert.ok(controller.includes('link.queryParam("kichHoat", kichHoat)'));
});

test('catalog option filters run in both paged JPQL queries, never on page content', () => {
    const repository = fs.readFileSync(path.join(resources, '../java/vn/fpoly/simplain/repository/BienTheSanPhamRepository.java'), 'utf8');

    assert.ok(repository.includes('SELECT COUNT(DISTINCT skuAttribute.thuocTinhBienTheGiaTri.id)'));
    assert.equal((repository.match(/skuAttribute\.thuocTinhBienTheGiaTri\.id IN :giaTriThuocTinhOptionIds/g) || []).length, 2);
    assert.ok(repository.includes('COUNT(bt)'));
    assert.ok(!repository.includes('getContent().stream()'));
});
