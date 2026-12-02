const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const script = fs.readFileSync(
    path.resolve(__dirname, '../../main/resources/static/js/category-edit-modal.js'),
    'utf8'
);

function classes(initial = '') {
    const names = new Set(initial.split(/\s+/).filter(Boolean));
    return {
        add: (...values) => values.forEach(value => names.add(value)),
        remove: (...values) => values.forEach(value => names.delete(value)),
        toggle(value, force) {
            const next = force === undefined ? !names.has(value) : force;
            if (next) names.add(value);
            else names.delete(value);
            return next;
        },
        contains: value => names.has(value)
    };
}

function createPage(fetch, mode = 'edit') {
    const fields = {
        rowName: { textContent: '' },
        rowSlugPath: { textContent: '' },
        nodeName: { textContent: '' },
        nodeSlug: { textContent: '' },
        nodePriority: { textContent: '' },
        nodePath: { textContent: '' },
        descendantPath: { textContent: '' },
        descendantSlugPath: { textContent: '' },
        parentName: { textContent: '' },
        nameError: { textContent: '' },
        slugError: { textContent: '' },
        priorityError: { textContent: '' }
    };
    const row = {
        dataset: { categoryRowId: '27', categoryParentId: '5' },
        querySelector: selector => ({
            '[data-category-name-text]': fields.rowName,
            '[data-category-slug-path]': fields.rowSlugPath,
            '[data-category-parent-name]': fields.parentName
        }[selector] || null)
    };
    const node = {
        dataset: { categoryNodeId: '27', categoryParentId: '5' },
        querySelector: selector => ({
            '[data-category-name-text]': fields.nodeName,
            '[data-category-slug-text]': fields.nodeSlug,
            '[data-category-priority]': fields.nodePriority,
            '[data-category-path]': fields.nodePath
        }[selector] || null)
    };
    const descendantRow = {
        dataset: { categoryRowId: '28' },
        querySelector: selector => ({
            '[data-category-parent-name]': fields.parentName,
            '[data-category-slug-path]': fields.descendantSlugPath
        }[selector] || null)
    };
    const descendantNode = {
        dataset: { categoryNodeId: '28' },
        querySelector: selector => selector === '[data-category-path]' ? fields.descendantPath : null
    };
    const editButton = {
        dataset: {
            categoryEditId: '27', categoryName: 'Tên cũ', categorySlug: 'ten-cu',
            categoryParentId: '5', categoryParentName: 'Cha cũ', categoryLevel: '2',
            categoryPriority: '1', categoryActive: 'true'
        },
        attributes: {},
        setAttribute(name, value) { this.attributes[name] = value; }
    };
    const statusButton = { dataset: { categoryId: '27', categoryName: 'Old name' } };
    const treeToggle = {
        dataset: { categoryName: 'Old name' },
        attributes: { 'aria-expanded': 'false' },
        getAttribute(name) { return this.attributes[name]; },
        setAttribute(name, value) { this.attributes[name] = value; }
    };
    const expandedToggle = {
        dataset: { nodeId: '1' },
        getAttribute: () => 'true'
    };
    const refreshedToggle = {
        attributes: { 'aria-expanded': 'false' },
        getAttribute(name) { return this.attributes[name]; },
        setAttribute(name, value) { this.attributes[name] = value; }
    };
    const replacement = { querySelectorAll: () => [] };
    const listing = {
        querySelectorAll: () => [expandedToggle],
        replaceWith(next) { this.replacedWith = next; }
    };
    const submitLabel = { textContent: 'Lưu danh mục' };
    const form = {
        dataset: { mode },
        action: '/admin/danh-muc/api/update',
        listeners: {},
        resetCount: 0,
        addEventListener(name, listener) { this.listeners[name] = listener; },
        setAttribute(name, value) { if (name === 'action') this.action = value; },
        reset() {
            this.resetCount++;
            values.editCategoryId.value = '';
            values.editMaDanhMucCha.value = '';
            values.tenDanhMucInput.value = '';
            values.duongDanSlugInput.value = '';
            values.editPriority.value = '0';
            values.statusCheckbox.checked = true;
        }
    };
    const submit = { disabled: false };
    const errorBox = { textContent: '', classList: classes('hidden') };
    const success = { textContent: '', classList: classes('hidden') };
    const announcement = { textContent: '' };
    const hierarchyEditor = { classList: classes('hidden') };
    const parentRegion = { classList: classes('hidden') };
    const banner = { classList: classes() };
    const editOnly = { hidden: true };
    const parentSelect = { value: '', disabled: false };
    const radios = [1, 2, 3].map(value => ({ value: String(value), checked: false, disabled: false }));
    const values = {
        editCategoryId: { value: '27', disabled: true },
        editMaDanhMucCha: { value: '5', disabled: true },
        tenDanhMucInput: { value: 'Áo mới', focus() { this.focused = true; } },
        duongDanSlugInput: { value: 'ao-moi', dataset: {} },
        editPriority: { value: '4', disabled: true },
        statusCheckbox: { checked: false }
    };
    const elements = {
        categoryForm: form,
        categoryFormSubmit: submit,
        categoryEditError: errorBox,
        categoryEditSuccess: success,
        categoryStatusAnnouncement: announcement,
        categoryListing: listing,
        editCategoryId: values.editCategoryId,
        editMaDanhMucCha: values.editMaDanhMucCha,
        tenDanhMucInput: values.tenDanhMucInput,
        duongDanSlugInput: values.duongDanSlugInput,
        editPriority: values.editPriority,
        categoryHierarchyEditor: hierarchyEditor,
        selectDanhMucCha: parentSelect,
        vungChonDanhMucCha: parentRegion,
        bannerThemConNhanh: banner,
        modalThemTitle: { textContent: '' },
        modalThemSubtitle: { textContent: '' },
        'tree-toggle-27': treeToggle,
        'tree-toggle-1': refreshedToggle,
        'children-1': {}
    };
    const fieldErrors = [fields.nameError, fields.slugError, fields.priorityError];
    const doc = {
        getElementById: id => elements[id] || null,
        createElement(name) {
            assert.equal(name, 'template');
            return {
                content: { querySelector: selector => selector === '#categoryListing' ? replacement : null },
                set innerHTML(value) { this.html = value; },
                get innerHTML() { return this.html; }
            };
        },
        querySelector: selector => {
            if (selector === '[name="kichHoat"]') return values.statusCheckbox;
            if (selector === '[data-field-error="tenDanhMuc"]') return fields.nameError;
            if (selector === '[data-field-error="duongDanSlug"]') return fields.slugError;
            if (selector === '[data-field-error="thuTuHienThi"]') return fields.priorityError;
            if (selector === '#categoryFormSubmit span') return submitLabel;
            return null;
        },
        querySelectorAll(selector) {
            if (selector === '[data-field-error]') return fieldErrors;
            if (selector === '[data-category-row-id]') return [row, descendantRow];
            if (selector === '[data-category-node-id]') return [node, descendantNode];
            if (selector === '[data-category-edit]') return [editButton];
            if (selector === '[data-category-status-toggle]') return [statusButton];
            if (selector === '[data-category-status-toggle][data-category-id="27"]') return [statusButton];
            if (selector === '[name="capDoPhanLoai"]') return radios;
            if (selector === '[data-edit-only]') return [editOnly];
            return [];
        }
    };
    const cacheWrites = [];
    const parentWrites = [];
    const closed = [];
    const opened = [];
    const toggled = [];
    const initializedTrees = [];
    let comboboxSyncs = 0;
    const window = {
        URL,
        location: { href: 'https://example.test/admin/danh-muc/hien-thi?cheDoXem=cay&ten=ao&kichHoat=false&maDanhMucCha=5&capDo=3&showOthers=true' },
        fetch,
        setCategoryStatusState: (id, active) => cacheWrites.push([id, active]),
        setCategoryParentState: (id, parentId) => parentWrites.push([id, parentId]),
        dongModal: id => closed.push(id),
        moModal: id => opened.push(id),
        initializeCategoryTree: tree => initializedTrees.push(tree),
        thayDoiCapDo: level => parentRegion.classList.toggle('hidden', Number(level) === 1),
        dongBoComboboxCha: () => { comboboxSyncs++; },
        toggleCayDanhMuc: id => {
            toggled.push(String(id));
            refreshedToggle.setAttribute('aria-expanded', 'true');
        }
    };
    vm.runInNewContext(script, { window, document: doc });

    return {
        announcement, cacheWrites, closed, editButton, editOnly, errorBox, fields, form, hierarchyEditor,
        listing, location: window.location, parentRegion, parentSelect, parentWrites, radios, replacement, refreshedToggle,
        opened, submit, submitLabel, success, statusButton, treeToggle, toggled, initializedTrees, values,
        get comboboxSyncs() { return comboboxSyncs; },
        get submitHandler() { return form.listeners.submit; },
        get moModalSua() { return window.moModalSua; },
        get chuanBiModalThem() { return window.chuanBiModalThem; }
    };
}

test('edit POST refreshes the filtered hierarchy in place and updates rows, paths and status', async () => {
    const saved = {
        id: 27,
        tenDanhMuc: 'Áo mới',
        duongDanSlug: 'ao-moi',
        thuTuHienThi: 4,
        kichHoat: false,
        maDanhMucCha: 5,
        tenDanhMucCha: 'Cha mới',
        parentName: 'Cha mới',
        capDo: 2,
        duongDanPhanCap: 'Thời trang › Áo mới',
        duongDanSlugPhanCap: 'thoi-trang › ao-moi',
        descendantPaths: [{
            id: 28,
            path: 'Thời trang › Áo mới › Quần',
            slugPath: 'thoi-trang › ao-moi › quan',
            parentName: 'Áo mới',
            capDo: 3
        }]
    };
    let request;
    let refreshRequest;
    const page = createPage(async (url, options) => {
        if (options.method === 'GET') {
            refreshRequest = { url, options };
            return { ok: true, text: async () => '<div id="categoryListing">updated categories</div>' };
        }
        request = { url, options };
        return { ok: true, json: async () => saved };
    });
    const event = { prevented: false, preventDefault() { this.prevented = true; } };

    await page.submitHandler(event);

    assert.equal(event.prevented, true);
    assert.equal(request.url, '/admin/danh-muc/api/update');
    assert.equal(request.options.method, 'POST');
    assert.equal(request.options.headers['Content-Type'], 'application/json');
    assert.deepEqual(JSON.parse(request.options.body), {
        id: 27, maDanhMucCha: 5, tenDanhMuc: 'Áo mới', duongDanSlug: 'ao-moi',
        thuTuHienThi: 4, kichHoat: false
    });
    assert.equal(new URL(refreshRequest.url).pathname, '/admin/danh-muc/api/listing');
    assert.equal(new URL(refreshRequest.url).search,
        '?cheDoXem=cay&ten=ao&kichHoat=false&maDanhMucCha=5&capDo=3&showOthers=true');
    assert.equal(refreshRequest.options.headers.Accept, 'text/html');
    assert.equal(page.listing.replacedWith, page.replacement);
    assert.deepEqual(page.initializedTrees, [page.replacement]);
    assert.deepEqual(page.toggled, ['1']);
    assert.equal(page.fields.rowName.textContent, 'Áo mới');
    assert.equal(page.fields.rowSlugPath.textContent, 'thoi-trang › ao-moi');
    assert.equal(page.fields.nodeName.textContent, 'Áo mới');
    assert.equal(page.fields.nodeSlug.textContent, 'ao-moi');
    assert.equal(page.fields.nodePriority.textContent, 'Ưu tiên 4');
    assert.equal(page.fields.descendantPath.textContent, 'Thời trang › Áo mới › Quần');
    assert.equal(page.fields.descendantSlugPath.textContent, 'thoi-trang › ao-moi › quan');
    assert.equal(page.fields.parentName.textContent, 'Cấp 3 · Cha: Áo mới');
    assert.equal(page.editButton.dataset.categoryName, 'Áo mới');
    assert.equal(page.editButton.dataset.categoryParentId, '5');
    assert.equal(page.statusButton.dataset.categoryName, 'Áo mới');
    assert.deepEqual(page.cacheWrites, [[27, false]]);
    assert.deepEqual(page.parentWrites, [[27, 5]]);
    assert.deepEqual(page.closed, ['modalThemDanhMuc']);
    assert.equal(page.announcement.textContent, 'Đã cập nhật danh mục Áo mới.');
    assert.equal(page.success.textContent, 'Đã cập nhật danh mục Áo mới.');
    assert.equal(page.success.classList.contains('hidden'), false);
    assert.equal(page.submit.disabled, false);
});

test('a parent move refreshes the fragment and updates descendant paths and depth', async () => {
    let refreshUrl;
    const page = createPage(async (url, options) => options.method === 'GET'
        ? (refreshUrl = url, { ok: true, text: async () => '<div id="categoryListing">moved branch</div>' })
        : {
            ok: true,
            json: async () => ({
                id: 27, tenDanhMuc: 'Áo mới', duongDanSlug: 'ao-moi', thuTuHienThi: 4,
                kichHoat: true, maDanhMucCha: null, parentName: null, capDo: 1,
                duongDanPhanCap: 'Áo mới',
                descendantPaths: [{ id: 28, path: 'Áo mới › Quần', parentName: 'Áo mới', capDo: 2 }]
            })
        });
    page.location.href = 'https://example.test/admin/danh-muc/hien-thi?cheDoXem=bang&page=1&ten=ao';
    page.values.editMaDanhMucCha.value = '';

    await page.submitHandler({ preventDefault() {} });

    assert.equal(page.listing.replacedWith, page.replacement);
    assert.equal(new URL(refreshUrl).search, '?cheDoXem=bang&page=1&ten=ao');
    assert.deepEqual(page.parentWrites, [[27, null]]);
    assert.equal(page.fields.descendantPath.textContent, 'Áo mới › Quần');
    assert.equal(page.fields.parentName.textContent, 'Cấp 2 · Cha: Áo mới');
});

test('failed edit shows server field and form errors without closing or refreshing', async () => {
    let calls = 0;
    const page = createPage(async () => {
        calls++;
        return {
            ok: false,
            json: async () => ({
                message: 'Slug đã được sử dụng.',
                fieldErrors: { duongDanSlug: 'Slug đã được sử dụng.' }
            })
        };
    });

    await page.submitHandler({ preventDefault() {} });

    assert.equal(calls, 1);
    assert.equal(page.fields.slugError.textContent, 'Slug đã được sử dụng.');
    assert.equal(page.errorBox.textContent, 'Slug đã được sử dụng.');
    assert.equal(page.errorBox.classList.contains('hidden'), false);
    assert.equal(page.closed.length, 0);
    assert.equal(page.listing.replacedWith, undefined);
    assert.equal(page.cacheWrites.length, 0);
    assert.equal(page.announcement.textContent, '');
    assert.equal(page.success.classList.contains('hidden'), true);
    assert.equal(page.submit.disabled, false);
});

test('edit mode prefills category fields and disables level and parent controls', () => {
    const page = createPage(async () => { throw new Error('No request expected'); });

    page.moModalSua(page.editButton);

    assert.equal(page.form.dataset.mode, 'edit');
    assert.equal(page.form.action, '/admin/danh-muc/api/update');
    assert.equal(page.values.editCategoryId.value, '27');
    assert.equal(page.values.editCategoryId.disabled, false);
    assert.equal(page.values.editMaDanhMucCha.value, '5');
    assert.equal(page.values.tenDanhMucInput.value, 'Tên cũ');
    assert.equal(page.values.duongDanSlugInput.value, 'ten-cu');
    assert.equal(page.values.editPriority.value, '1');
    assert.equal(page.values.statusCheckbox.checked, true);
    assert.equal(page.parentSelect.value, '5');
    assert.equal(page.parentSelect.disabled, true);
    assert.deepEqual(page.radios.map(radio => radio.disabled), [true, true, true]);
    assert.equal(page.radios[1].checked, true);
    assert.equal(page.hierarchyEditor.classList.contains('hidden'), false);
    assert.equal(page.parentRegion.classList.contains('hidden'), false);
    assert.equal(page.editOnly.hidden, false);
    assert.equal(page.values.editPriority.disabled, false);
    assert.equal(page.submitLabel.textContent, 'Lưu thay đổi');
    assert.equal(page.comboboxSyncs, 1);
    assert.equal(page.opened[0], 'modalThemDanhMuc');
    assert.equal(page.values.tenDanhMucInput.focused, true);
});

test('opening add mode resets stale edit fields and re-enables hierarchy controls', () => {
    const page = createPage(async () => { throw new Error('Add mode must not use the edit API'); });
    page.moModalSua(page.editButton);
    page.values.tenDanhMucInput.value = 'stale edit name';
    page.values.editMaDanhMucCha.value = '99';
    page.values.statusCheckbox.checked = false;

    page.chuanBiModalThem();

    assert.equal(page.form.resetCount, 1);
    assert.equal(page.values.statusCheckbox.checked, true);
    assert.equal(page.form.dataset.mode, 'add');
    assert.equal(page.form.action, '/admin/danh-muc/add');
    assert.equal(page.values.editCategoryId.value, '');
    assert.equal(page.values.editCategoryId.disabled, true);
    assert.equal(page.values.editMaDanhMucCha.value, '');
    assert.equal(page.values.editMaDanhMucCha.disabled, true);
    assert.equal(page.values.tenDanhMucInput.value, '');
    assert.equal(page.values.duongDanSlugInput.value, '');
    assert.equal(page.values.editPriority.disabled, true);
    assert.equal(page.parentSelect.value, '');
    assert.equal(page.parentSelect.disabled, false);
    assert.deepEqual(page.radios.map(radio => radio.disabled), [false, false, false]);
    assert.equal(page.hierarchyEditor.classList.contains('hidden'), false);
    assert.equal(page.editOnly.hidden, true);
    assert.equal(page.submitLabel.textContent, 'Lưu danh mục');
    assert.equal(page.comboboxSyncs, 2);
});

test('create mode leaves the browser form submission untouched', async () => {
    const page = createPage(async () => { throw new Error('create must not use the edit API'); }, 'add');
    const event = { prevented: false, preventDefault() { this.prevented = true; } };

    await page.submitHandler(event);

    assert.equal(event.prevented, false);
});
