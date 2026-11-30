const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const SkuTableInteractions = require('../../main/resources/static/js/sku-table-interactions.js');

const resources = path.resolve(__dirname, '../../main/resources');
const template = fs.readFileSync(path.join(resources, 'templates/admin/bien-the/hien-thi.html'), 'utf8');
const interactionsScript = fs.readFileSync(path.join(resources, 'static/js/sku-table-interactions.js'), 'utf8');
const controller = fs.readFileSync(path.join(resources, '../java/vn/fpoly/simplain/controller/BienTheSanPhamController.java'), 'utf8');
const table = template.slice(template.indexOf('<table class="w-full text-left text-xs'), template.indexOf('</table>', template.indexOf('<table class="w-full text-left text-xs')));

test('responsive page sizing fits whole rows and stays in the 1..10 range', () => {
    assert.equal(SkuTableInteractions.clampPageSize(0), 1);
    assert.equal(SkuTableInteractions.clampPageSize(100), 10);
    assert.equal(SkuTableInteractions.calculatePageSize({
        viewportHeight: 900, tableTop: 300, headerHeight: 40, rowHeight: 56,
        paginationHeight: 50, totalResults: 100
    }), 8);
    assert.equal(SkuTableInteractions.calculatePageSize({
        viewportHeight: 900, tableTop: 0, headerHeight: 40, rowHeight: 56,
        paginationHeight: 50, totalResults: 3
    }), 3, 'all results that fit are shown without reserving pagination space');
    assert.equal(SkuTableInteractions.calculatePageSize({
        viewportHeight: 1200, tableTop: 0, headerHeight: 40, rowHeight: 56,
        paginationHeight: 50, totalResults: 100
    }), 10);
    assert.equal(SkuTableInteractions.calculatePageSize({
        viewportHeight: 300, tableTop: 250, headerHeight: 40, rowHeight: 56,
        paginationHeight: 50, totalResults: 100
    }), 1);
});

test('page-size URLs preserve all filters and keep the first visible record on-page', () => {
    const current = 'https://example.test/admin/bien-the/hien-thi?tuKhoa=BC-20&maSanPhamId=7&thuocTinhOptionLoc=20&kichHoat=true&page=2&size=6';
    const changed = new URL(SkuTableInteractions.buildPageSizeUrl(current, 4, 13, 6));
    assert.equal(changed.searchParams.get('tuKhoa'), 'BC-20');
    assert.equal(changed.searchParams.get('maSanPhamId'), '7');
    assert.equal(changed.searchParams.get('thuocTinhOptionLoc'), '20');
    assert.equal(changed.searchParams.get('kichHoat'), 'true');
    assert.equal(changed.searchParams.get('page'), '3');
    assert.equal(changed.searchParams.get('size'), '4');
    assert.equal(SkuTableInteractions.buildPageSizeUrl(current, 6, 13, 6), null,
        'an unchanged size never triggers a navigation/reload loop');
});

test('SKU rows use one dynamic attribute list for count/details and safe text rendering', () => {
    assert.ok(table.includes('<th class="py-3.5 px-4">Thuộc tính</th>'));
    assert.ok(!table.includes('⠿'));
    assert.ok(!table.includes('fa-ellipsis-vertical'));
    assert.ok(!table.includes('<th class="py-3.5 px-4">Màu sắc</th>'));
    assert.ok(!table.includes('<th class="py-3.5 px-4">Kích thước</th>'));
    assert.ok(table.includes("${#lists.size(bt.thuocTinhHienThi)} + ' thuộc tính'"));
    assert.ok(table.includes('th:each="attribute : ${bt.thuocTinhHienThi}"'));
    assert.ok(table.includes('th:text="${attribute.name()}"'));
    assert.ok(table.includes('th:text="${attribute.value()}"'));
    assert.ok(table.includes('aria-describedby="skuAttributeTooltip"'));
    assert.ok(!table.includes('title=${bt.thuocTinhTomTat}'));
    assert.ok(!table.includes('th:utext'));
});

test('SKU attribute details are centered, escaped, color-aware, and have an accessible clamped tooltip', () => {
    const styles = template.match(/<style>([\s\S]*?)<\/style>/)?.[1] || '';
    const dialogStyle = styles.match(/\.sku-attribute-dialog\s*\{([^}]*)\}/)?.[1] || '';
    const dialogBodyStyle = styles.match(/\.sku-attribute-dialog-body\s*\{([^}]*)\}/)?.[1] || '';
    const tooltipStyle = styles.match(/\.sku-attribute-tooltip\s*\{([^}]*)\}/)?.[1] || '';
    const colorCondition = table.match(/th:if="\$\{attribute\.colorHex\(\) != null and attribute\.colorHex\(\) matches '([^']+)'\}"/);
    const interactionsScript = fs.readFileSync(path.join(resources, 'static/js/sku-table-interactions.js'), 'utf8');

    assert.match(dialogStyle, /position:\s*fixed/);
    assert.match(dialogStyle, /inset:\s*0/);
    assert.match(dialogStyle, /margin:\s*auto/);
    assert.match(dialogStyle, /max-height:\s*min\(calc\(100dvh - 32px\), 620px\)/);
    assert.match(dialogBodyStyle, /overflow-y:\s*auto/);
    assert.match(dialogBodyStyle, /min-height:\s*0/);
    assert.match(styles, /\.sku-attribute-dialog\[open\]\s*\{\s*display:\s*flex;\s*flex-direction:\s*column;/);
    assert.match(styles, /@media \(max-width: 700px\)[\s\S]*?\.sku-attribute-dialog\s*\{[^}]*width:\s*calc\(100vw - 24px\)/);
    assert.match(styles, /\.sku-attribute-trigger:focus-visible\s*\{\s*outline:/);

    assert.ok(colorCondition, 'only supported hex values render a color swatch');
    const supportedColorHex = new RegExp(colorCondition[1]);
    for (const color of ['#abc', '#A1B2C3', '#abcd', '#A1B2C3D4']) assert.match(color, supportedColorHex);
    for (const color of ['', 'red', '#12', '#12345', '#GGG', 'url(javascript:alert(1))']) {
        assert.doesNotMatch(color, supportedColorHex);
    }
    assert.ok(table.includes('class="sku-attribute-color-swatch" aria-hidden="true"'));
    assert.ok(table.includes('th:style="\'background-color:\' + ${attribute.colorHex()}"'));
    assert.ok(table.includes('th:text="${attribute.value()}"'));
    assert.ok(!table.includes('th:utext'));

    assert.ok(template.includes('id="skuAttributeTooltip" class="sku-attribute-tooltip" role="tooltip" hidden'));
    assert.match(tooltipStyle, /position:\s*fixed/);
    assert.match(tooltipStyle, /background:\s*#0f172a/);
    assert.match(tooltipStyle, /pointer-events:\s*none/);
    assert.match(tooltipStyle, /user-select:\s*none/);
    assert.doesNotMatch(template, /data-sku-attribute-tooltip-title|sku-attribute-tooltip-title/);
    assert.match(template, /<h2 id="skuAttributeDialogTitle"[^>]*>Thuộc tính SKU<\/h2>/,
        'the click-open modal keeps its title');
    assert.match(template, /<div id="skuAttributeTooltip"[^>]*>\s*<div data-sku-attribute-tooltip-details>/,
        'the tooltip contains only the attribute details');
    assert.match(interactionsScript, /if \(attributeTooltip && attributeTooltip\.parentElement !== doc\.body\) doc\.body\.appendChild\(attributeTooltip\);/,
        'the fixed tooltip is moved out of the table card so its pagination footer rule cannot restyle it');
    assert.ok(interactionsScript.includes("pageElement.addEventListener('pointerover'"));
    assert.ok(interactionsScript.includes("pageElement.addEventListener('pointerout'"));
    assert.ok(!interactionsScript.includes("attributeTooltip?.addEventListener('pointerleave'"),
        'the pointer-inert tooltip is not a hover target');
    assert.ok(interactionsScript.includes("pageElement.addEventListener('focusin'"));
    assert.ok(interactionsScript.includes("pageElement.addEventListener('focusout'"));
    assert.ok(!interactionsScript.includes('attributeTooltipTitle'));
    assert.ok(interactionsScript.includes("dialogTitle.textContent = sku ? `Thuộc tính SKU · ${sku}` : 'Thuộc tính SKU';"),
        'only the modal retains the SKU heading');
    assert.ok(interactionsScript.includes('details?.content.cloneNode(true)'));
    assert.ok(interactionsScript.includes('win.innerWidth - tooltipRect.width - margin'));
    assert.ok(interactionsScript.includes('win.innerHeight - tooltipRect.height - margin'));
    assert.ok(interactionsScript.includes('dialog.showModal()'), 'the count button still opens the modal on click');
    assert.ok(!interactionsScript.includes('innerHTML'));
});

test('attribute tooltip hides immediately outside its trigger, ignores child transitions, and remains for focus', () => {
    const pageListeners = new Map();
    const documentListeners = new Map();
    const tooltipListeners = new Map();
    const body = {};
    const tooltipDetails = { replaceChildren(content) { this.content = content; } };
    const detailsTemplate = { content: { cloneNode: () => ({ cloned: true }) } };
    const row = {
        querySelector(selector) {
            if (selector === 'template[data-sku-attribute-details]') return detailsTemplate;
            if (selector === '[data-status-name]') return { dataset: { statusName: 'SKU-7' } };
            return null;
        }
    };
    const descendants = new Set();
    const trigger = {
        closest(selector) {
            if (selector === '[data-sku-attribute-trigger]') return this;
            if (selector === 'tr') return row;
            return null;
        },
        contains(target) { return target === this || descendants.has(target); },
        getBoundingClientRect() { return { left: 200, top: 30, bottom: 50, width: 40, height: 20 }; }
    };
    const childA = { closest: () => trigger };
    const childB = { closest: () => trigger };
    descendants.add(childA);
    descendants.add(childB);

    const dialogTitle = { textContent: '' };
    const dialogContent = { replaceChildren(content) { this.content = content; } };
    const closeDialog = { addEventListener() {}, focus() {} };
    const dialog = {
        querySelector(selector) {
            if (selector === '[data-sku-attribute-content]') return dialogContent;
            if (selector === '[data-sku-attribute-close]') return closeDialog;
            return null;
        },
        addEventListener() {},
        showModal() { this.open = true; }
    };
    const tooltip = {
        hidden: true,
        parentElement: body,
        style: {},
        querySelector: selector => selector === '[data-sku-attribute-tooltip-details]' ? tooltipDetails : null,
        getBoundingClientRect: () => ({ width: 100, height: 40 }),
        addEventListener(name, handler) { tooltipListeners.set(name, handler); }
    };
    const page = { addEventListener(name, handler) { pageListeners.set(name, handler); } };
    const doc = {
        body,
        getElementById(id) {
            if (id === 'skuAttributeDialog') return dialog;
            if (id === 'skuAttributeDialogTitle') return dialogTitle;
            if (id === 'skuAttributeTooltip') return tooltip;
            return null;
        },
        addEventListener(name, handler) { documentListeners.set(name, handler); },
        createDocumentFragment: () => ({ empty: true })
    };
    const win = {
        innerWidth: 1000,
        innerHeight: 800,
        addEventListener() {},
        setTimeout: () => 1,
        clearTimeout() {}
    };
    SkuTableInteractions.create(page, doc, win);
    const pointer = (name, target, relatedTarget) =>
        pageListeners.get(name)({ target, relatedTarget });
    const outside = {};

    pointer('pointerover', trigger, outside);
    assert.equal(tooltip.hidden, false, 'hovering the trigger shows the tooltip');
    pointer('pointerout', childA, childB);
    pointer('pointerover', childB, childA);
    assert.equal(tooltip.hidden, false, 'moving between trigger descendants does not flicker');
    pointer('pointerout', childB, outside);
    assert.equal(tooltip.hidden, true, 'leaving the trigger hides the tooltip synchronously');
    assert.equal(tooltipListeners.size, 0, 'the tooltip itself has no pointer listeners');

    pageListeners.get('focusin')({ target: trigger });
    pointer('pointerout', trigger, outside);
    assert.equal(tooltip.hidden, false, 'keyboard focus keeps the tooltip open after pointer exit');
    pageListeners.get('focusout')({ target: trigger, relatedTarget: outside });
    assert.equal(tooltip.hidden, true);

    documentListeners.get('click')({ target: trigger });
    assert.equal(dialogTitle.textContent, 'Thuộc tính SKU · SKU-7',
        'clicking the trigger still gives the modal its SKU title');
});

test('product thumbnail uses the batched product image path and a placeholder fallback', () => {
    assert.ok(controller.includes('sanPhamService.layTatCaKemAnhDaiDien()'));
    assert.ok(controller.includes('sku.setAnhSanPhamUrl(anhSanPhamTheoId.get(sku.getMaSanPhamId()))'));
    assert.ok(table.includes('th:src="${bt.anhSanPhamUrl}"'));
    assert.ok(table.includes("this.src='/images/placeholder.jpg'"));
    assert.ok(table.includes('sku-product-thumbnail-placeholder'));
});

test('stock badges keep fixed dimensions without an icon; status toggles via POST in its own column', () => {
    assert.ok(table.includes('sku-stock-badge'));
    assert.ok(table.includes('sku-stock-empty'));
    assert.ok(table.includes('Hết hàng'));
    assert.ok(!table.includes('fa-box'));
    assert.ok(!table.includes('fa-triangle-exclamation'));
    assert.ok(table.includes('data-sku-status-toggle'));
    assert.ok(!table.includes('href="@{/admin/bien-the/doi-trang-thai'));
    assert.ok(table.includes('th:href="@{/admin/bien-the/view'));
    assert.match(template, /\.sku-admin-page \.sku-stock-badge\s*\{[^}]*width:\s*92px;[^}]*height:\s*30px/s);
    assert.match(template, /\.sku-admin-page \.sku-status-toggle\s*\{[^}]*width:\s*136px;[^}]*height:\s*30px;[^}]*border-width:\s*2px/s);
    assert.ok(controller.includes('@PostMapping("/doi-trang-thai")'));
    assert.ok(!controller.includes('@GetMapping("/doi-trang-thai")'));
    assert.ok(interactionsScript.includes("method: 'POST'"));
    assert.ok(interactionsScript.includes('textContent'));
    assert.ok(!interactionsScript.includes('innerHTML'));
});

test('pagination is hidden on a single page and links include the validated page size', () => {
    assert.ok(template.includes('th:if="${totalPages > 1}"'));
    assert.ok(controller.includes('size = Math.max(1, Math.min(10, size == null ? 6 : size))'));
    assert.ok(controller.includes('queryParam("size", size)'));
    assert.ok(template.includes('th:href="${previousPageUrl}"'));
    assert.ok(template.includes('th:href="${nextPageUrl}"'));
    assert.ok(template.includes('/js/sku-table-interactions.js(v=5)'));
});
