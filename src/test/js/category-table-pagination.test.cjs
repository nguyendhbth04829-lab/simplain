const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const CategoryTablePagination = require('../../main/resources/static/js/category-table-pagination.js');

const resources = path.resolve(__dirname, '../../main/resources');
const template = fs.readFileSync(path.join(resources, 'templates/admin/danh-muc/hien-thi.html'), 'utf8');
const controller = fs.readFileSync(
    path.join(resources, '../java/vn/fpoly/simplain/controller/DanhMucController.java'), 'utf8'
);
const service = fs.readFileSync(
    path.join(resources, '../java/vn/fpoly/simplain/service/DanhMucService.java'), 'utf8'
);
const tableViewStart = template.indexOf('<div th:if="${cheDoXem == \'bang\'}"');
const tableViewEnd = template.indexOf('<!-- =========================================================================\n         7.', tableViewStart);
const tableView = template.slice(tableViewStart, tableViewEnd);

test('category Table View sizing clamps whole-row pages and hides a single-page footer', () => {
    assert.equal(CategoryTablePagination.clampPageSize(0), 1);
    assert.equal(CategoryTablePagination.clampPageSize(100), 10);
    assert.equal(CategoryTablePagination.clampPageSize('invalid'), 10);
    assert.equal(CategoryTablePagination.calculatePageSize({
        viewportHeight: 900, tableTop: 300, headerHeight: 40, rowHeight: 56,
        paginationHeight: 50, totalResults: 100
    }), 8);
    assert.equal(CategoryTablePagination.calculatePageSize({
        viewportHeight: 900, tableTop: 0, headerHeight: 40, rowHeight: 56,
        paginationHeight: 50, totalResults: 3
    }), 3);
    assert.match(tableView, /th:if="\$\{totalPages > 1\}"/);
    assert.match(controller, /PageRequest\.of\(page, pageSize,/);
    assert.match(controller, /static int clampPageSize\(Integer size\)/);
});

test('Table View applies the selected hierarchy depth before slicing pages', () => {
    const exactDepthFilter = service.indexOf('.filter(dm -> dm.getCapDo() == capDo)');
    const pageSlice = service.indexOf('new PageImpl<>(ketQua.subList(start, end), pageable, ketQua.size())');
    assert.ok(exactDepthFilter >= 0);
    assert.ok(pageSlice > exactDepthFilter, 'depth filtering happens before pagination');
    assert.match(service, /findAll\(pageable\.getSort\(\)\)/);
    assert.match(controller, /layDanhSachPhanTrang\(ten, maDanhMucCha, kichHoat, capDo, pageable\)/);
});

test('resize URLs keep view and filters and anchor the first visible category', () => {
    const currentUrl = 'https://example.test/admin/danh-muc/hien-thi?cheDoXem=bang&ten=ao&kichHoat=false&maDanhMucCha=8&capDo=2&page=2&size=6';
    const changed = new URL(CategoryTablePagination.buildPageSizeUrl(currentUrl, 8, 13, 6));
    for (const [key, value] of Object.entries({
        cheDoXem: 'bang', ten: 'ao', kichHoat: 'false', maDanhMucCha: '8', capDo: '2',
        page: '1', size: '8'
    })) assert.equal(changed.searchParams.get(key), value);
    assert.equal(CategoryTablePagination.buildPageSizeUrl(currentUrl, 6, 13, 6), null);

    const visibleRow = (index, top, bottom) => ({
        dataset: { recordIndex: String(index) },
        getBoundingClientRect: () => ({ top, bottom, height: 56 })
    });
    const rows = [
        visibleRow(12, -100, -44),
        visibleRow(13, -44, 12),
        visibleRow(14, 12, 68)
    ];
    const table = {
        querySelector: selector => selector === 'thead' ? { getBoundingClientRect: () => ({ height: 40 }) } : null,
        querySelectorAll: selector => selector === '[data-record-index]' ? rows : []
    };
    const pagination = { getBoundingClientRect: () => ({ height: 50 }) };
    const card = {
        dataset: { page: '2', pageSize: '6', totalResults: '60' },
        getBoundingClientRect: () => ({ top: 200 }),
        querySelector: selector => selector === 'table' ? table
            : selector === '[data-category-pagination]' ? pagination : null
    };
    const document = { querySelector: () => card };
    let assigned;
    const window = {
        innerHeight: 800,
        location: { href: currentUrl, assign: url => { assigned = url; } },
        addEventListener() {},
        clearTimeout() {},
        setTimeout() { return 1; }
    };
    const interactions = CategoryTablePagination.create(document, window);

    const nextUrl = interactions.adjustPageSize();
    assert.equal(nextUrl, assigned);
    assert.equal(new URL(nextUrl).searchParams.get('page'), '1',
        'record 13 remains on the new page when the page size changes to 8');
});

test('Table View removes only the requested decorations and keeps category operations and hierarchy', () => {
    assert.doesNotMatch(tableView, /⠿|fa-ellipsis-vertical/);
    assert.doesNotMatch(tableView, /<th[^>]*>\s*Thứ tự ưu tiên\s*<\/th>/);
    assert.doesNotMatch(tableView, /<td[^>]*data-category-priority/);
    assert.match(tableView, /data-category-priority=\$\{dm\.thuTuHienThi\}/,
        'edit keeps the stored priority available to its modal');
    assert.match(tableView, /<!-- Cột Tên danh mục[\s\S]*?data-category-slug-path/);
    const nameCell = tableView.slice(
        tableView.indexOf('<!-- Cột Tên danh mục'),
        tableView.indexOf('<!-- Cột Phân cấp')
    );
    assert.doesNotMatch(nameCell, /fa-folder/);
    const productCountCell = tableView.slice(
        tableView.indexOf('<!-- Số lượng sản phẩm -->'),
        tableView.indexOf('<!-- Cột Trạng thái -->')
    );
    assert.doesNotMatch(productCountCell, /fa-box/);
    assert.match(productCountCell, /th:text="\$\{dm\.soSanPham\}"/);
    assert.match(tableView, /<td colspan="6"/);
    assert.match(tableView, /data-category-parent-name/);
    assert.match(tableView, /data-category-status-toggle/);
    assert.match(tableView, /data-category-edit/);
    assert.match(tableView, /name="ids"/);
    assert.match(tableView, /name="hanhDong" value="KICH_HOAT"/);
    assert.match(tableView, /name="hanhDong" value="NGUNG_HOAT_DONG"/);
});

test('category filters, view mode, and server page size survive links and filter submission', () => {
    for (const link of tableView.matchAll(/th:href="@\{\/admin\/danh-muc\/hien-thi\(([^"]+)\)}/g)) {
        if (link[1].includes("cheDoXem='bang'")) {
            for (const filter of ['ten=${ten}', 'kichHoat=${kichHoatLoc}',
                'maDanhMucCha=${maDanhMucChaLoc}', 'capDo=${capDoLoc}',
                'showOthers=${showOthers}', 'size=${pageSize}']) {
                assert.ok(link[1].includes(filter), `table link preserves ${filter}`);
            }
        }
    }
    assert.match(template, /name="cheDoXem" th:value="\$\{cheDoXem\}"/);
    assert.match(template, /name="maDanhMucCha" th:if="\$\{maDanhMucChaLoc != null\}"/);
    assert.match(template, /<select name="capDo"[\s\S]*?value="1"[\s\S]*?value="2"[\s\S]*?value="3"/);
    assert.match(template, /name="size" th:value="\$\{pageSize\}"/);
    assert.match(controller, /name = "capDo", required = false/);
    assert.match(controller, /@RequestParam\(defaultValue = "10"\) Integer size/);
    assert.match(controller, /model\.addAttribute\("pageSize", pageSize\)/);
});
