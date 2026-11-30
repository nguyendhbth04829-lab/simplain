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

    assert.match(shellTemplate,
        /href="\/admin\/san-pham\/hien-thi" class="cf-nav-sub-item"[\s\S]*?th:classappend="\$\{activeView == 'san-pham'\} \? ' active' : ''"[\s\S]*?aria-current=\$\{activeView == 'san-pham'\} \? 'page' : null/);
    assert.match(shellTemplate, /let expanded = panel\.querySelector\('\[aria-current="page"\]'\) !== null;/);
});

test('product filters, pagination, selection, and add form keep existing bindings', () => {
    assert.match(productContent, /<form id="boLocContent" action="\/admin\/san-pham\/hien-thi" method="get"/);
    for (const field of ['maDanhMucId', 'maBoSuuTapId', 'tuKhoa', 'kichHoat', 'formDang']) {
        assert.ok(productContent.includes(`name="${field}"`), `filter keeps ${field}`);
    }
    assert.match(productContent, /page=\$\{page - 1\}, tuKhoa=\$\{tuKhoa\}, maDanhMucId=\$\{maDanhMucLoc\}, maBoSuuTapId=\$\{maBoSuuTapLoc\}, formDang=\$\{formDangLoc\}, kichHoat=\$\{kichHoatLoc\}/);
    assert.match(productContent, /page=\$\{page \+ 1\}, tuKhoa=\$\{tuKhoa\}, maDanhMucId=\$\{maDanhMucLoc\}, maBoSuuTapId=\$\{maBoSuuTapLoc\}, formDang=\$\{formDangLoc\}, kichHoat=\$\{kichHoatLoc\}/);
    assert.match(productContent, /id="formThaoTacHangLoat" method="post" th:action="@\{\/admin\/san-pham\/thao-tac-hang-loat\}"/);
    assert.match(productContent, /name="ids" th:value="\$\{sp\.id\}"/);
    assert.match(productContent, /name="hanhDong" value="KICH_HOAT"/);
    assert.match(productContent, /name="hanhDong" value="NGUNG_HOAT_DONG"/);

    assert.match(productContent, /<form th:object="\$\{sanPham\}" action="\/admin\/san-pham\/add" method="post" enctype="multipart\/form-data"[^>]*novalidate/);
    for (const field of ['maSanPham', 'giaCoBan', 'tenSanPham', 'duongDanSlug', 'maDanhMucId', 'maBoSuuTapId', 'chatLieu', 'formDang', 'moTaChiTiet', 'noiBat', 'kichHoat']) {
        assert.ok(productContent.includes(`th:field="*{${field}}"`), `add form keeps ${field}`);
    }
    assert.match(productContent, /id="fileAnhDaiDienAdd" name="fileAnhDaiDien"/);
    assert.match(productContent, /id="urlAnhDaiDienAdd" name="urlAnhDaiDien"/);
    assert.match(productContent, /id="filesAnhPhuAdd" name="filesAnhPhu" multiple/);
    assert.match(productContent, /id="urlsAnhPhuAdd" name="urlsAnhPhu"/);
});

test('all product overlays and scripts remain in the rendered fragment and retain their endpoints', () => {
    for (const modalId of ['modalThemSanPham', 'modalQuanLyAlbumAnh', 'modalZoomAnhList']) {
        assert.ok(productContent.includes(`id="${modalId}"`), `${modalId} remains in the fragment`);
    }
    assert.match(productContent, /document\.body\.appendChild\(modal\)/);
    assert.match(productContent, /function moModal\(modalId\)/);
    assert.match(productContent, /function dongModal\(modalId\)/);
    assert.match(productContent, /function toggleBoLoc\(\)/);
    assert.match(productContent, /window\.addEventListener\('DOMContentLoaded', function\(\)\s*\{\s*moModal\('modalThemSanPham'\);/);
    for (const endpoint of [
        '/admin/san-pham/api/chon-anh-dai-dien',
        '/admin/san-pham/api/xoa-anh',
        '/admin/san-pham/api/doi-thu-tu-anh',
        '/admin/san-pham/api/upload-anh'
    ]) {
        assert.ok(productContent.includes(endpoint), `album endpoint remains: ${endpoint}`);
    }
    assert.match(productContent, /api\/danh-sach-anh\?sanPhamId=\$\{spId\}/);
    assert.match(productContent, /function tuSinhMaSP\(\)/);
    assert.match(productContent, /function tuDongTaoSlug\(val\)/);
    assert.match(productContent, /function xuLyChonFileDaiDienAdd\(input\)/);
    assert.match(productContent, /function xuLyNhapUrlDaiDienAdd\(url\)/);
    assert.match(productContent, /function xemPhongToModal\(url\)/);
    assert.match(productContent, /function doiThuTuAnhModal\(hinhAnhId, huongDi\)/);

    const scripts = [...productContent.matchAll(/<script(?:\s[^>]*)?>([\s\S]*?)<\/script>/g)];
    assert.ok(scripts.length >= 2, 'interaction and validation scripts stay with the content fragment');
    for (const [, script] of scripts) assert.doesNotThrow(() => new Function(script));
});
