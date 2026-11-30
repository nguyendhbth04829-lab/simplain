(function (root) {
    'use strict';

    function clampPageSize(size) {
        const parsed = Number.parseInt(size, 10);
        return Number.isFinite(parsed) ? Math.max(1, Math.min(10, parsed)) : 6;
    }

    function calculatePageSize({ viewportHeight, tableTop, headerHeight, rowHeight, paginationHeight, totalResults }) {
        const safeRowHeight = Number(rowHeight) > 0 ? Number(rowHeight) : 56;
        const availableHeight = Math.max(0,
            Number(viewportHeight) - Math.max(0, Number(tableTop) || 0) - Number(headerHeight || 0) - 12);
        const rowsThatFit = height => Math.max(1, Math.min(10, Math.floor(height / safeRowHeight)));
        const withoutPagination = rowsThatFit(availableHeight);
        const total = Math.max(0, Number(totalResults) || 0);

        if (total === 0) return withoutPagination;
        if (total <= withoutPagination) return total;
        return rowsThatFit(availableHeight - Math.max(0, Number(paginationHeight) || 0));
    }

    function buildPageSizeUrl(currentUrl, pageSize, firstRecordIndex, currentPageSize) {
        const size = clampPageSize(pageSize);
        const url = new URL(currentUrl);
        const currentSize = Number.parseInt(url.searchParams.get('size') || currentPageSize, 10);
        if (currentSize === size) return null;

        const firstRecord = Math.max(0, Number(firstRecordIndex) || 0);
        url.searchParams.set('size', String(size));
        url.searchParams.set('page', String(Math.floor(firstRecord / size)));
        return url.toString();
    }

    function create(pageElement, doc = root.document, win = root) {
        const dialog = doc.getElementById('skuAttributeDialog');
        const dialogTitle = doc.getElementById('skuAttributeDialogTitle');
        const dialogContent = dialog?.querySelector('[data-sku-attribute-content]');
        const closeDialog = dialog?.querySelector('[data-sku-attribute-close]');
        const attributeTooltip = doc.getElementById('skuAttributeTooltip');
        if (attributeTooltip && attributeTooltip.parentElement !== doc.body) doc.body.appendChild(attributeTooltip);
        const attributeTooltipDetails = attributeTooltip?.querySelector('[data-sku-attribute-tooltip-details]');
        const announcement = doc.getElementById('skuStatusAnnouncement');
        let hoveredAttributeButton = null;
        let focusedAttributeButton = null;

        const attributeButtonFrom = target => target?.closest?.('[data-sku-attribute-trigger]') || null;
        function positionAttributeTooltip(trigger) {
            if (!attributeTooltip || attributeTooltip.hidden) return;
            const triggerRect = trigger.getBoundingClientRect();
            const tooltipRect = attributeTooltip.getBoundingClientRect();
            const margin = 8;
            let left = triggerRect.left + triggerRect.width / 2 - tooltipRect.width / 2;
            let top = triggerRect.bottom;
            if (top + tooltipRect.height > win.innerHeight - margin) top = triggerRect.top - tooltipRect.height;
            left = Math.max(margin, Math.min(left, win.innerWidth - tooltipRect.width - margin));
            top = Math.max(margin, Math.min(top, win.innerHeight - tooltipRect.height - margin));
            attributeTooltip.style.left = `${left}px`;
            attributeTooltip.style.top = `${top}px`;
        }
        function showAttributeTooltip(trigger) {
            if (!attributeTooltip || !attributeTooltipDetails) return;
            const row = trigger.closest('tr');
            const details = row?.querySelector('template[data-sku-attribute-details]');
            attributeTooltipDetails.replaceChildren(details?.content.cloneNode(true) || doc.createDocumentFragment());
            attributeTooltip.hidden = false;
            positionAttributeTooltip(trigger);
        }
        function hideAttributeTooltip() {
            if (attributeTooltip) attributeTooltip.hidden = true;
        }

        pageElement.addEventListener('pointerover', event => {
            const trigger = attributeButtonFrom(event.target);
            if (!trigger || trigger.contains(event.relatedTarget)) return;
            hoveredAttributeButton = trigger;
            showAttributeTooltip(trigger);
        });
        pageElement.addEventListener('pointerout', event => {
            const trigger = attributeButtonFrom(event.target);
            if (!trigger || trigger.contains(event.relatedTarget)) return;
            hoveredAttributeButton = null;
            if (focusedAttributeButton) showAttributeTooltip(focusedAttributeButton);
            else hideAttributeTooltip();
        });
        pageElement.addEventListener('focusin', event => {
            const trigger = attributeButtonFrom(event.target);
            if (!trigger) return;
            focusedAttributeButton = trigger;
            showAttributeTooltip(trigger);
        });
        pageElement.addEventListener('focusout', event => {
            const trigger = attributeButtonFrom(event.target);
            if (!trigger || trigger.contains(event.relatedTarget)) return;
            if (focusedAttributeButton === trigger) focusedAttributeButton = null;
            if (hoveredAttributeButton) showAttributeTooltip(hoveredAttributeButton);
            else hideAttributeTooltip();
        });
        win.addEventListener('resize', () => {
            const trigger = focusedAttributeButton || hoveredAttributeButton;
            if (trigger) positionAttributeTooltip(trigger);
        });
        win.addEventListener('scroll', () => {
            const trigger = focusedAttributeButton || hoveredAttributeButton;
            if (trigger) positionAttributeTooltip(trigger);
        }, true);

        doc.addEventListener('click', async event => {
            const attributeButton = event.target.closest('[data-sku-attribute-trigger]');
            if (attributeButton && dialog && dialogContent) {
                hoveredAttributeButton = null;
                focusedAttributeButton = null;
                hideAttributeTooltip();
                const row = attributeButton.closest('tr');
                const details = row?.querySelector('template[data-sku-attribute-details]');
                const sku = row?.querySelector('[data-status-name]')?.dataset.statusName || '';
                dialogTitle.textContent = sku ? `Thuộc tính SKU · ${sku}` : 'Thuộc tính SKU';
                dialogContent.replaceChildren(details?.content.cloneNode(true) || doc.createDocumentFragment());
                dialog.showModal();
                closeDialog?.focus();
                return;
            }

            if (event.target.closest('[data-sku-attribute-close]')) {
                dialog?.close();
                return;
            }

            const statusButton = event.target.closest('[data-sku-status-toggle]');
            if (!statusButton || statusButton.disabled) return;
            statusButton.disabled = true;
            try {
                const response = await win.fetch(statusButton.dataset.statusUrl, {
                    method: 'POST',
                    headers: { Accept: 'application/json' }
                });
                const data = await response.json();
                if (!response.ok) throw new Error(data.message || 'Không thể cập nhật trạng thái SKU.');

                const active = data.kichHoat === true || data.kichHoat === 1;
                const name = statusButton.dataset.statusName || data.maSku || '';
                statusButton.classList.toggle('status-badge-active', active);
                statusButton.classList.toggle('status-badge-inactive', !active);
                statusButton.setAttribute('aria-pressed', String(active));
                statusButton.setAttribute('aria-label',
                    `Trạng thái: ${active ? 'Đang mở bán. Nhấn để tạm ngưng' : 'Tạm ngưng. Nhấn để mở bán'} ${name}`);
                statusButton.title = active ? 'Nhấn để tạm ngưng' : 'Nhấn để mở bán';
                statusButton.querySelector('[data-status-label]').textContent = active ? 'Đang mở bán' : 'Tạm ngưng';
                statusButton.querySelector('[data-status-dot]').className = active
                    ? 'w-1.5 h-1.5 rounded-full bg-emerald-500'
                    : 'w-1.5 h-1.5 rounded-full bg-slate-500';
                if (announcement) announcement.textContent =
                    `Đã cập nhật trạng thái SKU ${name}: ${active ? 'Đang mở bán' : 'Tạm ngưng'}.`;
            } catch (error) {
                if (announcement) announcement.textContent = error.message || 'Không thể cập nhật trạng thái SKU.';
            } finally {
                statusButton.disabled = false;
            }
        });

        closeDialog?.addEventListener('click', () => dialog.close());
        dialog?.addEventListener('click', event => {
            if (event.target === dialog) dialog.close();
        });

        function adjustPageSize() {
            const tableCard = pageElement.querySelector('.sku-table-card');
            const table = tableCard?.querySelector('table');
            if (!tableCard || !table) return null;

            const row = table.querySelector('[data-sku-row]');
            const currentSize = clampPageSize(pageElement.dataset.pageSize);
            const rows = Array.from(table.querySelectorAll('[data-sku-row]'));
            const firstVisibleRow = rows.find(candidate => {
                const bounds = candidate.getBoundingClientRect();
                return bounds.bottom > 0 && bounds.top < win.innerHeight;
            });
            const firstRecordIndex = Number(firstVisibleRow?.dataset.recordIndex)
                || Number(pageElement.dataset.page || 0) * currentSize;
            const pagination = pageElement.querySelector('.sku-pagination');
            const newSize = calculatePageSize({
                viewportHeight: win.innerHeight,
                tableTop: tableCard.getBoundingClientRect().top,
                headerHeight: table.querySelector('thead')?.getBoundingClientRect().height || 0,
                rowHeight: row?.getBoundingClientRect().height || 56,
                paginationHeight: pagination?.getBoundingClientRect().height || 50,
                totalResults: pageElement.dataset.totalResults
            });
            const nextUrl = buildPageSizeUrl(win.location.href, newSize, firstRecordIndex, currentSize);
            if (nextUrl) win.location.assign(nextUrl);
            return nextUrl;
        }

        let resizeTimer;
        function schedulePageSizeCheck() {
            win.clearTimeout(resizeTimer);
            resizeTimer = win.setTimeout(adjustPageSize, 120);
        }
        win.addEventListener('resize', schedulePageSizeCheck);
        schedulePageSizeCheck();

        return { adjustPageSize };
    }

    const api = { clampPageSize, calculatePageSize, buildPageSizeUrl, create };
    root.SkuTableInteractions = api;
    if (typeof module !== 'undefined' && module.exports) module.exports = api;

    if (root.document) {
        root.document.querySelectorAll('[data-responsive-sku-pagination]').forEach(element => create(element));
    }
})(typeof globalThis !== 'undefined' ? globalThis : this);
