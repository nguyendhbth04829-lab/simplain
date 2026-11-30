(function (win, doc) {
    const state = win.categoryStatusState || new Map();
    const parents = win.categoryParentState || new Map();
    win.categoryStatusState = state;
    win.categoryParentState = parents;

    function updatePausedParentWarning() {
        const warning = doc.getElementById('pausedParentWarning');
        if (!warning) return;
        const parentsWithChildren = new Set(Array.from(parents.values()).filter(Boolean).map(String));
        const hasPausedParent = Array.from(state.entries())
            .some(([id, active]) => !active && parentsWithChildren.has(String(id)));
        warning.classList.toggle('hidden', !hasPausedParent);
        warning.setAttribute('aria-hidden', String(!hasPausedParent));
    }

    doc.querySelectorAll?.('[data-category-state]')?.forEach(category => {
        const id = String(category.dataset.categoryId);
        state.set(id, category.dataset.categoryActive === 'true');
        parents.set(id, category.dataset.categoryParentId || null);
    });

    function applyStatus(button, active) {
        const name = button.dataset.categoryName || 'danh mục';
        button.classList.toggle('status-badge-active', active);
        button.classList.toggle('status-badge-inactive', !active);
        button.setAttribute('aria-pressed', String(active));
        button.setAttribute('aria-label',
            `${active ? 'Còn hoạt động. Nhấn để tạm ngưng' : 'Tạm ngưng. Nhấn để kích hoạt'}: ${name}`);
        button.title = active ? 'Nhấn để tạm ngưng' : 'Nhấn để kích hoạt';
        button.querySelector('[data-status-label]').textContent = active ? 'Còn hoạt động' : 'Tạm ngưng';
        button.querySelector('[data-status-dot]').className = active
            ? 'pulse-dot bg-emerald-500'
            : 'pulse-dot bg-slate-400';
    }

    win.setCategoryStatusState = function (id, active, sourceButton) {
        const key = String(id);
        state.set(key, Boolean(active));
        const category = Array.from(doc.querySelectorAll?.('[data-category-state]') || [])
            .find(item => item.dataset.categoryId === key);
        if (category) category.dataset.categoryActive = String(Boolean(active));
        const buttons = doc.querySelectorAll?.(`[data-category-status-toggle][data-category-id="${key}"]`);
        let sourceUpdated = false;
        buttons?.forEach(button => {
            applyStatus(button, Boolean(active));
            if (button === sourceButton) sourceUpdated = true;
        });
        if (sourceButton && !sourceUpdated) applyStatus(sourceButton, Boolean(active));
        updatePausedParentWarning();
    };

    win.setCategoryParentState = function (id, parentId) {
        const key = String(id);
        parents.set(key, parentId == null || parentId === '' ? null : String(parentId));
        const category = Array.from(doc.querySelectorAll?.('[data-category-state]') || [])
            .find(item => item.dataset.categoryId === key);
        if (category) category.dataset.categoryParentId = parentId == null ? '' : String(parentId);
        updatePausedParentWarning();
    };

    doc.querySelectorAll?.('[data-category-status-toggle]')?.forEach(button => {
        state.set(String(button.dataset.categoryId), button.getAttribute('aria-pressed') === 'true');
    });
    updatePausedParentWarning();

    doc.addEventListener('click', async event => {
        const button = event.target.closest('[data-category-status-toggle]');
        if (!button || button.disabled) return;
        event.preventDefault();

        const name = button.dataset.categoryName || 'danh mục';
        const announcement = doc.getElementById('categoryStatusAnnouncement');
        button.disabled = true;
        button.setAttribute('aria-busy', 'true');
        if (announcement) announcement.textContent = `Đang cập nhật trạng thái danh mục ${name}...`;

        try {
            const response = await win.fetch(button.dataset.statusUrl, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
                body: JSON.stringify({ id: Number(button.dataset.categoryId) })
            });
            const data = await response.json();
            if (!response.ok) throw new Error(data.message || 'Không thể cập nhật trạng thái danh mục.');

            const active = data.kichHoat === true || data.kichHoat === 1;
            win.setCategoryStatusState(data.id ?? button.dataset.categoryId, active, button);
            if (announcement) announcement.textContent =
                `Đã cập nhật trạng thái danh mục ${name}: ${active ? 'Còn hoạt động' : 'Tạm ngưng'}.`;
        } catch (error) {
            if (announcement) announcement.textContent =
                error.message || 'Không thể cập nhật trạng thái danh mục.';
        } finally {
            button.disabled = false;
            button.removeAttribute('aria-busy');
        }
    });
})(window, document);
