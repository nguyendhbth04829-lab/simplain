const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const {
    normalizeItems,
    getGalleryLayout,
    getThumbnailCapacity,
    getThumbnailNavigationState,
    moveThumbnailStart,
    keepSelectedThumbnailVisible
} = require('../../main/resources/static/js/image-gallery-viewer.js');

const root = path.resolve(__dirname, '../../main/resources');

test('single-image galleries hide navigation and use a full-width stage', () => {
    assert.deepEqual(getGalleryLayout(1), { showNavigation: false, isSingleImage: true });
    assert.deepEqual(getGalleryLayout(3), { showNavigation: true, isSingleImage: false });

    const script = fs.readFileSync(path.join(root, 'static/js/image-gallery-viewer.js'), 'utf8');
    assert.ok(script.includes("elements.stage.classList.toggle('shared-image-gallery__stage--single', layout.isSingleImage)"));
    assert.ok(script.includes('elements.thumbnailNav.hidden = !layout.showNavigation'));
    assert.ok(script.includes('elements.previous.hidden = !layout.showNavigation'));
    assert.ok(script.includes('elements.next.hidden = !layout.showNavigation'));
});

test('gallery constrains images to the responsive stage without cropping', () => {
    const styles = fs.readFileSync(path.join(root, 'static/css/image-gallery-viewer.css'), 'utf8');
    const imageRule = styles.match(/\.shared-image-gallery__image\s*\{([^}]+)\}/s)?.[1] || '';

    assert.match(imageRule, /width:\s*100%/);
    assert.match(imageRule, /height:\s*100%/);
    assert.match(imageRule, /max-width:\s*100%/);
    assert.match(imageRule, /max-height:\s*100%/);
    assert.match(imageRule, /object-fit:\s*contain/);
    assert.match(styles, /\.shared-image-gallery\s*\{[^}]*box-sizing:\s*border-box;[^}]*max-width:\s*calc\(100vw - 16px\);[^}]*max-height:\s*calc\(100vh - 16px\);[^}]*max-height:\s*calc\(100dvh - 16px\);/s);
    assert.match(styles, /\.shared-image-gallery__stage\s*\{[^}]*min-width:\s*0;[^}]*min-height:\s*0;/s);
    assert.match(styles, /\.shared-image-gallery__stage--single\s*\{\s*grid-template-columns:\s*minmax\(0,\s*1fr\)/);
    assert.match(styles, /\.shared-image-gallery__arrow\[hidden\]/);
});

test('close and stage navigation buttons have no shadow while thumbnail arrows retain theirs', () => {
    const styles = fs.readFileSync(path.join(root, 'static/css/image-gallery-viewer.css'), 'utf8');
    const buttonRule = styles.match(/\.shared-image-gallery__close,\s*\.shared-image-gallery__arrow,\s*\.shared-image-gallery__thumbnail-arrow\s*\{([^}]+)\}/s)?.[1] || '';
    const stageRule = styles.match(/\.shared-image-gallery__close,\s*\.shared-image-gallery__arrow\s*\{([^}]+)\}/s)?.[1] || '';

    assert.match(buttonRule, /border-radius:\s*50%/);
    assert.match(buttonRule, /box-shadow:\s*0 8px 18px/);
    assert.match(stageRule, /box-shadow:\s*none/);
    assert.doesNotMatch(stageRule, /thumbnail-arrow/);
    assert.match(styles, /\.shared-image-gallery button:focus-visible[\s\S]*?outline:\s*3px solid/);
});

test('gallery normalizes URLs and labeled image objects while dropping empty sources', () => {
    assert.deepEqual(normalizeItems([
        '/one.webp',
        { url: '/two.webp', label: 'Back view' },
        { src: '', title: 'Missing' },
        null
    ]), [
        { src: '/one.webp', title: '', alt: '' },
        { src: '/two.webp', title: 'Back view', alt: 'Back view' }
    ]);
});

test('thumbnail capacity follows measured viewport and item widths', () => {
    assert.equal(getThumbnailCapacity(60, 56, 8), 1);
    assert.equal(getThumbnailCapacity(140, 56, 8), 2);
    assert.equal(getThumbnailCapacity(760, 68, 8), 10);
    assert.equal(getThumbnailCapacity(0, 68, 8), 1);
});

test('thumbnail arrows are hidden when the full gallery fits', () => {
    assert.deepEqual(getThumbnailNavigationState(0, 4, 4), {
        start: 0,
        capacity: 4,
        hasOverflow: false,
        previousDisabled: true,
        nextDisabled: true
    });
});

test('narrow thumbnail navigation advances with overlap and clamps at both ends', () => {
    assert.equal(moveThumbnailStart(0, 1, 8, 2), 1);
    assert.equal(moveThumbnailStart(1, -1, 8, 2), 0);
    assert.equal(moveThumbnailStart(5, 1, 8, 2), 6);
    assert.equal(getThumbnailNavigationState(0, 8, 2).previousDisabled, true);
    assert.equal(getThumbnailNavigationState(6, 8, 2).nextDisabled, true);
});

test('wide thumbnail navigation overlaps by half the measured capacity', () => {
    assert.equal(moveThumbnailStart(0, 1, 20, 10), 5);
    assert.equal(moveThumbnailStart(5, 1, 12, 10), 2);
});

test('resize keeps the selected thumbnail visible and clamps when all items fit', () => {
    assert.equal(keepSelectedThumbnailVisible(5, 14, 20, 4), 11);
    assert.equal(keepSelectedThumbnailVisible(11, 14, 20, 8), 11);
    assert.equal(keepSelectedThumbnailVisible(7, 14, 20, 20), 0);
});

test('SKU listing, upload preview, supplier assignment and storefront use the shared viewer', () => {
    const sku = fs.readFileSync(path.join(root, 'templates/admin/bien-the/hien-thi.html'), 'utf8');
    const supplier = fs.readFileSync(path.join(root, 'templates/admin/nha-cung-cap-sku/index.html'), 'utf8');
    const supplierContent = fs.readFileSync(path.join(root, 'templates/admin/nha-cung-cap-sku/content.html'), 'utf8');
    const storefront = fs.readFileSync(path.join(root, 'templates/khach-hang/chi-tiet-san-pham.html'), 'utf8');
    const uploadPreview = fs.readFileSync(path.join(root, 'static/js/sku-image-upload-preview.js'), 'utf8');

    assert.ok(sku.includes('data-image-gallery-trigger'));
    assert.ok(sku.includes('th:each="anh, stat : ${bt.danhSachHinhAnh}"'));
    assert.match(sku, /<button th:if="\$\{bt\.anhDaiDienUrl != null\}"[\s\S]*?class="sku-image-thumbnail[\s\S]*?data-image-gallery-trigger[\s\S]*?<\/button>/);
    assert.match(sku, /<button th:if="\$\{bt\.anhSanPhamUrl != null and !#strings\.isEmpty\(bt\.anhSanPhamUrl\)\}"[\s\S]*?class="sku-product-thumbnail-trigger"[\s\S]*?data-image-gallery-trigger[\s\S]*?data-gallery-src=\$\{bt\.anhSanPhamUrl\}/);
    assert.match(sku, /\.sku-image-thumbnail\s*\{[^}]*width:\s*36px;[^}]*height:\s*36px;[^}]*flex:\s*0 0 36px;/s);
    assert.match(sku, /\.sku-product-thumbnail\s*\{[^}]*width:\s*36px;[^}]*height:\s*36px;[^}]*flex:\s*0 0 36px;/s);
    assert.match(sku, /<label class="sku-product-option-main"[\s\S]*?<\/label>\s*<button type="button" class="sku-product-option-image"[\s\S]*?data-image-gallery-trigger/);
    assert.ok(uploadPreview.includes('urlApi.createObjectURL(file)'));
    assert.ok(sku.includes('/css/image-gallery-viewer.css(v=6)'));
    assert.ok(sku.includes('/js/image-gallery-viewer.js(v=5)'));
    assert.ok(supplier.includes('/css/image-gallery-viewer.css(v=6)'));
    assert.ok(supplier.includes('/js/image-gallery-viewer.js(v=5)'));
    assert.ok(supplierContent.includes('window.ImageGallery?.open('));
    assert.ok(!supplierContent.includes('id="nccSkuImageModal"'));
    assert.ok(storefront.includes('/css/image-gallery-viewer.css(v=6)'));
    assert.ok(storefront.includes('/js/image-gallery-viewer.js(v=5)'));
    assert.ok(storefront.includes('data-image-gallery-trigger'));
    assert.ok(storefront.includes('mainImg.dataset.galleryItems = JSON.stringify('));
});

test('shared viewer clears image and thumbnail references when closed', () => {
    const script = fs.readFileSync(path.join(root, 'static/js/image-gallery-viewer.js'), 'utf8');
    const closeStart = script.indexOf('function close()');
    const closeEnd = script.indexOf('\n        }', closeStart);
    const close = script.slice(closeStart, closeEnd);

    assert.ok(close.includes('clearDialogContent()'));
    assert.ok(script.includes("elements.image.removeAttribute('src')"));
    assert.ok(script.includes('elements.thumbnailTrack.replaceChildren()'));
});
