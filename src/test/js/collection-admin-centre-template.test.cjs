const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');

const resources = path.resolve(__dirname, '../../main/resources');
const listTemplate = fs.readFileSync(path.join(resources, 'templates/admin/bo-suu-tap/hien-thi.html'), 'utf8');
const detailTemplate = fs.readFileSync(path.join(resources, 'templates/admin/bo-suu-tap/view.html'), 'utf8');
const shellTemplate = fs.readFileSync(path.join(resources, 'templates/admin/fragments/admin-centre-shell.html'), 'utf8');

function contentFragment(template, name) {
    const start = template.indexOf(`<th:block th:fragment="${name}">`);
    const end = template.lastIndexOf('    </th:block>\n    </th:block>');
    assert.ok(start >= 0 && end > start, `${name} stays inside its Admin Centre content fragment`);
    return template.slice(start, end);
}

const listContent = contentFragment(listTemplate, 'collectionPageContent');
const detailContent = contentFragment(detailTemplate, 'collectionDetailContent');

test('collection list and detail pages render in the white Admin Centre shell with active nav', () => {
    for (const template of [listTemplate, detailTemplate]) {
        assert.match(template, /admin-centre-shell :: styles/);
        assert.match(template, /admin-centre-shell :: layout/);
        assert.match(template, /image-gallery-viewer\.css/);
        assert.doesNotMatch(template, /menu-quan-tri|lg:pl-64/);
    }

    assert.match(listTemplate, /layout\(~\{::collectionPageContent\}, 'bo-suu-tap'\)/);
    assert.match(detailTemplate, /layout\(~\{::collectionDetailContent\}, 'bo-suu-tap'\)/);
    assert.match(
        shellTemplate,
        /href="\/admin\/bo-suu-tap\/hien-thi" class="cf-nav-sub-item"[\s\S]*?th:classappend="\$\{activeView == 'bo-suu-tap'\} \? ' active' : ''"[\s\S]*?aria-current=\$\{activeView == 'bo-suu-tap'\} \? 'page' : null/
    );
});

test('collection list removes legacy decorations, duplicate actions, and GET status toggles', () => {
    assert.doesNotMatch(listContent, /⠿|fa-ellipsis-vertical|Banner sẵn sàng|fa-shirt|\+ Thêm bộ sưu tập|\/admin\/bo-suu-tap\/doi-trang-thai|<span>Sản phẩm<\/span>/);
    assert.match(listContent, /<i class="fa-solid fa-plus"><\/i>\s*<span>Thêm bộ sưu tập<\/span>/);
    assert.match(listContent, /data-image-gallery-trigger[\s\S]*?data-collection-banner-preview/);
    assert.match(listContent, /data-collection-status-toggle[\s\S]*?data-status-url=@\{\/admin\/bo-suu-tap\/api\/trang-thai\}/);
    assert.match(listContent, /data-collection-web-link[\s\S]*?th:hidden="\$\{!bst\.kichHoat\}"/);
    assert.match(listContent, /data-responsive-collection-pagination/);
    assert.match(listContent, /data-collection-pagination/);
    assert.match(listContent, /collection-status-toggle\.js/);
    assert.match(listContent, /collection-table-pagination\.js/);
    assert.match(listContent, /image-gallery-viewer\.js/);
});

test('collection modals cover header z-index and use Thymeleaf-safe toggle switches', () => {
    for (const [template, content] of [[listTemplate, listContent], [detailTemplate, detailContent]]) {
        assert.match(template, /\.collection-modal\s*\{[^}]*z-index:\s*1200\s*!important/);
        assert.match(template, /\.collection-toggle-switch input\[type="checkbox"\]:checked ~ \.collection-toggle-track/);
        assert.doesNotMatch(template, /\.collection-toggle-switch input[^;]*\+ \.collection-toggle-track/);
        assert.doesNotMatch(content, /class="[^"]*collection-modal[^"]*\bz-50\b/);

        const scripts = [...content.matchAll(/<script(?:\s[^>]*)?>([\s\S]*?)<\/script>/g)];
        assert.ok(scripts.length >= 1, 'inline scripts remain inside content fragment');
        for (const [, script] of scripts) assert.doesNotThrow(() => new Function(script));
    }
});

test('collection detail page supports banner removal, POST product removal, and clean UI', () => {
    assert.doesNotMatch(detailContent, /Chiến dịch tiếp thị|fa-floppy-disk|\+ Thêm sản phẩm vào BST/);
    assert.match(detailContent, /<i class="fa-solid fa-plus"><\/i>\s*<span>Thêm sản phẩm vào BST<\/span>/);
    assert.match(detailContent, /name="xoaBanner" value="false" data-banner-remove-flag/);
    assert.match(detailContent, /id="hinhBannerUrlUpdateInput" th:field="\*{hinhBannerUrl}"/);
    assert.match(detailContent, /<form method="post" th:action="@\{\/admin\/bo-suu-tap\/xoa-san-pham\}"/);
    assert.doesNotMatch(detailContent, /th:href="@\{\/admin\/bo-suu-tap\/xoa-san-pham/);
    assert.match(detailContent, /id="modalChuyenBstWarning"/);
    assert.match(detailContent, /data-parent-id=\$\{dm\.maDanhMucCha\}/);
});

test('collection add modal and detail page share unified two-tab banner picker', () => {
    for (const [template, content] of [[listTemplate, listContent], [detailTemplate, detailContent]]) {
        assert.match(template, /collection-banner-picker\.js\?v=1/);
        assert.match(content, /data-banner-picker/);
        assert.match(content, /data-banner-tab="file"/);
        assert.match(content, /data-banner-tab="url"/);
        assert.match(content, /data-banner-verify/);
        assert.match(content, /data-image-gallery-trigger[\s\S]*?data-banner-preview-trigger|data-banner-preview-trigger[\s\S]*?data-image-gallery-trigger/);
        assert.match(content, /data-banner-remove-btn/);
        assert.doesNotMatch(content, /xemTruocBannerModal|xuLyXoaBanner|capNhatPreviewBannerModal|capNhatAnhBannerHienTai/);
    }
});

test('collection add and update forms enforce required name/slug and avoid native type="url" traps', () => {
    assert.match(listContent, /<form id="collectionAddForm"[^>]*action="\/admin\/bo-suu-tap\/add"[^>]*>/);
    assert.doesNotMatch(listContent, /<form id="collectionAddForm"[^>]*novalidate/);
    assert.match(detailContent, /<form[^>]*action="\/admin\/bo-suu-tap\/update"[^>]*>/);
    assert.doesNotMatch(detailContent, /<form[^>]*action="\/admin\/bo-suu-tap\/update"[^>]*novalidate/);

    assert.match(listTemplate, /collection-banner-picker\.js\?v=1[\s\S]*?collection-add-modal\.js\?v=1/);
    assert.match(listTemplate, /collection-table-pagination\.js\?v=2/);
    assert.match(listContent, /data-client-flash-success[\s\S]*?data-client-flash-success-text/);
    assert.match(listContent, /<form id="collectionAddForm"[\s\S]*?data-modal-error-banner[\s\S]*?data-modal-error-text/);
    assert.match(listContent, /name="coBanner"[^>]*onchange="this\.form\.submit\(\)"/);
    assert.match(listContent, /name="coSanPham"[^>]*onchange="this\.form\.submit\(\)"/);
    assert.match(listContent, /th:if="\$\{dangLoc\}"/);
    assert.match(listContent, /coBanner=\$\{coBannerLoc\},\s*coSanPham=\$\{coSanPhamLoc\}/);

    for (const content of [listContent, detailContent]) {
        assert.match(content, /<input[^>]*id="tenBoSuuTapInput"[^>]*\brequired\b/);
        assert.match(content, /<input[^>]*id="duongDanSlugBstInput"[^>]*\brequired\b/);
        assert.match(content, /<input type="text" id="(?:hinhBannerUrlInput|hinhBannerUrlUpdateInput)"/);
        assert.doesNotMatch(content, /<input type="url" id="(?:hinhBannerUrlInput|hinhBannerUrlUpdateInput)"/);
    }
});
