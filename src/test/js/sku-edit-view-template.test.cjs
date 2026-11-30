const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const resources = path.resolve(__dirname, '../../main/resources');
const editTemplate = fs.readFileSync(path.join(resources, 'templates/admin/bien-the/view.html'), 'utf8');
const listTemplate = fs.readFileSync(path.join(resources, 'templates/admin/bien-the/hien-thi.html'), 'utf8');

test('SKU edit attributes keep legacy IDs hidden and bind optional changes through the existing map', () => {
    const updateStart = editTemplate.indexOf('<form th:object="${bienThe}" action="/admin/bien-the/update"');
    const updateEnd = editTemplate.indexOf('</form>', updateStart);
    const updateForm = editTemplate.slice(updateStart, updateEnd);
    const dialogStart = editTemplate.indexOf('<dialog id="skuAttributeDialog"');
    const dialogEnd = editTemplate.indexOf('</dialog>', dialogStart) + '</dialog>'.length;
    const dialog = editTemplate.slice(dialogStart, dialogEnd);
    const script = editTemplate.match(/<script>([\s\S]*?)<\/script>/)?.[1] || '';

    assert.ok(updateStart >= 0 && updateEnd > updateStart);
    assert.ok(updateForm.includes('th:field="*{maSanPhamId}"'));
    assert.ok(updateForm.includes('th:field="*{maMauSacId}" id="skuLegacyColorId"'));
    assert.ok(updateForm.includes('th:field="*{maKichThuocId}" id="skuLegacySizeId"'));
    assert.ok(updateForm.includes('th:field="*{maSku}"'));
    assert.ok(updateForm.includes('th:field="*{maVachBarcode}"'));
    assert.ok(updateForm.includes('th:field="*{giaBan}"'));
    assert.ok(updateForm.includes('th:field="*{giaGoc}"'));
    assert.ok(updateForm.includes('th:field="*{soLuong}"'));
    assert.ok(updateForm.includes('th:field="*{kichHoat}"'));
    assert.ok(updateForm.includes('id="skuSelectedAttributes"'));
    assert.ok(updateForm.includes('data-legacy-attribute="color"'));
    assert.ok(updateForm.includes('data-legacy-attribute="size"'));
    assert.ok(updateForm.includes("th:name=\"${'giaTriThuocTinhOptionIds[' + thuocTinh.maThuocTinh + ']'}\""));
    assert.ok(updateForm.includes('name="xoaGiaTriThuocTinh"'));
    assert.ok(updateForm.includes('data-remove-attribute=${thuocTinh.maThuocTinh}'));
    assert.match(updateForm, /th:hidden="\$\{bienThe\.giaTriThuocTinhOptionIds\[thuocTinh\.maThuocTinh\] == null\}"/);
    assert.doesNotMatch(updateForm, /<select[^>]*maMauSacId|<select[^>]*maKichThuocId/);

    assert.ok(dialog.includes('aria-labelledby="skuAttributeDialogHeading"'));
    assert.ok(dialog.includes('aria-describedby="skuAttributeDialogDescription"'));
    assert.ok(dialog.includes('data-edit-legacy-field="skuLegacyColorId"'));
    assert.ok(dialog.includes('data-edit-legacy-field="skuLegacySizeId"'));
    assert.ok(dialog.includes('type="radio"'));
    assert.ok(dialog.includes("th:name=\"${'giaTriThuocTinhOptionIds[' + thuocTinh.maThuocTinh + ']'}\""));
    assert.ok(dialog.includes('data-hex=${option.maMauHex}'));
    assert.ok(dialog.includes('aria-expanded="false"'));
    assert.ok(dialog.includes('data-edit-attribute-search'));
    assert.doesNotMatch(dialog, /<form\b/);
    assert.doesNotMatch(dialog, /data-remove-attribute=/, 'required legacy choices are never removable');

    const cancelStart = script.indexOf('function dongModalThuocTinhSku()');
    const cancelEnd = script.indexOf('\n        }', cancelStart);
    const cancel = script.slice(cancelStart, cancelEnd);
    assert.ok(cancel.includes('skuAttributeDialog.close()'));
    assert.doesNotMatch(cancel, /skuAttributeField|\\.value\s*=/);
    assert.match(script, /if \(!option\) \{\s*if \(field\.value\) \{\s*field\.value = '';\s*if \(clearField\) clearField\.disabled = false;\s*row\.hidden = true;/,
        'unchecking an existing optional value must bind the explicit clear marker');
    assert.match(script, /const missingLegacy = \[[\s\S]*?\]\.filter\(item => !item\.option\);/);
    assert.match(script, /if \(missingLegacy\.length\) \{[\s\S]*?return;\s*\}/,
        'legacy required values cannot be applied as blank');
    assert.match(script, /const color = skuAttributeDialog\.querySelector\('\[data-edit-legacy-option="skuLegacyColorId"\]:checked'\);/);
    assert.match(script, /const size = skuAttributeDialog\.querySelector\('\[data-edit-legacy-option="skuLegacySizeId"\]:checked'\);/);
    assert.match(script, /const option = group\.querySelector\('input\[data-edit-custom-option\]:checked'\);/,
        'the edit draft reads the cleared radio state before binding optional values');
    assert.match(script, /if \(clearField\) clearField\.disabled = false;/, 'removal is explicitly bound to xoaGiaTriThuocTinh');
    assert.match(editTemplate, /\.sku-attribute-dialog\s*\{[^}]*position:\s*fixed;[^}]*inset:\s*0;[^}]*margin:\s*auto;/s,
        'attribute dialog is centered in the viewport');
    assert.match(dialog, /data-clear-on-repeat/);
    assert.match(dialog, /sku-attribute-choice-check/);
    assert.match(dialog, /sku-attribute-choice-clear/);
    assert.ok(editTemplate.includes('sku-attribute-picker.js(v=2)'));
    assert.doesNotThrow(() => new Function(script));
});

test('SKU edit album has one native picker and retains cumulative selection and removal', () => {
    const uploadStart = editTemplate.indexOf('<form action="/admin/bien-the/upload-anh"');
    const uploadEnd = editTemplate.indexOf('</form>', uploadStart);
    const upload = editTemplate.slice(uploadStart, uploadEnd);
    const updateStart = editTemplate.indexOf('<form th:object="${bienThe}" action="/admin/bien-the/update"');
    const updateEnd = editTemplate.indexOf('</form>', updateStart);
    const updateForm = editTemplate.slice(updateStart, updateEnd);

    assert.ok(uploadStart >= 0 && uploadEnd > uploadStart);
    assert.ok(updateStart >= 0 && updateEnd > updateStart);
    assert.ok(upload.includes('id="filesAnhViewInput" multiple accept="image/*"'));
    assert.ok(upload.includes('id="khungXemTruocAnhView"'));
    assert.equal((editTemplate.match(/<input type="file" name="filesAnh"/g) || []).length, 1);
    assert.equal((editTemplate.match(/name="duongDanAnhUrl"/g) || []).length, 1);
    assert.doesNotMatch(updateForm, /duongDanAnhUrl/);
    assert.doesNotMatch(upload, /document\.getElementById\('filesAnhViewInput'\)\.click\(\)/);
    assert.doesNotMatch(editTemplate, /Chọn cộng dồn thêm ảnh|Thêm ô chọn file riêng|danhSachOChonFilePhuView/);
    assert.doesNotMatch(editTemplate, /filesAnhLeftInput|badgeDemAnhLeft|khungXemTruocAnhLeft|congDonAnhLeft|themOChonFileLeft/);
    assert.match(editTemplate, /SkuImageUploadPreview\.create\(\{/);
    assert.match(editTemplate, /skuGalleryUploadPreview\.appendBatch\(skuGalleryUploadInput\.files\)/);
    assert.match(editTemplate, /sku-image-upload-preview\.js/);
    assert.doesNotMatch(editTemplate, /function congDonAnhView|function xoaMotAnhView/);
});

test('SKU edit uses the Admin Centre shell and keeps its two-track grid and plain album heading', () => {
    assert.match(editTemplate,
        /<th:block th:replace="~\{admin\/fragments\/admin-centre-shell :: layout\(~\{::skuDetailContent\}, 'bien-the'\)\}">\s*<th:block th:fragment="skuDetailContent">/);
    assert.match(editTemplate,
        /<\/section>\s*<\/th:block>\s*<\/th:block>\s*<script th:src="@\{\/js\/image-gallery-viewer\.js/);
    assert.match(editTemplate, /<div class="sku-detail-grid">/);
    assert.match(editTemplate,
        /\.sku-detail-grid\s*\{[^}]*grid-template-columns:\s*minmax\(0,\s*7fr\)\s+minmax\(320px,\s*5fr\);/s);
    assert.doesNotMatch(editTemplate, /lg:grid-cols-12|lg:col-span-/,
        'the scoped two-track grid must not be combined with twelve-column spans');

    const albumStart = editTemplate.indexOf('<!-- CỘT PHẢI');
    const headingStart = editTemplate.indexOf('<h3', albumStart);
    const headingEnd = editTemplate.indexOf('</h3>', headingStart);
    const heading = editTemplate.slice(headingStart, headingEnd);
    assert.ok(heading.includes('Album Hình ảnh SKU'));
    assert.doesNotMatch(heading, /<i\b/, 'the album title has no decorative icon');
    assert.doesNotMatch(editTemplate, /\.sku-detail-header > div:first-child > div:first-child\s*\{/,
        'header text must not receive the obsolete icon-box sizing rule');
    assert.match(editTemplate, /id="filesAnhViewInput"/);
    assert.match(editTemplate, /data-image-gallery-trigger/);
});

test('saved SKU album images open the shared gallery without capturing image actions', () => {
    const albumStart = editTemplate.indexOf('<!-- Danh sách ảnh hiện có của SKU -->');
    const albumEnd = editTemplate.indexOf('<!-- Form Upload Nhanh', albumStart);
    const album = editTemplate.slice(albumStart, albumEnd);
    const imageTrigger = album.match(/<button type="button"[^>]*data-image-gallery-trigger[\s\S]*?<\/button>/)?.[0] || '';

    assert.ok(albumStart >= 0 && albumEnd > albumStart);
    assert.ok(imageTrigger, 'each saved image is presented through a non-submitting gallery button');
    assert.match(imageTrigger, /data-gallery-src=\$\{anh\.duongDanAnh\}/);
    assert.match(imageTrigger, /th:each="albumAnh, stat : \$\{bienThe\.danhSachHinhAnh\}"/);
    assert.match(imageTrigger, /data-gallery-item/);
    assert.match(imageTrigger, /data-gallery-src=\$\{albumAnh\.duongDanAnh\}/);
    assert.doesNotMatch(imageTrigger, /<a\b|<form\b|type="submit"/,
        'gallery triggers must not contain the representative or delete actions');

    assert.match(album, /<a th:if="\$\{!anh\.laAnhDaiDien\}"[\s\S]*?chon-anh-dai-dien/);
    assert.match(album, /<a th:href="@\{\/admin\/bien-the\/xoa-anh/);
    assert.ok(album.indexOf('chon-anh-dai-dien') > album.indexOf('</button>'));
    assert.ok(album.indexOf('xoa-anh(hinhAnhId') > album.indexOf('</button>'));
});

test('SKU create and edit forms expose repeatable image URL fields through their existing endpoint field', () => {
    const createTemplate = fs.readFileSync(path.join(resources, 'templates/admin/bien-the/hien-thi.html'), 'utf8');
    const createStart = createTemplate.indexOf('<form id="formThemBienThe"');
    const createEnd = createTemplate.indexOf('</form>', createStart);
    const createForm = createTemplate.slice(createStart, createEnd);
    const uploadStart = editTemplate.indexOf('<form action="/admin/bien-the/upload-anh"');
    const uploadEnd = editTemplate.indexOf('</form>', uploadStart);
    const uploadForm = editTemplate.slice(uploadStart, uploadEnd);
    const urlFieldsScript = fs.readFileSync(path.join(resources, 'static/js/sku-image-url-fields.js'), 'utf8');

    for (const [form, containerId, listId] of [
        [createForm, 'skuImageUrlFieldsWizard', 'skuImageUrlListWizard'],
        [uploadForm, 'skuImageUrlFieldsView', 'skuImageUrlListView']
    ]) {
        assert.ok(form.includes(`id="${containerId}"`));
        assert.ok(form.includes(`id="${listId}"`));
        const list = form.match(new RegExp(`<div id="${listId}"[^>]*>([\\s\\S]*?)<\\/div>`))?.[1] || '';
        assert.doesNotMatch(list, /data-sku-image-url-row/);
        assert.ok(form.includes('Thêm bằng link ảnh'));
        assert.ok(form.includes('data-sku-image-url-add'));
        assert.ok(form.includes('type="hidden" name="duongDanAnhUrl" data-sku-image-url-value'));
        assert.equal((form.match(/name="duongDanAnhUrl"/g) || []).length, 1);
        assert.doesNotMatch(form, /Hoặc dán thêm nhiều URL hình ảnh/);
    }
    assert.match(urlFieldsScript, /button\.dataset\.skuImageUrlVerify = ''/);
    assert.match(urlFieldsScript, /button\.dataset\.skuImageUrlRemove = ''/);
    assert.match(urlFieldsScript, /status\.setAttribute\('role', 'status'\)/);
    assert.match(urlFieldsScript, /input\.type = 'url'/);
    assert.ok(createForm.includes('action="/admin/bien-the/add"'));
    assert.ok(uploadForm.includes('action="/admin/bien-the/upload-anh"'));
    assert.ok(uploadForm.includes('novalidate'), 'the URL controller handles format errors and focuses its verify action');
    assert.match(createTemplate, /SkuImageUrlFields\.create\(\s*document\.getElementById\('skuImageUrlFieldsWizard'\),\s*\{\s*preview:\s*document\.getElementById\('skuImageUrlPreviewWizard'\)\s*\}\s*\)/);
    assert.match(editTemplate, /SkuImageUrlFields\.create\(document\.getElementById\('skuImageUrlFieldsView'\),\s*\{\s*preview:\s*document\.getElementById\('skuImageUrlPreviewView'\)\s*\}\)/);
    assert.ok(createTemplate.includes('/js/sku-image-url-fields.js'));
    assert.ok(editTemplate.includes('/js/sku-image-url-fields.js'));
    assert.ok(createTemplate.includes("field.matches('[data-sku-option], [data-sku-image-url-input]')"));
    assert.match(createForm, /class="sku-image-url-preview" data-sku-image-url-preview/);
    assert.match(uploadForm, /class="sku-image-url-preview" data-sku-image-url-preview/);
});

test('SKU list action labels have no redundant leading plus and keep their actions and icons', () => {
    const matrixButton = listTemplate.match(/<button type="button"\s+onclick="moModalThemNhanhSimplain\(\)"[\s\S]*?<\/button>/)?.[0] || '';
    const singleButton = listTemplate.match(/<button type="button"\s+onclick="moModalThemBienThe\(\)"[\s\S]*?<\/button>/)?.[0] || '';

    assert.ok(matrixButton);
    assert.ok(singleButton);
    assert.match(matrixButton, /<i class="fa-solid fa-table-cells/);
    assert.match(matrixButton, /<span>Thêm nhanh hàng loạt \(SIMPLAIN Matrix\)<\/span>/);
    assert.doesNotMatch(matrixButton, /<span>\s*\+/);
    assert.match(singleButton, /<i class="fa-solid fa-plus/);
    assert.match(singleButton, /<span>Thêm 1 biến thể lẻ<\/span>/);
    assert.doesNotMatch(singleButton, /<span>\s*\+/);
});

test('SKU edit heading and save action omit the captured decorative icons', () => {
    assert.doesNotMatch(editTemplate, /fa-boxes-stacked|fa-floppy-disk/);
    assert.doesNotMatch(editTemplate, /US09\s*&bull;\s*Chỉnh sửa SKU &amp; Hình ảnh/);
    assert.match(editTemplate, /<span>Lưu Cập nhật Biến thể SKU<\/span>/);
});
