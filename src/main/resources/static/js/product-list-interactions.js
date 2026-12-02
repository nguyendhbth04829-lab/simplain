(function (root) {
    'use strict';

    function normalizeText(value) {
        return String(value || '')
            .toLowerCase()
            .normalize('NFD')
            .replace(/[\u0300-\u036f]/g, '')
            .replace(/đ/g, 'd')
            .trim();
    }

    function bindDialogClose(dialog, closeButtons) {
        if (!dialog) return;
        closeButtons.forEach(btn => btn.addEventListener('click', () => dialog.close?.()));
        dialog.addEventListener?.('click', event => {
            if (event.target === dialog) dialog.close?.();
        });
    }

    function create(doc = root.document, win = root) {
        if (!doc) return null;

        const filterForm = doc.getElementById('boLocContent');
        const catInput = doc.getElementById('filterMaDanhMucId');
        const catDialog = doc.getElementById('productFilterCategoryDialog');
        const openCatBtn = doc.querySelector('[data-open-filter-category-dialog]');
        const catLabel = doc.querySelector('[data-filter-category-label]');
        const closeCatBtns = Array.from(doc.querySelectorAll('[data-close-filter-category-dialog]') || []);

        const catRoot = catDialog || doc;
        const catSearch = catRoot.querySelector?.('[data-filter-category-search]') || null;
        const catNodes = Array.from(catRoot.querySelectorAll?.('[data-filter-category-node]') || []);
        const catToggles = Array.from(catRoot.querySelectorAll?.('[data-filter-category-toggle]') || []);
        const catOptions = Array.from(catRoot.querySelectorAll?.('[data-filter-category-option]') || []);
        const catEmpty = catRoot.querySelector?.('[data-filter-category-empty]') || null;
        const catBreadcrumb = catRoot.querySelector?.('[data-filter-category-breadcrumb]') || null;
        const catBreadcrumbText = catRoot.querySelector?.('[data-filter-category-breadcrumb-text]') || null;
        const catClearBtn = catRoot.querySelector?.('[data-filter-category-clear]') || null;

        const colInput = doc.getElementById('filterMaBoSuuTapId');
        const colDialog = doc.getElementById('productFilterCollectionDialog');
        const openColBtn = doc.querySelector('[data-open-filter-collection-dialog]');
        const colLabel = doc.querySelector('[data-filter-collection-label]');
        const closeColBtns = Array.from(doc.querySelectorAll('[data-close-filter-collection-dialog]') || []);

        const colRoot = colDialog || doc;
        const colSearch = colRoot.querySelector?.('[data-filter-collection-search]') || null;
        const colOptions = Array.from(colRoot.querySelectorAll?.('[data-filter-collection-option]') || []);
        const colEmpty = colRoot.querySelector?.('[data-filter-collection-empty]') || null;

        const expandedCategoryIds = new Set();
        const nodeById = new Map();
        catNodes.forEach(node => {
            const id = String(node.dataset?.categoryId || '').trim();
            if (id) nodeById.set(id, node);
        });

        function getAncestorIds(categoryId) {
            const ancestors = [];
            const seen = new Set();
            let cursor = nodeById.get(String(categoryId || ''));
            while (cursor) {
                const parentId = String(cursor.dataset?.parentId || '').trim();
                if (!parentId || seen.has(parentId)) break;
                seen.add(parentId);
                ancestors.push(parentId);
                cursor = nodeById.get(parentId);
            }
            return ancestors;
        }

        function renderCategoryTree() {
            const needle = normalizeText(catSearch?.value || '');
            let visibleCount = 0;
            const directMatches = new Set();
            const searchVisible = new Set();
            const searchExpanded = new Set();

            if (needle) {
                catNodes.forEach(node => {
                    const id = String(node.dataset?.categoryId || '').trim();
                    const haystack = normalizeText(node.dataset?.searchText || node.textContent);
                    if (id && haystack.includes(needle)) {
                        directMatches.add(id);
                        searchVisible.add(id);
                        getAncestorIds(id).forEach(ancId => {
                            searchVisible.add(ancId);
                            searchExpanded.add(ancId);
                        });
                    }
                });
            }

            catNodes.forEach(node => {
                const id = String(node.dataset?.categoryId || '').trim();
                const level = Number(node.dataset?.level || 1);
                const ancestors = getAncestorIds(id);
                const isVisible = needle
                    ? searchVisible.has(id)
                    : level <= 1 || ancestors.every(ancId => expandedCategoryIds.has(ancId));

                node.classList.toggle('hidden', !isVisible);
                if (isVisible) visibleCount++;

                const pathEl = node.querySelector?.('[data-category-path]');
                if (pathEl) {
                    pathEl.classList.toggle('hidden', !(needle && directMatches.has(id)));
                }

                const toggle = node.querySelector?.('[data-filter-category-toggle]');
                if (toggle) {
                    const expanded = needle ? searchExpanded.has(id) : expandedCategoryIds.has(id);
                    toggle.setAttribute('aria-expanded', String(expanded));
                }
            });

            if (catEmpty) catEmpty.classList.toggle('hidden', visibleCount > 0);
        }

        function toggleFilterCategoryBranch(categoryId) {
            const id = String(categoryId || '').trim();
            if (!id) return false;
            const nextExpanded = !expandedCategoryIds.has(id);
            if (nextExpanded) expandedCategoryIds.add(id);
            else expandedCategoryIds.delete(id);
            renderCategoryTree();
            return nextExpanded;
        }

        function syncCategorySelection(id, label) {
            const value = id ? String(id) : '';
            if (catInput) catInput.value = value;
            catOptions.forEach(opt => {
                const selected = String(opt.dataset?.categoryId || '') === value;
                opt.classList.toggle('is-selected', selected);
                opt.setAttribute('aria-pressed', String(selected));
            });
            if (catLabel) {
                catLabel.textContent = value ? (label || `Chuyên mục #${value}`) : 'Tất cả chuyên mục';
            }
            if (openCatBtn) openCatBtn.classList.toggle('is-active', Boolean(value));
            if (catBreadcrumb) catBreadcrumb.classList.toggle('hidden', !value);
            if (catBreadcrumbText) catBreadcrumbText.textContent = value ? (label || `Chuyên mục #${value}`) : '';
            if (value && nodeById.size) {
                getAncestorIds(value).forEach(ancId => expandedCategoryIds.add(ancId));
            }
            renderCategoryTree();
        }

        function selectFilterCategory(id, label, submitForm = true) {
            syncCategorySelection(id, label);
            catDialog?.close?.();
            if (submitForm) filterForm?.submit?.();
        }

        function filterCategoryOptions(query) {
            if (catSearch && query !== undefined) catSearch.value = query;
            renderCategoryTree();
        }

        function syncCollectionSelection(id, label) {
            const value = id ? String(id) : '';
            if (colInput) colInput.value = value;
            let matchedOption = null;
            colOptions.forEach(opt => {
                const selected = String(opt.dataset?.collectionId || '') === value;
                opt.classList.toggle('is-selected', selected);
                opt.setAttribute('aria-pressed', String(selected));
                if (selected) matchedOption = opt;
            });
            const resolvedLabel = value
                ? (label || matchedOption?.dataset?.collectionLabel || `Bộ sưu tập #${value}`)
                : 'Tất cả bộ sưu tập';
            if (colLabel) colLabel.textContent = resolvedLabel;
            if (openColBtn) openColBtn.classList.toggle('is-active', Boolean(value));
        }

        function selectFilterCollection(id, label, submitForm = true) {
            syncCollectionSelection(id, label);
            colDialog?.close?.();
            if (submitForm) filterForm?.submit?.();
        }

        function filterCollectionOptions(query) {
            const needle = normalizeText(query);
            let visibleCount = 0;
            colOptions.forEach(opt => {
                const haystack = normalizeText(opt.dataset?.searchText || opt.textContent);
                const match = !needle || haystack.includes(needle);
                opt.classList.toggle('hidden', !match);
                if (match) visibleCount++;
            });
            if (colEmpty) colEmpty.classList.toggle('hidden', visibleCount > 0);
        }

        openCatBtn?.addEventListener('click', () => {
            if (catSearch) catSearch.value = '';
            renderCategoryTree();
            catDialog?.showModal?.();
            catSearch?.focus?.();
        });
        bindDialogClose(catDialog, closeCatBtns);

        openColBtn?.addEventListener('click', () => {
            if (colSearch) colSearch.value = '';
            filterCollectionOptions('');
            colDialog?.showModal?.();
            colSearch?.focus?.();
        });
        bindDialogClose(colDialog, closeColBtns);

        catSearch?.addEventListener('input', () => renderCategoryTree());
        catToggles.forEach(btn => {
            btn.addEventListener('click', event => {
                event.stopPropagation?.();
                toggleFilterCategoryBranch(btn.dataset?.categoryId);
            });
        });
        catOptions.forEach(opt => {
            opt.addEventListener('click', () => {
                selectFilterCategory(opt.dataset?.categoryId || '', opt.dataset?.categoryLabel || opt.textContent.trim(), true);
            });
        });
        catClearBtn?.addEventListener('click', () => selectFilterCategory('', '', true));

        colSearch?.addEventListener('input', () => filterCollectionOptions(colSearch.value));
        colOptions.forEach(opt => {
            opt.addEventListener('click', event => {
                // Keep thumbnail lightbox clickable inside collection dialog without filtering or closing.
                if (event?.target?.closest?.('[data-image-gallery-trigger]')) return;
                selectFilterCollection(opt.dataset?.collectionId || '', opt.dataset?.collectionLabel || opt.textContent.trim(), true);
            });
        });

        doc.addEventListener('click', async event => {
            const featuredBtn = event.target?.closest?.('[data-product-featured-toggle]');
            if (featuredBtn) {
                event.preventDefault?.();
                const fetchImpl = win.fetch || root.fetch;
                const url = featuredBtn.dataset?.featuredUrl;
                const productId = Number(featuredBtn.dataset?.productId);
                if (!url || !Number.isFinite(productId) || typeof fetchImpl !== 'function' || featuredBtn.disabled) return;

                const announcement = doc.getElementById('productStatusAnnouncement');
                const name = featuredBtn.dataset?.productName || `Sản phẩm #${productId}`;
                const wasFeatured = featuredBtn.classList.contains('is-featured');
                featuredBtn.disabled = true;
                try {
                    const response = await fetchImpl(url, {
                        method: 'POST',
                        headers: {
                            'Content-Type': 'application/json',
                            'Accept': 'application/json'
                        },
                        body: JSON.stringify({ id: productId })
                    });
                    const data = await response.json().catch(() => ({}));
                    if (!response.ok) throw new Error(data.message || 'Không thể cập nhật trạng thái nổi bật.');
                    const featured = Boolean(data.noiBat);
                    featuredBtn.classList.toggle('is-featured', featured);
                    featuredBtn.setAttribute('aria-pressed', String(featured));
                    featuredBtn.title = featured ? 'Sản phẩm nổi bật — Nhấn để bỏ đánh dấu' : 'Nhấn để đánh dấu sản phẩm nổi bật';
                    featuredBtn.setAttribute('aria-label', featured
                        ? `Sản phẩm nổi bật. Nhấn để bỏ nổi bật: ${name}`
                        : `Nhấn để đánh dấu nổi bật: ${name}`);
                    const icon = featuredBtn.querySelector?.('[data-featured-icon]');
                    if (icon) icon.className = featured ? 'fa-solid fa-star' : 'fa-regular fa-star';
                    const countEl = doc.querySelector?.('[data-featured-count]');
                    if (countEl) {
                        const serverCount = Number(data.sanPhamNoiBat);
                        if (Number.isFinite(serverCount)) {
                            countEl.textContent = String(serverCount);
                        } else if (featured !== wasFeatured) {
                            const currentCount = Number.parseInt(countEl.textContent, 10) || 0;
                            countEl.textContent = String(Math.max(0, currentCount + (featured ? 1 : -1)));
                        }
                    }
                    if (announcement) {
                        announcement.textContent = featured
                            ? `Đã đánh dấu ${name} là sản phẩm nổi bật.`
                            : `Đã bỏ đánh dấu nổi bật của ${name}.`;
                    }
                } catch (err) {
                    if (announcement) {
                        announcement.textContent = err?.message || 'Không thể cập nhật trạng thái nổi bật.';
                    }
                } finally {
                    featuredBtn.disabled = false;
                }
                return;
            }

            if (event.defaultPrevented) return;
            if (event.button !== undefined && event.button !== 0) return;
            const row = event.target?.closest?.('tr[data-sku-url]');
            if (!row) return;
            if (event.target?.closest?.('a, button, input, label, select, textarea, [data-row-nav-ignore], [data-image-gallery-trigger], [data-product-status-toggle], [data-product-featured-toggle]')) return;
            const selectedText = win.getSelection?.()?.toString?.().trim();
            if (selectedText) return;
            const skuUrl = String(row.dataset?.skuUrl || '').trim();
            if (!skuUrl) return;
            if (event.metaKey || event.ctrlKey) {
                win.open?.(skuUrl, '_blank');
            } else {
                win.location?.assign?.(skuUrl);
            }
        });

        // Hydrate active dialog states without submitting on page load.
        const initialCatId = String(catInput?.value || '');
        const matchedCat = catOptions.find(opt => String(opt.dataset?.categoryId || '') === initialCatId);
        syncCategorySelection(initialCatId, matchedCat?.dataset?.categoryLabel || catLabel?.textContent);

        const initialColId = String(colInput?.value || '');
        const matchedCol = colOptions.find(opt => String(opt.dataset?.collectionId || '') === initialColId);
        syncCollectionSelection(initialColId, matchedCol?.dataset?.collectionLabel || colLabel?.textContent);

        return {
            selectFilterCategory,
            toggleFilterCategoryBranch,
            filterCategoryOptions,
            selectFilterCollection,
            filterCollectionOptions
        };
    }

    const api = { create, normalizeText };
    root.ProductListInteractions = api;
    if (typeof module !== 'undefined' && module.exports) module.exports = api;

    if (root.document) {
        const init = () => create(root.document, root);
        if (root.document.readyState === 'loading') {
            root.document.addEventListener('DOMContentLoaded', init);
        } else {
            init();
        }
    }
})(typeof globalThis !== 'undefined' ? globalThis : this);
