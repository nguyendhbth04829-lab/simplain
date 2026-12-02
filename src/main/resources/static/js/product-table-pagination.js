(function (root) {
    'use strict';

    function clampPageSize(size) {
        const parsed = Number.parseInt(size, 10);
        return Number.isFinite(parsed) ? Math.max(1, Math.min(10, parsed)) : 10;
    }

    function calculatePageSize({ viewportHeight, tableTop, headerHeight, rowHeight, paginationHeight, footerHeight = 0, totalResults }) {
        const safeRowHeight = Number(rowHeight) > 0 ? Number(rowHeight) : 64;
        const availableHeight = Math.max(0,
            Number(viewportHeight) - Math.max(0, Number(tableTop) || 0) - Number(headerHeight || 0) - Math.max(0, Number(footerHeight) || 0) - 12);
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
        if (!/^\/admin\/san-pham(?:\/(?:hien-thi)?)?$/.test(url.pathname)) return null;
        const currentSize = Number.parseInt(url.searchParams.get('size') || currentPageSize, 10);
        if (currentSize === size) return null;

        const firstRecord = Math.max(0, Number(firstRecordIndex) || 0);
        url.searchParams.set('size', String(size));
        url.searchParams.set('page', String(Math.floor(firstRecord / size)));
        return url.toString();
    }

    function create(doc = root.document, win = root) {
        function adjustPageSize() {
            const hasOpenModal = Array.from(doc.querySelectorAll('[data-modal]') || [])
                .some(modal => !modal.classList?.contains('hidden'))
                || Boolean(doc.querySelector?.('dialog[open]'));
            if (hasOpenModal) return null;

            const tableCard = doc.querySelector('[data-responsive-product-pagination]');
            const table = tableCard?.querySelector('table');
            if (!tableCard || !table) return null;

            const totalResults = Number(tableCard.dataset.totalResults) || 0;
            if (totalResults === 0) return null;

            const currentSize = clampPageSize(tableCard.dataset.pageSize);
            const rows = Array.from(table.querySelectorAll('[data-record-index]'));
            const firstVisibleRow = rows.find(candidate => {
                const bounds = candidate.getBoundingClientRect();
                return bounds.bottom > 0 && bounds.top < win.innerHeight;
            });
            const firstRecord = Number(firstVisibleRow?.dataset.recordIndex);
            const firstRecordIndex = Number.isFinite(firstRecord)
                ? firstRecord
                : Number(tableCard.dataset.page || 0) * currentSize;
            const pagination = tableCard.querySelector('[data-product-pagination]');
            const scrollContainer = tableCard.closest?.('.cf-main');
            const unscrolledTableTop = tableCard.getBoundingClientRect().top + (scrollContainer?.scrollTop || 0);
            const footer = doc.querySelector?.('.cf-footer');
            const footerHeight = footer ? (footer.getBoundingClientRect().height + 24) : 0;
            const newSize = calculatePageSize({
                viewportHeight: win.innerHeight,
                tableTop: unscrolledTableTop,
                headerHeight: table.querySelector('thead')?.getBoundingClientRect().height || 0,
                rowHeight: rows[0]?.getBoundingClientRect().height || 64,
                paginationHeight: pagination?.getBoundingClientRect().height || 50,
                footerHeight,
                totalResults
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
    root.ProductTablePagination = api;
    if (typeof module !== 'undefined' && module.exports) module.exports = api;

    if (root.document) create();
})(typeof globalThis !== 'undefined' ? globalThis : this);
