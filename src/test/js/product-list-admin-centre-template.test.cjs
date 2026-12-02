const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const resources = path.resolve(__dirname, '../../main/resources');
const productTemplate = fs.readFileSync(path.join(resources, 'templates/admin/san-pham/hien-thi.html'), 'utf8');
const shellTemplate = fs.readFileSync(path.join(resources, 'templates/admin/fragments/admin-centre-shell.html'), 'utf8');
const fragmentStart = productTemplate.indexOf('<th:block th:fragment="productPageContent">');
const fragmentEnd = productTemplate.lastIndexOf('    </th:block>\n    </th:block>');
const productContent = productTemplate.slice(fragmentStart, fragmentEnd);

test('product list renders inside the Admin Centre shell with scoped styling and active navigation', () => {
    assert.match(productTemplate,
        /<th:block th:replace="~\{admin\/fragments\/admin-centre-shell :: styles\}"><\/th:block>/);
    assert.match(productTemplate,
        /<th:block th:replace="~\{admin\/fragments\/admin-centre-shell :: layout\(~\{::productPageContent\}, 'san-pham'\)\}">/);
    assert.ok(fragmentStart >= 0 && fragmentEnd > fragmentStart);
    assert.doesNotMatch(productTemplate, /menu-quan-tri|lg:pl-64/);
    assert.match(productTemplate, /\.product-admin-page\s*\{[^}]*display:\s*flex/);
    assert.match(productTemplate, /var\(--cf-blue\)/);
    assert.match(productTemplate, /\.product-admin-page \[class~="text-xs"\], \.product-page-modal \[class~="text-xs"\]\s*\{\s*font-size:\s*13px\s*!important;\s*\}/);
    assert.match(productContent, /product-modal-panel[^>]*max-w-4xl/);

    assert.match(productContent, /<button type="button"[\s\S]*?data-image-gallery-trigger[\s\S]*?sp\.anhDaiDienUrl[\s\S]*?data-gallery-item[\s\S]*?fa-magnifying-glass-plus/);
    assert.doesNotMatch(productContent, /group\/thumb"[\s\S]{0,160}moModalAlbumAnhBtn/);

    assert.match(shellTemplate,
        /href="\/admin\/san-pham\/hien-thi" class="cf-nav-sub-item"[\s\S]*?th:classappend="\$\{activeView == 'san-pham'\} \? ' active' : ''"[\s\S]*?aria-current=\$\{activeView == 'san-pham'\} \? 'page' : null/);
    assert.match(shellTemplate, /let expanded = panel\.querySelector\('\[aria-current="page"\]'\) !== null;/);
    assert.match(shellTemplate,
        /href="\/admin\/san-pham\/hien-thi"[\s\S]*?href="\/admin\/bien-the\/hien-thi"/);
    const skuTemplate = fs.readFileSync(path.join(resources, 'templates/admin/bien-the/hien-thi.html'), 'utf8');
    assert.match(skuTemplate, /document\.getElementById\('skuFilterProductId'\)/);
});

test('product filters, pagination, selection, and add form keep existing bindings', () => {
    assert.match(productContent, /<form id="boLocContent" action="\/admin\/san-pham\/hien-thi" method="get"/);
    assert.doesNotMatch(productContent, /\+ Thêm sản phẩm|<th>\s*⠿\s*<\/th>|\/admin\/san-pham\/doi-trang-thai/);
    assert.match(productContent, /data-product-status-toggle/);
    assert.match(productContent, /onchange="this\.form\.submit\(\)"/);
    assert.match(productContent, /th:if="\$\{dangLoc\}"/);
    assert.match(productContent, /product-status-toggle\.js\?v=1/);
    assert.match(productContent, /product-table-pagination\.js\?v=2/);
    assert.match(productContent, /product-list-interactions\.js\?v=3/);
    for (const field of ['maDanhMucId', 'maBoSuuTapId', 'tuKhoa', 'kichHoat', 'noiBat']) {
        assert.ok(productContent.includes(`name="${field}"`), `filter keeps ${field}`);
    }
    const filterCardHtml = productContent.slice(productContent.indexOf('class="product-filter-card'), productContent.indexOf('</form>', productContent.indexOf('<form id="boLocContent"')));
    assert.doesNotMatch(filterCardHtml, /<select[^>]*name="maDanhMucId"|<select[^>]*name="maBoSuuTapId"|<select[^>]*name="noiBat"/);
    assert.match(filterCardHtml, /class="product-segmented"\s+role="radiogroup"/);
    assert.match(filterCardHtml, /data-featured-count/);
    assert.equal((filterCardHtml.match(/<input type="radio" name="noiBat" form="boLocContent"/g) || []).length, 3);
    assert.match(filterCardHtml, /id="filterMaDanhMucId" name="maDanhMucId"/);
    assert.match(filterCardHtml, /id="filterMaBoSuuTapId" name="maBoSuuTapId"/);
    assert.match(filterCardHtml, /data-open-filter-category-dialog/);
    assert.match(filterCardHtml, /data-open-filter-collection-dialog/);
    assert.match(productContent, /id="productFilterCategoryDialog"[\s\S]*?data-filter-category-node/);
    assert.match(productContent, /id="productFilterCollectionDialog"[\s\S]*?data-image-gallery-trigger[\s\S]*?bst\.hinhBannerUrl/);
    const tbodyHtml = productContent.slice(productContent.indexOf('<tbody'), productContent.indexOf('</tbody>'));
    assert.match(tbodyHtml, /data-sku-url=@\{\/admin\/bien-the\/hien-thi\(maSanPhamId=\$\{sp\.id\}, returnUrl=\$\{currentProductListUrl\}\)\}|data-sku-url="@\{\/admin\/bien-the\/hien-thi\(maSanPhamId=\$\{sp\.id\}, returnUrl=\$\{currentProductListUrl\}\)\}"/);
    assert.match(tbodyHtml, /th:href="@\{\/admin\/bien-the\/hien-thi\(maSanPhamId=\$\{sp\.id\}, returnUrl=\$\{currentProductListUrl\}\)\}"/);
    assert.match(tbodyHtml, /data-row-nav-ignore/);
    assert.match(tbodyHtml, /product-featured-star[\s\S]*?data-product-featured-toggle[\s\S]*?\/admin\/san-pham\/api\/noi-bat/);
    assert.match(tbodyHtml, /<td colspan="9"/);
    assert.doesNotMatch(tbodyHtml, />HOT<|moModalAlbumAnhBtn|<span>\s*Biến thể\s*<\/span>/);
    assert.match(tbodyHtml, /dd\/MM\/yyyy HH:mm/);
    assert.match(tbodyHtml, /th:href="@\{\/admin\/san-pham\/view\(id=\$\{sp\.id\}, returnUrl=\$\{currentProductListUrl\}\)\}"/);
    assert.match(tbodyHtml, /<span>Sửa<\/span>/);
    assert.match(productContent, /pageData != null \? pageData\.totalElements : tongSanPham/);
    assert.doesNotMatch(productContent, /<form id="boLocContent"[\s\S]*?<\/form>[\s\S]*?name="formDang"/);
    assert.match(productContent, /page=\$\{page - 1\}, size=\$\{pageSize\}, tuKhoa=\$\{tuKhoa\}, maDanhMucId=\$\{maDanhMucLoc\}, maBoSuuTapId=\$\{maBoSuuTapLoc\}, formDang=\$\{formDangLoc\}, kichHoat=\$\{kichHoatLoc\}, noiBat=\$\{noiBatLoc\}/);
    assert.match(productContent, /page=\$\{page \+ 1\}, size=\$\{pageSize\}, tuKhoa=\$\{tuKhoa\}, maDanhMucId=\$\{maDanhMucLoc\}, maBoSuuTapId=\$\{maBoSuuTapLoc\}, formDang=\$\{formDangLoc\}, kichHoat=\$\{kichHoatLoc\}, noiBat=\$\{noiBatLoc\}/);
    assert.match(productContent, /id="formThaoTacHangLoat" method="post" th:action="@\{\/admin\/san-pham\/thao-tac-hang-loat\}">\s*<input type="hidden" name="returnUrl" th:value="\$\{currentProductListUrl\}"/);
    assert.match(productContent, /name="ids" th:value="\$\{sp\.id\}"/);
    assert.match(productContent, /name="hanhDong" value="KICH_HOAT"/);
    assert.match(productContent, /name="hanhDong" value="NGUNG_HOAT_DONG"/);

    assert.match(productContent, /<form id="productAddForm" th:object="\$\{sanPham\}" action="\/admin\/san-pham\/add" data-validate-url="\/admin\/san-pham\/api\/kiem-tra-buoc-2" method="post" enctype="multipart\/form-data"/);
    assert.doesNotMatch(productContent, /<form id="productAddForm"[^>]*novalidate/);
    assert.match(productTemplate, /\.product-toggle-switch input\[type="checkbox"\]:checked ~ \.product-toggle-track/);
    assert.match(productTemplate, /\.product-page-modal \.hidden\s*\{\s*display:\s*none\s*!important;\s*\}/);
    assert.match(productContent, /data-wizard-step="1"/);
    assert.match(productContent, /data-wizard-step="2"/);
    assert.match(productContent, /data-wizard-step="3"/);
    assert.match(productContent, /data-wizard-primary/);
    assert.match(productContent, /data-category-picker[\s\S]*?data-category-search[\s\S]*?data-category-breadcrumb[\s\S]*?data-category-node[\s\S]*?data-category-option/);
    assert.match(productContent, /data-collection-picker[\s\S]*?data-collection-search[\s\S]*?data-image-gallery-trigger[\s\S]*?bst\.hinhBannerUrl/);
    assert.match(productContent, /admin\/fragments\/media-album-uploader :: uploader\('productWizardMedia'/);
    assert.match(productContent, /data-modal-error-banner[\s\S]*?data-modal-error-text/);
    assert.match(productContent, /data-client-flash-success[\s\S]*?data-client-flash-success-text/);
    assert.match(productContent, /id="inputTenSP"[^>]*minlength="3"[^>]*maxlength="255"/);
    assert.match(productContent, /id="inputMaSP"[^>]*minlength="3"[^>]*maxlength="50"/);
    assert.match(productContent, /<textarea[^>]*id="inputMoTa"[^>]*required[^>]*minlength="10"/);
    for (const field of ['maSanPham', 'tenSanPham', 'duongDanSlug', 'maDanhMucId', 'maBoSuuTapId', 'moTaChiTiet', 'noiBat', 'kichHoat']) {
        assert.ok(productContent.includes(`th:field="*{${field}}"`), `add form keeps ${field}`);
    }
    const addFormHtml = productContent.slice(productContent.indexOf('<form id="productAddForm"'), productContent.indexOf('</form>', productContent.indexOf('<form id="productAddForm"')));
    assert.doesNotMatch(addFormHtml, /th:field="\*\{chatLieu\}"|th:field="\*\{formDang\}"|th:field="\*\{giaCoBan\}"|data-wizard-save-now|data-wizard-submit/);
    assert.match(productContent, /product-add-modal\.js\?v=5/);
});

test('all product overlays and scripts remain in the rendered fragment and remove legacy album modal code', () => {
    assert.ok(productContent.includes('id="modalThemSanPham"'), 'modalThemSanPham remains in the fragment');
    assert.doesNotMatch(productContent, /id="modalQuanLyAlbumAnh"|id="modalZoomAnhList"|moModalAlbumAnhBtn|xemPhongToModal|doiThuTuAnhModal/);
    assert.match(productContent, /document\.body\.appendChild\(addModal\)/);
    assert.match(productContent, /function moModal\(modalId\)/);
    assert.match(productContent, /function moModalThemSanPham\(\)/);
    assert.match(productContent, /function dongModal\(modalId\)/);
    assert.match(productContent, /function toggleBoLoc\(\)/);
    assert.match(productContent, /th:if="\$\{moModalThemSanPham == true\}">\s*window\.addEventListener\('DOMContentLoaded', function\(\)\s*\{\s*moModal\('modalThemSanPham'\);/);
    for (const scriptFile of ['image-gallery-viewer.js', 'media-album-uploader.js', 'product-add-modal.js', 'product-list-interactions.js']) {
        assert.ok(productContent.includes(scriptFile), `includes shared script ${scriptFile}`);
    }
    assert.match(productContent, /function tuSinhMaSP\(\)/);
    assert.match(productContent, /function tuDongTaoSlug\(val\)/);
    assert.doesNotMatch(productContent, /xuLyChonFileDaiDienAdd|xuLyNhapUrlDaiDienAdd|xuLyChonFilesPhuAdd|chonChatLieu|chonForm|\balert\(|\bconfirm\(/);

    const scripts = [...productContent.matchAll(/<script(?:\s[^>]*)?>([\s\S]*?)<\/script>/g)];
    assert.ok(scripts.length >= 2, 'interaction and validation scripts stay with the content fragment');
    for (const [, script] of scripts) assert.doesNotThrow(() => new Function(script));
});
