const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const resources = path.resolve(__dirname, '../../main/resources');
const templatePath = path.join(resources, 'templates/admin/danh-muc');
const listTemplate = fs.readFileSync(path.join(templatePath, 'hien-thi.html'), 'utf8');
const detailTemplate = fs.readFileSync(path.join(templatePath, 'view.html'), 'utf8');
const treeNodeTemplate = fs.readFileSync(path.join(templatePath, 'fragments/tree-node.html'), 'utf8');
const shellTemplate = fs.readFileSync(path.join(resources, 'templates/admin/fragments/admin-centre-shell.html'), 'utf8');
const categoryController = fs.readFileSync(path.resolve(__dirname, '../../main/java/vn/fpoly/simplain/controller/DanhMucController.java'), 'utf8');
const storefrontTemplate = fs.readFileSync(path.resolve(resources, 'templates/khach-hang/cua-hang.html'), 'utf8');
const storefrontController = fs.readFileSync(path.resolve(__dirname, '../../main/java/vn/fpoly/simplain/controller/CuaHangController.java'), 'utf8');
const categoryService = fs.readFileSync(path.resolve(__dirname, '../../main/java/vn/fpoly/simplain/service/DanhMucService.java'), 'utf8');
const categoryEditScript = fs.readFileSync(path.resolve(resources, 'static/js/category-edit-modal.js'), 'utf8');
const categoryTreeScript = fs.readFileSync(path.resolve(resources, 'static/js/category-tree.js'), 'utf8');

function contentFragment(template, name) {
    const start = template.indexOf(`<th:block th:fragment="${name}">`);
    const end = template.lastIndexOf('    </th:block>\n    </th:block>');
    assert.ok(start >= 0 && end > start, `${name} stays inside its Admin Centre content fragment`);
    return template.slice(start, end);
}

const listContent = contentFragment(listTemplate, 'categoryPageContent');
const detailContent = contentFragment(detailTemplate, 'categoryDetailContent');

test('category list and edit pages render in the white Admin Centre shell', () => {
    for (const template of [listTemplate, detailTemplate]) {
        assert.match(template, /admin-centre-shell :: styles/);
        assert.match(template, /admin-centre-shell :: layout/);
        assert.doesNotMatch(template, /menu-quan-tri|lg:pl-64/);
        assert.match(template, /\.category-admin-page\s*\{[^}]*display:\s*flex/);
        assert.match(template, /var\(--cf-blue\)/);
    }

    assert.match(listTemplate,
        /layout\(~\{::categoryPageContent\}, 'danh-muc'\)[\s\S]*?th:fragment="categoryPageContent"/);
    assert.match(detailTemplate,
        /layout\(~\{::categoryDetailContent\}, 'danh-muc'\)[\s\S]*?th:fragment="categoryDetailContent"/);
    assert.match(shellTemplate,
        /href="\/admin\/danh-muc\/hien-thi" class="cf-nav-sub-item"[\s\S]*?th:classappend="\$\{activeView == 'danh-muc'\} \? ' active' : ''"[\s\S]*?aria-current=\$\{activeView == 'danh-muc'\} \? 'page' : null/);
});

test('category list keeps the filters, tree/table views, pagination, bulk actions, and routes', () => {
    assert.match(listContent, /id="boLocContent" action="\/admin\/danh-muc\/hien-thi" method="get"/);
    assert.match(listContent, /name="ten"/);
    assert.match(listContent, /name="kichHoat"/);
    assert.match(listContent, /name="capDo"/);
    assert.match(listContent, /name="cheDoXem"/);
    assert.match(listContent, /name="showOthers" value="true"[\s\S]*?Hiện các danh mục khác/);
    assert.match(listContent, /th:if="\$\{cheDoXem == 'cay'\}"[\s\S]*?name="showOthers"/);
    for (const mode of ["cheDoXem='cay'", "cheDoXem='bang'"]) {
        const link = [...listContent.matchAll(/th:href="@\{\/admin\/danh-muc\/hien-thi\(([^"]+)\)}/g)]
            .map(([, params]) => params).find(params => params.includes(mode));
        assert.ok(link, `${mode} link exists`);
        assert.ok(link.includes('capDo=${capDoLoc}'));
        assert.ok(link.includes('showOthers=${showOthers}'));
    }
    assert.match(listContent, /cheDoXem == 'cay'/);
    assert.match(listContent, /cheDoXem == 'bang'/);
    assert.match(listContent, /th:each="goc : \$\{cayDanhMuc\}"/);
    assert.match(listContent, /admin\/danh-muc\/fragments\/tree-node :: node\(node=\$\{goc\}\)/);
    assert.match(treeNodeTemplate, /th:fragment="node\(node\)"/);
    assert.match(treeNodeTemplate, /admin\/danh-muc\/fragments\/tree-node :: node\(node=\$\{child\}\)/);
    assert.match(treeNodeTemplate, /th:if="\$\{node\.capDo < 3\}"/);
    assert.match(treeNodeTemplate, /moModalThemCon\(this\.dataset\.id, this\.dataset\.ten\)/);
    assert.ok(treeNodeTemplate.includes('node.duongDanPhanCap'));
    assert.ok(treeNodeTemplate.includes('node.capDo'));
    assert.match(listContent, /th:each="dm, stat : \$\{listDanhMuc\}"/);
    assert.match(listContent, /data-category-edit[\s\S]*?data-category-edit-id=\$\{dm\.id\}/);
    assert.doesNotMatch(listContent, /\/admin\/danh-muc\/view/);
    assert.match(listContent, /page=\$\{page - 1\}/);
    assert.match(listContent, /page=\$\{page \+ 1\}/);
    assert.match(listContent, /id="formThaoTacHangLoat" method="post" th:action="@\{\/admin\/danh-muc\/thao-tac-hang-loat\}"/);
    assert.match(listContent, /name="ids" th:value="\$\{dm\.id\}"/);
    assert.match(listContent, /name="hanhDong" value="KICH_HOAT"/);
    assert.match(listContent, /name="hanhDong" value="NGUNG_HOAT_DONG"/);
    assert.match(categoryController, /layDanhSachPhanTrang\(ten, maDanhMucCha, kichHoat, capDo, pageable\)/);
    assert.match(categoryController, /layCayDanhMuc\(null, null\)/);
    assert.match(treeNodeTemplate, /data-category-filter-match=/);
    assert.match(listContent, /data-filter-active=\$\{coBoLocDanhMuc\},data-show-others=\$\{showOthers\}/);
});

test('add category button keeps its icon without a redundant literal plus', () => {
    const pageHeader = listContent.slice(
        listContent.indexOf('class="category-page-header'),
        listContent.indexOf('<!-- 2. THỐNG KÊ')
    );
    assert.match(pageHeader, /<i class="fa-solid fa-plus"><\/i>\s*<span>Thêm danh mục<\/span>/);
    assert.doesNotMatch(pageHeader, /<span>\+\s*Thêm danh mục<\/span>/);
    assert.match(listContent, /<i class="fa-solid fa-plus"><\/i>\s*<span>Thêm danh mục mới<\/span>/);
    assert.doesNotMatch(listContent, /<span>\+\s*Thêm danh mục(?: mới)?<\/span>/);
});

test('category status badges are the only per-row toggle and no category list exposes delete controls', () => {
    const tableStatusCell = listContent.slice(
        listContent.indexOf('<!-- Cột Trạng thái -->'),
        listContent.indexOf('<!-- Cột Thao tác -->')
    );
    const tableActionCell = listContent.slice(
        listContent.indexOf('<!-- Cột Thao tác -->'),
        listContent.indexOf('</td>', listContent.indexOf('<!-- Cột Thao tác -->'))
    );
    assert.match(tableStatusCell, /<button type="button"[^>]*data-category-status-toggle/);
    assert.match(tableStatusCell, /aria-pressed=\$\{dm\.kichHoat\}/);
    assert.doesNotMatch(tableStatusCell, /<a\b|Tạm ngưng<\/a>|Kích hoạt<\/a>/);
    assert.match(tableActionCell, /data-category-edit/);
    assert.match(treeNodeTemplate, /data-category-edit[\s\S]*?data-category-edit-id=\$\{node\.id\}/);
    assert.doesNotMatch(treeNodeTemplate, /\/admin\/danh-muc\/view/);
    assert.doesNotMatch(tableActionCell, /data-category-status-toggle|doi-trang-thai|Tạm ngưng|Kích hoạt/);
    assert.match(treeNodeTemplate, /<button type="button"[^>]*data-category-status-toggle/);
    assert.match(treeNodeTemplate, /aria-pressed=\$\{node\.kichHoat\}/);
    assert.equal((treeNodeTemplate.match(/data-category-status-toggle/g) || []).length, 1);
    assert.doesNotMatch(treeNodeTemplate, /doi-trang-thai|Tạm ngưng<\/a>|Kích hoạt<\/a>/);
    assert.match(detailContent, /<button type="button"[^>]*data-category-status-toggle/);
    assert.match(detailContent, /aria-pressed=\$\{con\.kichHoat\}/);
    assert.doesNotMatch(detailContent, /th:href="@\{\/admin\/danh-muc\/doi-trang-thai/);
    assert.doesNotMatch([listContent, treeNodeTemplate, detailContent].join('\n'),
        /\/admin\/danh-muc\/delete|fa-trash|Xóa danh mục/);
    assert.match(listContent, /id="categoryStatusAnnouncement"[^>]*role="status"[^>]*aria-live="polite"/);
    assert.match(detailContent, /id="categoryStatusAnnouncement"[^>]*role="status"[^>]*aria-live="polite"/);
    assert.match(listContent, /\/js\/category-status-toggle\.js/);
    assert.match(detailContent, /\/js\/category-status-toggle\.js/);
    assert.match(listContent, /\/js\/category-tree\.js/);
});

test('tree nodes omit folder and level badges and the paused-parent warning exists in both views', () => {
    assert.doesNotMatch(treeNodeTemplate, /fa-folder(?:-open)?|category-tree-icon|category-root-tag|category-child-tag|Cấp \d/);
    assert.ok(treeNodeTemplate.includes('node.duongDanPhanCap'));
    assert.ok(treeNodeTemplate.includes('node.soDanhMucCon'));
    assert.match(listContent, /id="pausedParentWarning"[\s\S]*?coDanhMucTamNgungCoHauDue/);
    assert.match(listContent, /data-category-state/);
    assert.match(categoryEditScript, /\/admin\/danh-muc\/api\/listing/);
    assert.match(listContent, /toàn bộ danh mục con\/cháu sẽ bị ẩn khỏi cửa hàng, kể cả khi chúng vẫn đang hoạt động/);
    assert.doesNotMatch(listContent, /Mẹo quản lý/);
    assert.match(categoryController, /addAttribute\("coDanhMucTamNgungCoHauDue", danhMucService\.coDanhMucTamNgungCoHauDue\(\)\)/);
    assert.match(categoryService, /public boolean coDanhMucTamNgungCoHauDue\(\)/);
});

test('storefront category navigation uses effective visibility and hidden category requests stay empty', () => {
    assert.match(categoryService, /public List<DanhMuc> layDanhSachHienThiStorefront\(\)/);
    assert.match(categoryService, /!Boolean\.TRUE\.equals\(cursor\.getKichHoat\(\)\)/);
    assert.match(storefrontController, /danhMucService\.layDanhSachHienThiStorefront\(\)/);
    assert.match(storefrontController, /boolean danhMucKhongHienThi/);
    assert.match(storefrontController, /Page\.empty\(PageRequest\.of/);
    assert.match(storefrontController, /\.filter\(dm -> dm\.getCapDo\(\) == 1\)/);
    assert.match(storefrontTemplate, /th:text="\$\{dm\.duongDanPhanCap\}"/);
});

test('category typography and add modal match SKU sizing and keep a spaced, icon-free header', () => {
    assert.match(listTemplate, /\.category-admin-page\s*\{[^}]*font-size:\s*14px/);
    for (const [className, size] of [
        ['text-xs', 13],
        ['text-sm', 15],
        ['text-[10px]', 11],
        ['text-[11px]', 12],
        ['text-[12px]', 13],
        ['text-[9px]', 10]
    ]) {
        assert.match(listTemplate, new RegExp(`\\.category-admin-page \\[class~="${className.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}"\\][^\\n]*font-size:\\s*${size}px !important`));
        assert.match(listTemplate, new RegExp(`\\.category-modal \\[class~="${className.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')}"\\]`));
    }
    assert.match(listContent, /class="category-modal-header[^"]*pt-6[^"]*pb-5/);
    assert.match(listTemplate, /\.category-modal-header\s*\{[^}]*align-items:\s*flex-start;[^}]*padding-top:\s*24px/);
    assert.match(listTemplate, /\.category-modal-close\s*\{[^}]*margin-top:\s*-4px/);
    assert.match(listContent, /class="category-modal-close[^"]*"[\s\S]*?aria-label="Đóng"/);
    const pageHeader = listContent.slice(listContent.indexOf('class="category-page-header'), listContent.indexOf('<!-- 2. THỐNG KÊ'));
    assert.doesNotMatch(pageHeader, /category-page-icon|fa-folder-tree/);
    assert.doesNotMatch(detailContent.slice(
        detailContent.indexOf('<!-- Header -->'),
        detailContent.indexOf('<!-- Breadcrumb Phân cấp')
    ), /category-page-icon|fa-folder-tree/);
    const modalHeader = listContent.slice(
        listContent.indexOf('class="category-modal-header'),
        listContent.indexOf('<!-- Banner chỉ báo khi thêm con nhanh -->')
    );
    assert.doesNotMatch(modalHeader, /category-modal-icon|fa-folder-tree/);
});

test('category add modal keeps parent binding, three-level selection, filtered parents, and validation reopen', () => {
    const modalStart = listContent.indexOf('id="modalThemDanhMuc"');
    const modalEnd = listContent.indexOf('<!-- JAVASCRIPT ĐIỀU KHIỂN', modalStart);
    const addModal = listContent.slice(modalStart, modalEnd);
    assert.match(listContent, /id="modalThemDanhMuc"[\s\S]*?data-modal/);
    assert.match(listContent, /action="\/admin\/danh-muc\/add" method="post"/);
    assert.match(listContent, /th:field="\*{maDanhMucCha}"/);
    assert.match(listContent, /id="selectDanhMucCha" th:field="\*{maDanhMucCha}" required/);
    for (const level of [1, 2, 3]) {
        assert.match(listContent, new RegExp(`id="radioCap${level}" value="${level}"`));
        assert.match(listContent, new RegExp(`id="labelCap${level}"`));
    }
    assert.equal((addModal.match(/<input[^>]*name="capDoPhanLoai"/g) || []).length, 3);
    assert.doesNotMatch(listContent, /radioCapGoc|radioCapCon/);
    assert.match(listContent, /function moModalThemGoc\(\)/);
    assert.match(listContent, /function moModalThemCon\(chaId, tenCha\)/);
    assert.match(listContent, /function tuDongTaoSlugDanhMuc\(str\)/);
    assert.match(listContent, /function thayDoiCapDo\(capDo\)/);
    assert.match(listContent, /Number\(option\.dataset\.capDo \|\| 0\) === cap - 1/);
    assert.match(listContent, /function capNhatCapDoDuKien\(capDaChon\)/);
    assert.match(listContent, /addEventListener\('change',[\s\S]*?capNhatCapDoDuKien/);
    assert.match(listContent, /th:each="dmCha : \$\{listDanhMucChaChoPhep\}"/);
    assert.match(listContent, /data-cap-do=\$\{dmCha\.capDo\}/);
    assert.match(categoryTreeScript, /container\.removeAttribute\('hidden'\)/);
    assert.match(categoryTreeScript, /container\.setAttribute\('hidden', ''\)/);
    assert.match(listContent, /function moModal\(modalId\)[\s\S]*?document\.body\.appendChild\(modal\)/);
    assert.match(listContent, /function dongModal\(modalId\)/);
    assert.match(listContent, /moModal\('modalThemDanhMuc'\)/);
    assert.match(listContent, /window\.addEventListener\('DOMContentLoaded'/);
    assert.match(listContent, /th:checked="\$\{capDoPhanLoaiDaChon == '3'\}"/);
    assert.match(listContent, /const capDaChon = \[1, 2, 3\]\.find\(level => document\.getElementById\('radioCap' \+ level\)\?\.checked\)/);
    assert.match(categoryController, /@RequestParam\(name = "capDoPhanLoai", required = false\) String capDoPhanLoai/);
    assert.match(addModal, /data-mode="add"/);
    assert.match(addModal, /data-edit-only hidden/);
    assert.match(addModal, /id="editPriority" name="thuTuHienThi"[^>]*disabled/);
    assert.match(addModal, /id="editMaDanhMucCha"[^>]*disabled/);
    assert.match(listTemplate, /\.category-modal\s*\{[^}]*z-index:\s*1200\s*!important/);
    assert.doesNotMatch(listTemplate, /\.category-parent-panel\s*\{[^}]*position:\s*absolute/);
    assert.match(addModal, /id="modalThemDanhMuc"[\s\S]*?class="category-modal fixed inset-0 bg-black\/60/);
    assert.doesNotMatch(addModal, /id="modalThemDanhMuc"[^>]*class="[^"]*\bz-50\b/);
    assert.match(addModal, /class="space-y-4 px-6 pt-4 pb-6"/);
    assert.match(addModal, /id="editCategoryId" name="id" hidden disabled/);
    assert.match(addModal, /id="editMaDanhMucCha" th:field="\*{maDanhMucCha}" hidden disabled/);
    assert.match(addModal, /max-w-xl/);
    assert.match(addModal, /class="category-level-options"/);
    assert.match(addModal, /id="parentComboboxTrigger"/);
    assert.match(addModal, /id="parentComboboxSearch"/);
    assert.match(addModal, /id="parentComboboxList"/);
    assert.doesNotMatch(addModal, /\(ID: '/);
    assert.match(addModal, /id="duongDanSlugInput" th:field="\*{duongDanSlug}"/);
    assert.doesNotMatch(addModal, /categorySlugPreviewRow|toggleSlugEditorBtn|categorySlugEditorWrap/);
    assert.match(addModal, /class="category-toggle-switch"/);
    assert.match(listTemplate, /\.category-toggle-switch input\[type="checkbox"\]:checked ~ \.category-toggle-track/);
    assert.doesNotMatch(listTemplate, /\.category-toggle-switch input[^;]*\+ \.category-toggle-track/);
    assert.doesNotMatch(addModal.slice(addModal.indexOf('id="categoryFormSubmit"')), /fa-check/);
    assert.match(addModal, /id="categoryHierarchyEditor"[\s\S]*?id="vungChonDanhMucCha"/);
    assert.match(categoryEditScript, /form\.dataset\.mode = 'edit'/);
    assert.match(categoryEditScript, /parentField\.value = parentId/);
    assert.match(categoryEditScript, /parentField\.disabled = false/);
    assert.match(categoryEditScript, /input\.disabled = true/);
    assert.match(categoryEditScript, /parentSelect\.disabled = true/);
    assert.match(categoryEditScript, /priority\.disabled = false/);
    assert.match(categoryEditScript, /form\.dataset\.mode = 'add'/);
    assert.match(categoryEditScript, /form\.setAttribute\('action', '\/admin\/danh-muc\/add'\)/);
    assert.match(categoryController, /@GetMapping\(value = "\/api\/listing", produces = MediaType\.TEXT_HTML_VALUE\)/);
    assert.match(categoryController, /return "admin\/danh-muc\/hien-thi :: categoryListing"/);
    assert.match(categoryController, /@PostMapping\(value = "\/api\/trang-thai"/);
    assert.equal((categoryController.match(/model\.addAttribute\("capDoPhanLoaiDaChon", capDoPhanLoai\)/g) || []).length, 2,
        'both validation and service-error reopen paths restore the submitted level');

    const scripts = [...listContent.matchAll(/<script(?:\s[^>]*)?>([\s\S]*?)<\/script>/g)];
    assert.ok(scripts.length >= 2, 'category interactions and validation reopen stay in the rendered fragment');
    for (const [, script] of scripts) assert.doesNotThrow(() => new Function(script));
});

test('category edit modal state is supplied by its tested shared script', () => {
    assert.match(categoryEditScript, /win\.moModalSua = function \(button\)/);
    assert.match(categoryEditScript, /win\.chuanBiModalThem = function \(\)/);
    assert.match(categoryEditScript, /form\.dataset\.mode = 'edit'/);
    assert.match(categoryEditScript, /form\.dataset\.mode = 'add'/);
    assert.doesNotMatch(listContent, /function moModalSua\(button\)/);
    assert.doesNotMatch(listContent, /function chuanBiModalThem\(\)/);
    assert.doesNotThrow(() => new Function(categoryEditScript));
});

test('category level picker filters parents, clears invalid selections, and keeps the tree shortcut depth-aware', () => {
    function fakeElement(classNames = '') {
        const classes = new Set(classNames.split(/\s+/).filter(Boolean));
        return {
            classList: {
                add: (...names) => names.forEach(name => classes.add(name)),
                remove: (...names) => names.forEach(name => classes.delete(name)),
                contains: name => classes.has(name),
                toggle: (name, force) => {
                    const shouldAdd = force === undefined ? !classes.has(name) : force;
                    if (shouldAdd) classes.add(name);
                    else classes.delete(name);
                    return shouldAdd;
                }
            },
            addEventListener() {},
            focus() {},
            dataset: {},
            style: {},
            value: '',
            textContent: '',
            innerText: ''
        };
    }

    const body = { style: {}, appendChild(element) { element.parentElement = this; } };
    const elements = new Map();
    const add = (id, element = fakeElement()) => (elements.set(id, element), element);
    const select = add('selectDanhMucCha');
    select.options = [
        { value: '', dataset: {}, hidden: false, disabled: false, textContent: '' },
        { value: 'root-1', dataset: { capDo: '1' }, hidden: false, disabled: false, textContent: 'Thời trang' },
        { value: 'child-2', dataset: { capDo: '2' }, hidden: false, disabled: false, textContent: 'Thời trang › Áo nam' }
    ];
    Object.defineProperty(select, 'selectedOptions', {
        get() { return [select.options.find(option => option.value === select.value) || select.options[0]]; }
    });
    for (let level = 1; level <= 3; level++) {
        const radio = add(`radioCap${level}`);
        radio.checked = false;
        add(`labelCap${level}`, fakeElement('category-level-choice'));
    }
    add('vungChonDanhMucCha', fakeElement('hidden'));
    add('bannerThemConNhanh', fakeElement('hidden'));
    add('tenDanhMucChaText');
    add('modalThemTitle');
    add('modalThemSubtitle');
    add('capDoDuKien');
    add('tenDanhMucInput');
    add('duongDanSlugInput');
    const parentTrigger = add('parentComboboxTrigger');
    parentTrigger.attributes = {};
    parentTrigger.setAttribute = (name, value) => { parentTrigger.attributes[name] = value; };
    add('parentComboboxLabel', fakeElement('text-slate-500'));
    add('parentComboboxPanel', fakeElement('hidden'));
    add('parentComboboxSearch');
    const parentList = add('parentComboboxList');
    parentList.children = [];
    parentList.appendChild = child => parentList.children.push(child);
    Object.defineProperty(parentList, 'innerHTML', {
        get() { return ''; },
        set() { parentList.children = []; }
    });
    add('parentComboboxError');
    const modal = add('modalThemDanhMuc', fakeElement('hidden'));
    modal.parentElement = body;

    const document = {
        body,
        getElementById: id => elements.get(id) || null,
        createElement: () => {
            const el = fakeElement();
            el.attributes = {};
            el.setAttribute = (name, value) => { el.attributes[name] = value; };
            return el;
        },
        addEventListener() {},
        querySelectorAll: () => []
    };
    const scripts = [...listContent.matchAll(/<script(?:\s[^>]*)?>([\s\S]*?)<\/script>/g)];
    const mainScript = scripts.find(([, script]) => script.includes('function thayDoiCapDo'));
    const context = {
        document, setTimeout: callback => callback(), alert() {}, confirm: () => true,
        chuanBiModalThem() {}
    };
    vm.runInNewContext(mainScript[1], context);

    select.value = 'child-2';
    context.thayDoiCapDo('2');
    assert.equal(elements.get('radioCap2').checked, true);
    assert.equal(elements.get('labelCap2').classList.contains('is-active'), true);
    assert.equal(elements.get('labelCap1').classList.contains('is-active'), false);
    assert.equal(elements.get('vungChonDanhMucCha').classList.contains('hidden'), false);
    assert.equal(select.required, true);
    assert.deepEqual(select.options.slice(1).map(option => option.hidden), [false, true]);
    assert.equal(select.value, '', 'a previously selected level-2 parent is cleared for level 2');
    assert.equal(parentList.children.length, 1);
    assert.equal(parentList.children[0].textContent, 'Thời trang');

    context.chonDanhMucCha('root-1');
    assert.equal(select.value, 'root-1');
    assert.equal(elements.get('parentComboboxLabel').textContent, 'Thời trang');

    context.tuDongTaoSlugDanhMuc('Áo Polo Nam');
    assert.equal(elements.get('duongDanSlugInput').value, 'ao-polo-nam');

    select.value = 'root-1';
    context.thayDoiCapDo('3');
    assert.deepEqual(select.options.slice(1).map(option => option.hidden), [true, false]);
    assert.equal(select.value, '', 'a level-1 parent is cleared for level 3');
    select.value = 'child-2';
    context.capNhatCapDoDuKien();
    assert.match(elements.get('modalThemTitle').textContent, /cấp 3/);

    context.thayDoiCapDo('1');
    assert.equal(elements.get('vungChonDanhMucCha').classList.contains('hidden'), true);
    assert.equal(select.required, false);
    assert.equal(select.value, '', 'level 1 hides and clears the parent');
    assert.deepEqual(select.options.slice(1).map(option => option.hidden), [true, true]);

    context.moModalThemCon('root-1', 'Danh mục gốc');
    assert.equal(elements.get('radioCap2').checked, true);
    assert.equal(select.value, 'root-1');
    assert.deepEqual(select.options.slice(1).map(option => option.hidden), [false, true]);

    context.moModalThemCon('child-2', 'Danh mục cấp 2');
    assert.equal(elements.get('radioCap3').checked, true);
    assert.equal(select.value, 'child-2');
    assert.deepEqual(select.options.slice(1).map(option => option.hidden), [true, false]);

    let onDomReady;
    context.window = { addEventListener: (event, callback) => { if (event === 'DOMContentLoaded') onDomReady = callback; } };
    const reopenScript = scripts.find(([, script]) => script.includes("window.addEventListener('DOMContentLoaded'"));
    vm.runInNewContext(reopenScript[1], context);
    onDomReady();
    assert.equal(elements.get('radioCap3').checked, true, 'validation reopen keeps the submitted level');
    assert.equal(select.value, 'child-2', 'validation reopen preserves a matching parent');
    assert.deepEqual(select.options.slice(1).map(option => option.hidden), [true, false]);
    assert.equal(modal.classList.contains('hidden'), false, 'validation reopen shows the modal');
});

test('category edit keeps hierarchy, fields, status, child list, endpoints, and slug behavior', () => {
    assert.match(detailContent, /action="\/admin\/danh-muc\/update" method="post"[^>]*novalidate/);
    for (const field of ['id', 'thuTuHienThi', 'tenDanhMuc', 'duongDanSlug', 'maDanhMucCha', 'kichHoat']) {
        assert.ok(detailContent.includes(`th:field="*{${field}}"`), `edit form keeps ${field}`);
    }
    assert.match(detailContent, /danhMuc\.maDanhMucCha != null/);
    assert.match(detailContent, /th:href="@\{\/admin\/danh-muc\/hien-thi\(editId=\$\{danhMuc\.maDanhMucCha\}\)\}"/);
    assert.match(detailContent, /th:each="dm : \$\{listDanhMucChaHopLe\}"/);
    assert.ok(detailContent.includes('dm.duongDanPhanCap'));
    assert.match(detailContent, /th:each="con : \$\{danhMucConList\}"/);
    assert.match(detailContent, /th:href="@\{\/admin\/danh-muc\/hien-thi\(editId=\$\{con\.id\}\)\}"/);
    assert.match(listContent, /id="categoryEditOnLoad"[\s\S]*?editDanhMuc\.id/);
    assert.match(listContent, /if \(category\) moModalSua\(category\)/);
    assert.match(categoryController, /@RequestParam\(required = false\) Long editId/);
    assert.match(categoryController, /model\.addAttribute\("editDanhMuc", danhMucService\.layTheoId\(editId\)\)/);
    assert.match(detailContent, /th:field="\*\{thuTuHienThi\}"/);
    assert.match(detailContent, /function tuDongTaoSlugDanhMuc\(str\)/);
    assert.match(detailContent, /function taiLaiSlugTheoTen\(\)/);
    assert.match(detailContent, /function taoSlug\(str\)/);
    assert.match(detailContent, /document\.getElementById\('duongDanSlugInput'\)\?\.addEventListener\('input'/);

    const scripts = [...detailContent.matchAll(/<script(?:\s[^>]*)?>([\s\S]*?)<\/script>/g)];
    assert.ok(scripts.length >= 1);
    for (const [, script] of scripts) assert.doesNotThrow(() => new Function(script));
});

test('category name subtitles show slugs while the tree hierarchy path stays separate', () => {
    const viewTabs = listContent.slice(
        listContent.indexOf('<!-- 4. CHUYỂN ĐỔI CHẾ ĐỘ XEM'),
        listContent.indexOf('<!-- Thao tác nhanh cho Tree View')
    );
    assert.doesNotMatch(viewTabs, /<i\b|fa-folder-tree|fa-table-list/);

    const tableNameCell = listContent.slice(
        listContent.indexOf('<!-- Cột Tên danh mục'),
        listContent.indexOf('<!-- Cột Phân cấp')
    );
    assert.doesNotMatch(tableNameCell, /data-category-slug-text|duongDanPhanCap/);
    assert.match(tableNameCell, /data-category-name-text th:text="\$\{dm\.tenDanhMuc\}"/);
    assert.match(tableNameCell, /data-category-slug-path[\s\S]*?dm\.duongDanSlugPhanCap/);

    const tableHierarchyCell = listContent.slice(
        listContent.indexOf('<!-- Cột Phân cấp'),
        listContent.indexOf('<!-- Số lượng sản phẩm')
    );
    assert.doesNotMatch(tableHierarchyCell, /<i\b|fa-layer-group|fa-sitemap|category-root-tag|rounded-full/);
    assert.match(tableHierarchyCell, /data-category-parent-name/);
    assert.match(tableHierarchyCell, /Danh mục gốc \(Cấp '/);

    assert.match(treeNodeTemplate, /class="category-tree-slug" data-category-slug-text th:text="\$\{node\.duongDanSlug\}"/);
    assert.match(treeNodeTemplate, /class="category-tree-path" data-category-path[\s\S]*?node\.duongDanPhanCap/);
    assert.match(categoryEditScript, /path\.textContent = descendant\.path/);
    const pageHeader = listContent.slice(listContent.indexOf('class="category-page-header'), listContent.indexOf('<!-- 2. THỐNG KÊ'));
    const detailHeader = detailContent.slice(detailContent.indexOf('<!-- Header -->'), detailContent.indexOf('<!-- Breadcrumb Phân cấp'));
    assert.doesNotMatch(pageHeader, /category-page-icon|fa-folder-tree/);
    assert.doesNotMatch(detailHeader, /category-page-icon|fa-folder-tree/);
});

test('category modal edit submission stays on page and refreshes only the visible listing', () => {
    assert.match(listContent, /id="categoryForm" data-mode="add"[\s\S]*?action="\/admin\/danh-muc\/add" method="post"/);
    assert.match(listContent, /category-edit-modal\.js/);
    assert.match(categoryEditScript, /if \(form\.dataset\.mode !== 'edit'\) return;/);
    assert.match(categoryEditScript, /event\.preventDefault\(\)/);
    assert.match(categoryEditScript, /method: 'POST'/);
    assert.match(categoryEditScript, /'Content-Type': 'application\/json'/);
    assert.match(categoryEditScript, /if \(!response\.ok\) \{\s*showErrors\(data\);\s*return;/);
    assert.match(categoryEditScript, /if \(rowName\) rowName\.textContent = data\.tenDanhMuc/);
    assert.match(categoryEditScript, /if \(rowSlugPath\) rowSlugPath\.textContent = data\.duongDanSlugPhanCap \|\| data\.duongDanSlug/);
    assert.match(categoryEditScript, /if \(descendantSlugPath && descendant\.slugPath\) descendantSlugPath\.textContent = descendant\.slugPath/);
    assert.doesNotMatch(categoryEditScript, /row\.querySelector\('\[data-category-priority\]'\)/);
    assert.match(categoryEditScript, /win\.setCategoryStatusState\?\.\(data\.id, data\.kichHoat\)/);
    assert.match(categoryEditScript, /await refreshListing\(\)/);
    assert.match(categoryEditScript, /listing\.replaceWith\(replacement\)/);
    assert.match(categoryEditScript, /win\.initializeCategoryTree\?\.\(replacement\)/);
    assert.match(categoryEditScript, /if \(success\) \{\s*success\.textContent = message;\s*success\.classList\.remove\('hidden'\)/);
});
