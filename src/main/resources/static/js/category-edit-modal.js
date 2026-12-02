(function (win, doc) {
    const form = doc.getElementById('categoryForm');
    if (!form) return;

    win.chuanBiModalThem = function () {
        form.reset();
        form.dataset.mode = 'add';
        form.setAttribute('action', '/admin/danh-muc/add');
        doc.getElementById('editCategoryId').disabled = true;
        doc.getElementById('editMaDanhMucCha').disabled = true;
        doc.getElementById('editPriority').disabled = true;
        doc.getElementById('duongDanSlugInput').dataset.daSuaThuCong = 'false';
        doc.querySelectorAll('[data-edit-only]').forEach(field => { field.hidden = true; });
        doc.getElementById('categoryHierarchyEditor').classList.remove('hidden');
        doc.querySelectorAll('[name="capDoPhanLoai"]').forEach(input => { input.disabled = false; });
        const parentSelect = doc.getElementById('selectDanhMucCha');
        parentSelect.disabled = false;
        parentSelect.value = '';
        doc.getElementById('vungChonDanhMucCha').classList.add('hidden');
        doc.getElementById('bannerThemConNhanh').classList.add('hidden');
        doc.getElementById('modalThemTitle').textContent = 'Thêm mới danh mục';
        doc.getElementById('modalThemSubtitle').textContent = 'Tạo danh mục gốc hoặc danh mục đến cấp 3';
        doc.querySelector('#categoryFormSubmit span').textContent = 'Lưu danh mục';
        const statusCheckbox = doc.querySelector('[name="kichHoat"]');
        if (statusCheckbox) statusCheckbox.checked = true;
        win.thayDoiCapDo?.('1');
        win.dongBoComboboxCha?.();
        win.xoaLoiModalDanhMuc?.();
    };

    win.moModalSua = function (button) {
        if (!button) return;
        const data = button.dataset;
        form.dataset.mode = 'edit';
        form.setAttribute('action', '/admin/danh-muc/api/update');
        const parentId = data.categoryParentId || '';
        const level = Number(data.categoryLevel) || (parentId ? 2 : 1);

        const idField = doc.getElementById('editCategoryId');
        idField.value = data.categoryEditId;
        idField.disabled = false;
        const parentField = doc.getElementById('editMaDanhMucCha');
        parentField.value = parentId;
        parentField.disabled = false;
        const priority = doc.getElementById('editPriority');
        priority.value = data.categoryPriority || '0';
        priority.disabled = false;
        doc.querySelectorAll('[data-edit-only]').forEach(field => { field.hidden = false; });
        doc.getElementById('categoryHierarchyEditor').classList.remove('hidden');
        doc.querySelectorAll('[name="capDoPhanLoai"]').forEach(input => {
            input.disabled = true;
            input.checked = input.value === String(level);
        });
        const parentSelect = doc.getElementById('selectDanhMucCha');
        parentSelect.value = parentId;
        win.thayDoiCapDo?.(String(level));
        parentSelect.value = parentId;
        parentSelect.disabled = true;
        doc.getElementById('vungChonDanhMucCha').classList.toggle('hidden', level === 1);
        doc.getElementById('tenDanhMucInput').value = data.categoryName || '';
        doc.getElementById('duongDanSlugInput').value = data.categorySlug || '';
        doc.getElementById('duongDanSlugInput').dataset.daSuaThuCong = 'false';
        doc.querySelector('[name="kichHoat"]').checked = data.categoryActive === 'true';
        doc.getElementById('bannerThemConNhanh').classList.add('hidden');
        doc.getElementById('modalThemTitle').textContent = 'Chỉnh sửa danh mục';
        doc.getElementById('modalThemSubtitle').textContent = 'Cập nhật tên, slug, thứ tự và trạng thái';
        doc.querySelector('#categoryFormSubmit span').textContent = 'Lưu thay đổi';
        win.dongBoComboboxCha?.();
        win.xoaLoiModalDanhMuc?.();
        win.moModal?.('modalThemDanhMuc');
        doc.getElementById('tenDanhMucInput').focus();
    };

    function matching(selector, id, key) {
        return Array.from(doc.querySelectorAll(selector) || [])
            .filter(element => element.dataset[key] === String(id));
    }

    function showErrors(data) {
        const box = doc.getElementById('categoryEditError');
        const fieldErrors = data.fieldErrors || {};
        Object.entries(fieldErrors).forEach(([field, message]) => {
            const target = doc.querySelector(`[data-field-error="${field}"]`);
            if (target) target.textContent = message;
        });
        if (box) {
            box.textContent = data.message || 'Không thể cập nhật danh mục.';
            box.classList.remove('hidden');
        }
    }

    function updateCategory(data) {
        const id = String(data.id);
        const row = matching('[data-category-row-id]', id, 'categoryRowId')[0];
        if (row) {
            row.dataset.categoryParentId = data.maDanhMucCha ?? '';
            const rowName = row.querySelector('[data-category-name-text]');
            if (rowName) rowName.textContent = data.tenDanhMuc;
            const rowSlug = row.querySelector('[data-category-slug-text]');
            if (rowSlug) rowSlug.textContent = data.duongDanSlug;
            const rowPath = row.querySelector('[data-category-path]');
            if (rowPath) rowPath.textContent = data.duongDanPhanCap;
            const rowSlugPath = row.querySelector('[data-category-slug-path]');
            if (rowSlugPath) rowSlugPath.textContent = data.duongDanSlugPhanCap || data.duongDanSlug;
        }

        const node = matching('[data-category-node-id]', id, 'categoryNodeId')[0];
        if (node) {
            node.dataset.categoryParentId = data.maDanhMucCha ?? '';
            node.querySelector('[data-category-name-text]').textContent = data.tenDanhMuc;
            node.querySelector('[data-category-slug-text]').textContent = data.duongDanSlug;
            node.querySelector('[data-category-priority]').textContent = `Ưu tiên ${data.thuTuHienThi}`;
            const path = node.querySelector('[data-category-path]');
            if (path) path.textContent = data.duongDanPhanCap;
        }

        for (const descendant of data.descendantPaths || []) {
            const descendantNode = matching('[data-category-node-id]', descendant.id, 'categoryNodeId')[0];
            const path = descendantNode?.querySelector('[data-category-path]');
            if (path) path.textContent = descendant.path;

            const descendantRow = matching('[data-category-row-id]', descendant.id, 'categoryRowId')[0];
            const parentName = descendantRow?.querySelector('[data-category-parent-name]');
            if (parentName) parentName.textContent = `Cấp ${descendant.capDo} · Cha: ${descendant.parentName}`;
            const descendantSlugPath = descendantRow?.querySelector('[data-category-slug-path]');
            if (descendantSlugPath && descendant.slugPath) descendantSlugPath.textContent = descendant.slugPath;
        }

        matching('[data-category-edit]', id, 'categoryEditId').forEach(button => {
            button.dataset.categoryName = data.tenDanhMuc;
            button.dataset.categorySlug = data.duongDanSlug;
            button.dataset.categoryParentId = data.maDanhMucCha == null ? '' : String(data.maDanhMucCha);
            button.dataset.categoryParentName = data.parentName || '';
            button.dataset.categoryLevel = String(data.capDo);
            button.dataset.categoryPriority = String(data.thuTuHienThi);
            button.dataset.categoryActive = String(data.kichHoat);
            button.setAttribute('aria-label', `Sửa danh mục ${data.tenDanhMuc}`);
        });
        matching('[data-category-status-toggle]', id, 'categoryId')
            .forEach(button => { button.dataset.categoryName = data.tenDanhMuc; });
        const treeToggle = doc.getElementById(`tree-toggle-${id}`);
        if (treeToggle) {
            treeToggle.dataset.categoryName = data.tenDanhMuc;
            treeToggle.setAttribute('aria-label',
                `${treeToggle.getAttribute('aria-expanded') === 'true' ? 'Thu gọn' : 'Mở'} danh mục con của ${data.tenDanhMuc}`);
        }
        win.setCategoryParentState?.(data.id, data.maDanhMucCha);
        win.setCategoryStatusState?.(data.id, data.kichHoat);
    }

    async function refreshListing() {
        const listing = doc.getElementById('categoryListing');
        if (!listing) return;
        const expandedIds = Array.from(listing.querySelectorAll?.('[data-tree-toggle]') || [])
            .filter(toggle => toggle.getAttribute('aria-expanded') === 'true')
            .map(toggle => toggle.dataset.nodeId);
        const url = new win.URL(win.location.href);
        url.pathname = '/admin/danh-muc/api/listing';
        const response = await win.fetch(url.toString(), {
            method: 'GET',
            headers: { Accept: 'text/html' }
        });
        if (!response.ok) throw new Error('Không thể làm mới danh sách danh mục.');
        const template = doc.createElement('template');
        template.innerHTML = await response.text();
        const replacement = template.content.querySelector('#categoryListing');
        if (!replacement) throw new Error('Phản hồi danh sách danh mục không hợp lệ.');
        listing.replaceWith(replacement);
        win.initializeCategoryTree?.(replacement);
        expandedIds.forEach(id => {
            const toggle = doc.getElementById(`tree-toggle-${id}`);
            if (toggle && toggle.getAttribute('aria-expanded') !== 'true'
                    && doc.getElementById(`children-${id}`)) {
                win.toggleCayDanhMuc?.(id);
            }
        });
    }

    form.addEventListener('submit', async event => {
        if (form.dataset.mode !== 'edit') return;
        event.preventDefault();
        const submit = doc.getElementById('categoryFormSubmit');
        const box = doc.getElementById('categoryEditError');
        doc.querySelectorAll('[data-field-error]').forEach(error => error.textContent = '');
        if (box) {
            box.textContent = '';
            box.classList.add('hidden');
        }
        if (submit) submit.disabled = true;

        try {
            const priorityValue = doc.getElementById('editPriority').value;
            const response = await win.fetch(form.action, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
                body: JSON.stringify({
                    id: Number(doc.getElementById('editCategoryId').value),
                    maDanhMucCha: doc.getElementById('editMaDanhMucCha').value
                        ? Number(doc.getElementById('editMaDanhMucCha').value) : null,
                    tenDanhMuc: doc.getElementById('tenDanhMucInput').value,
                    duongDanSlug: doc.getElementById('duongDanSlugInput').value,
                    thuTuHienThi: priorityValue === '' ? null : Number(priorityValue),
                    kichHoat: doc.querySelector('[name="kichHoat"]').checked
                })
            });
            const data = await response.json();
            if (!response.ok) {
                showErrors(data);
                return;
            }

            updateCategory(data);
            let message = `Đã cập nhật danh mục ${data.tenDanhMuc}.`;
            try {
                await refreshListing();
            } catch (error) {
                message += ' Không thể làm mới danh sách; vui lòng tải lại trang để xem đầy đủ thay đổi.';
            }
            const announcement = doc.getElementById('categoryStatusAnnouncement');
            if (announcement) announcement.textContent = message;
            const success = doc.getElementById('categoryEditSuccess');
            if (success) {
                success.textContent = message;
                success.classList.remove('hidden');
            }
            win.dongModal?.('modalThemDanhMuc');
        } catch (error) {
            showErrors({ message: error.message || 'Không thể cập nhật danh mục. Vui lòng thử lại.' });
        } finally {
            if (submit) submit.disabled = false;
        }
    });
})(window, document);
