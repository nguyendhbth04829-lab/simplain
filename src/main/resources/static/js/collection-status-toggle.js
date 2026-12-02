(function (win, doc) {
    'use strict';

    function applyStatus(button, active) {
        const name = button.dataset.collectionName || 'bộ sưu tập';
        button.classList.toggle('status-badge-active', active);
        button.classList.toggle('status-badge-inactive', !active);
        button.setAttribute('aria-pressed', String(active));
        button.setAttribute('aria-label',
            `${active ? 'Còn hoạt động. Nhấn để tạm ngưng' : 'Tạm ngưng. Nhấn để kích hoạt'}: ${name}`);
        button.title = active ? 'Nhấn để tạm ngưng' : 'Nhấn để kích hoạt';
        const label = button.querySelector('[data-status-label]');
        if (label) label.textContent = active ? 'Còn hoạt động' : 'Tạm ngưng';
        const dot = button.querySelector('[data-status-dot]');
        if (dot) dot.className = active ? 'pulse-dot bg-emerald-500' : 'pulse-dot bg-slate-400';

        const row = button.closest('[data-collection-row-id]');
        const webLink = row?.querySelector('[data-collection-web-link]');
        if (webLink) {
            webLink.classList.toggle('hidden', !active);
            webLink.hidden = !active;
        }
    }

    doc.addEventListener('click', async event => {
        const button = event.target?.closest?.('[data-collection-status-toggle]');
        if (!button || button.disabled) return;
        event.preventDefault();

        const name = button.dataset.collectionName || 'bộ sưu tập';
        const announcement = doc.getElementById('collectionStatusAnnouncement');
        button.disabled = true;
        button.setAttribute('aria-busy', 'true');
        if (announcement) announcement.textContent = `Đang cập nhật trạng thái bộ sưu tập ${name}...`;

        try {
            const response = await win.fetch(button.dataset.statusUrl, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
                body: JSON.stringify({ id: Number(button.dataset.collectionId) })
            });
            const data = await response.json();
            if (!response.ok) throw new Error(data.message || 'Không thể cập nhật trạng thái bộ sưu tập.');

            const active = data.kichHoat === true || data.kichHoat === 1;
            applyStatus(button, active);
            if (announcement) announcement.textContent =
                `Đã cập nhật trạng thái bộ sưu tập ${name}: ${active ? 'Còn hoạt động' : 'Tạm ngưng'}.`;
        } catch (error) {
            if (announcement) announcement.textContent =
                error.message || 'Không thể cập nhật trạng thái bộ sưu tập.';
        } finally {
            button.disabled = false;
            button.removeAttribute('aria-busy');
        }
    });
})(window, document);
