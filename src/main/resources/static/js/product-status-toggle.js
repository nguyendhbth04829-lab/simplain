(function (win, doc) {
    'use strict';

    function applyStatus(button, active) {
        const name = button.dataset.productName || 'sản phẩm';
        button.classList.toggle('status-badge-active', active);
        button.classList.toggle('status-badge-inactive', !active);
        button.setAttribute('aria-pressed', String(active));
        button.setAttribute('aria-label',
            `${active ? 'Đang mở bán. Nhấn để ngưng bán' : 'Ngưng bán. Nhấn để mở bán'}: ${name}`);
        button.title = active ? 'Nhấn để ngưng bán' : 'Nhấn để mở bán';
        const label = button.querySelector('[data-status-label]');
        if (label) label.textContent = active ? 'Đang mở bán' : 'Ngưng bán';
        const dot = button.querySelector('[data-status-dot]');
        if (dot) dot.className = active ? 'pulse-dot bg-emerald-500' : 'pulse-dot bg-slate-400';
    }

    doc.addEventListener('click', async event => {
        const button = event.target?.closest?.('[data-product-status-toggle]');
        if (!button || button.disabled) return;
        event.preventDefault();

        const name = button.dataset.productName || 'sản phẩm';
        const announcement = doc.getElementById('productStatusAnnouncement');
        button.disabled = true;
        button.setAttribute('aria-busy', 'true');
        if (announcement) announcement.textContent = `Đang cập nhật trạng thái sản phẩm ${name}...`;

        try {
            const response = await win.fetch(button.dataset.statusUrl || '/admin/san-pham/api/trang-thai', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
                body: JSON.stringify({ id: Number(button.dataset.productId) })
            });
            const data = await response.json();
            if (!response.ok) throw new Error(data.message || 'Không thể cập nhật trạng thái sản phẩm.');

            const active = data.kichHoat === true || data.kichHoat === 1;
            applyStatus(button, active);
            if (announcement) announcement.textContent =
                `Đã cập nhật trạng thái sản phẩm ${name}: ${active ? 'Đang mở bán' : 'Ngưng bán'}.`;
        } catch (error) {
            if (announcement) announcement.textContent =
                error.message || 'Không thể cập nhật trạng thái sản phẩm.';
        } finally {
            button.disabled = false;
            button.removeAttribute('aria-busy');
        }
    });
})(window, document);
