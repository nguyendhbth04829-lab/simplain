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

test('SKU edit album uses the shared MediaAlbumUploader fragment and unified preview controls', () => {
    const uploadStart = editTemplate.indexOf('<form action="/admin/bien-the/upload-anh"');
    const uploadEnd = editTemplate.indexOf('</form>', uploadStart);
    const upload = editTemplate.slice(uploadStart, uploadEnd);
    const updateStart = editTemplate.indexOf('<form th:object="${bienThe}" action="/admin/bien-the/update"');
    const updateEnd = editTemplate.indexOf('</form>', updateStart);
    const updateForm = editTemplate.slice(updateStart, updateEnd);

    assert.ok(uploadStart >= 0 && uploadEnd > uploadStart);
    assert.ok(updateStart >= 0 && updateEnd > updateStart);
    assert.ok(upload.includes("admin/fragments/media-album-uploader :: uploader('skuDetailMedia', 'filesAnhViewInput', 'duongDanAnhUrlView'"));
    assert.doesNotMatch(updateForm, /duongDanAnhUrl/);
    assert.doesNotMatch(editTemplate, /Chọn cộng dồn thêm ảnh|Thêm ô chọn file riêng|danhSachOChonFilePhuView/);
    assert.doesNotMatch(editTemplate, /filesAnhLeftInput|badgeDemAnhLeft|khungXemTruocAnhLeft|congDonAnhLeft|themOChonFileLeft/);
    assert.match(editTemplate, /MediaAlbumUploader\.create\(document\.getElementById\('skuDetailMedia'\)/);
    assert.match(editTemplate, /media-album-uploader\.js/);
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
    assert.ok(editTemplate.includes("admin/fragments/media-album-uploader :: uploader('skuDetailMedia', 'filesAnhViewInput', 'duongDanAnhUrlView'"));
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

test('SKU create and edit forms share the unified media-album-uploader fragment', () => {
    const createTemplate = fs.readFileSync(path.join(resources, 'templates/admin/bien-the/hien-thi.html'), 'utf8');
    const createStart = createTemplate.indexOf('<form id="formThemBienThe"');
    const createEnd = createTemplate.indexOf('</form>', createStart);
    const createForm = createTemplate.slice(createStart, createEnd);
    const uploadStart = editTemplate.indexOf('<form action="/admin/bien-the/upload-anh"');
    const uploadEnd = editTemplate.indexOf('</form>', uploadStart);
    const uploadForm = editTemplate.slice(uploadStart, uploadEnd);
    const uploaderFragment = fs.readFileSync(path.join(resources, 'templates/admin/fragments/media-album-uploader.html'), 'utf8');

    assert.ok(createForm.includes("admin/fragments/media-album-uploader :: uploader('skuWizardMedia', 'inputMultiFiles', 'duongDanAnhUrlWizard'"));
    assert.ok(uploadForm.includes("admin/fragments/media-album-uploader :: uploader('skuDetailMedia', 'filesAnhViewInput', 'duongDanAnhUrlView'"));
    assert.ok(uploaderFragment.includes('name="filesAnh"'));
    assert.ok(uploaderFragment.includes('name="duongDanAnhUrl"'));
    assert.ok(uploaderFragment.includes('data-media-dropzone'));
    assert.ok(uploaderFragment.includes('data-media-grid'));
    assert.ok(uploaderFragment.includes('data-media-url-input'));
    assert.ok(createTemplate.includes('/js/media-album-uploader.js'));
    assert.ok(editTemplate.includes('/js/media-album-uploader.js'));
    assert.ok(createTemplate.includes("field.matches('[data-sku-option], [data-media-url-input], [data-media-file-input]')"));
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

test('SKU edit view preserves skuBackUrl across back links, forms, and image actions', () => {
    assert.match(editTemplate, /th:href="\$\{skuBackUrl != null \? skuBackUrl : '\/admin\/bien-the\/hien-thi'\}"[^>]*>[\s\S]*?Quay lại danh sách SKU/);
    assert.match(editTemplate, /th:href="\$\{skuBackUrl != null \? skuBackUrl : '\/admin\/bien-the\/hien-thi'\}"[^>]*>[\s\S]*?<span>Quay lại<\/span>/);
    assert.equal((editTemplate.match(/name="backUrl" th:value="\$\{skuBackUrl\}"/g) || []).length, 2);
    assert.ok(editTemplate.includes('chon-anh-dai-dien(hinhAnhId=${anh.id}, bienTheId=${bienThe.id}, backUrl=${skuBackUrl})'));
    assert.ok(editTemplate.includes('xoa-anh(hinhAnhId=${anh.id}, bienTheId=${bienThe.id}, backUrl=${skuBackUrl})'));
});

test('SIMPLAIN Matrix uses context-aware steps, equal dynamic attributes, and explosion guardrails', () => {
    const matrixStart = listTemplate.indexOf('id="modalThemNhanhSimplain"');
    const matrixEnd = listTemplate.indexOf('id="modalThemBienThe"', matrixStart);
    const matrixMarkup = listTemplate.slice(matrixStart, matrixEnd);
    const scriptStart = listTemplate.indexOf('const MATRIX_MAX_ROWS = 50;');
    const scriptEnd = listTemplate.indexOf('function toggleBoLoc()', scriptStart);
    const matrixScript = listTemplate.slice(scriptStart, scriptEnd);
    const addToTableStart = matrixScript.indexOf('async function simplainThemBienTheVaoBang()');
    const addToTableEnd = matrixScript.indexOf('function datLaiFormPhanLoai()', addToTableStart);
    const addToTableFn = matrixScript.slice(addToTableStart, addToTableEnd);

    assert.ok(matrixMarkup.includes('id="simplainMatrixStepProduct"'));
    assert.ok(matrixMarkup.includes('id="simplainMatrixStepAttributes"'));
    assert.ok(matrixMarkup.includes('id="simplainMatrixStepReview"'));
    assert.ok(matrixMarkup.includes('id="simplainMatrixSharedAttrs"'));
    assert.ok(matrixMarkup.includes('id="simplainMatrixHead"'));
    assert.ok(matrixMarkup.includes('id="simplainMatrixErrorBanner"'));
    assert.ok(matrixMarkup.includes('id="simplainProductSearch"'));
    assert.ok(matrixMarkup.includes('th:each="thuocTinh : ${listThuocTinhTaoSku}"'));
    assert.ok(matrixMarkup.includes('th:each="catalogOption : ${giaTriThuocTinhTaoSku[thuocTinh.id]}"'));
    assert.doesNotMatch(matrixMarkup, /th:each="ms : \$\{listMauSac\}"|th:each="kt : \$\{listKichThuoc\}"|SIMPLAIN Matrix Pro|simplainDoiSanPhamDong/);
    assert.match(matrixMarkup, /th:if="\$\{#lists\.size\(giaTriThuocTinhTaoSku\[thuocTinh\.id\]\) <= 10\}"[^>]*\n\s*type="button" onclick="simplainChonNhomThuocTinh\(this, true\)"/);
    assert.doesNotMatch(matrixScript, /\balert\(|\bconfirm\(|'250000'|'300000'|simplainDoiSanPhamDong/);
    assert.doesNotMatch(addToTableFn, /datLaiFormPhanLoai\(\)/);
    assert.ok(addToTableFn.includes('isManual'));
    assert.ok(matrixScript.includes('const MATRIX_MAX_MULTI_ATTRS = 3;'));
    assert.ok(matrixScript.includes('matrixHasLockedProduct'));
    assert.ok(matrixScript.includes('tichDescartesMatrix'));
    assert.ok(matrixScript.includes('layThuocTinhChungMatrix'));
    assert.ok(matrixScript.includes('simplainToggleSuaThuocTinhDong'));
    assert.ok(matrixScript.includes('sku-matrix-row-editor'));
    assert.ok(matrixScript.includes('SkuActivationState.editState'));
    assert.ok(matrixScript.includes('escapeHtml(item.maSku'));
    assert.ok(matrixScript.includes('chayTheoLo(previewTasks, 4)'));
    assert.doesNotMatch(listTemplate, /\[\[\]\]/);
});

test('Single SKU create wizard hides Step 1 and Back-to-product button when product is pre-filtered', () => {
    assert.ok(listTemplate.includes('let wizardHasLockedProduct = false;'));
    assert.ok(listTemplate.includes('function capNhatTienTrinhWizardSku()'));
    assert.ok(listTemplate.includes("p1.hidden = wizardHasLockedProduct;"));
    assert.ok(listTemplate.includes("const minStep = wizardHasLockedProduct ? 2 : 1;"));
    assert.ok(listTemplate.includes("document.getElementById('skuWizardBack').hidden = target <= minStep;"));
});
