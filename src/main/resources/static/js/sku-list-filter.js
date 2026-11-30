(function (root) {
    'use strict';

    function attributeSummary(selections) {
        return Array.from(selections || [])
            .filter(selection => selection && selection.attribute && selection.value)
            .map(selection => `${selection.attribute}: ${selection.value}`)
            .join(' · ');
    }

    function clipSummary(summary, limit = 42) {
        const characters = Array.from(String(summary || ''));
        if (characters.length <= limit) return characters.join('');
        return `${characters.slice(0, Math.max(1, limit - 1)).join('').trimEnd()}…`;
    }

    function resetState() {
        return { productId: '', optionIds: [], query: '' };
    }

    function create(rootElement) {
        const productId = rootElement.querySelector('#skuFilterProductId');
        const query = rootElement.querySelector('[data-filter-query]');
        const filterForm = rootElement.querySelector('[data-sku-filter-form]');
        const productTrigger = rootElement.querySelector('[data-filter-product-trigger]');
        const productLabel = rootElement.querySelector('[data-filter-product-label]');
        const productDialog = rootElement.querySelector('[data-filter-product-dialog]');
        const productSearch = rootElement.querySelector('[data-filter-product-search]');
        const productNoResults = rootElement.querySelector('[data-filter-product-no-results]');
        const attributeTrigger = rootElement.querySelector('[data-filter-attribute-trigger]');
        const attributeLabel = rootElement.querySelector('[data-filter-attribute-label]');
        const attributeDialog = rootElement.querySelector('[data-filter-attribute-dialog]');
        const optionInputs = rootElement.querySelector('#skuFilterOptionInputs');
        const doc = rootElement.ownerDocument || root.document;
        const productOptions = Array.from(productDialog.querySelectorAll('[data-filter-product-option]'));

        function committedOptionIds() {
            return Array.from(optionInputs.querySelectorAll('[data-filter-option-input]'), input => input.value);
        }

        function selectedAttributeOptions() {
            return Array.from(attributeDialog.querySelectorAll('[data-filter-attribute-option]:checked'))
                .map(input => ({
                    id: input.value,
                    attribute: input.closest('fieldset')?.dataset.attributeLabel || '',
                    value: input.dataset.optionLabel || ''
                }));
        }

        function renderProductLabel() {
            const selected = productOptions.find(option => option.value === productId.value);
            const name = selected?.dataset.productName || 'Tất cả sản phẩm';
            productLabel.textContent = name;
            productTrigger.title = name;
            productTrigger.setAttribute('aria-label', `Sản phẩm: ${name}`);
        }

        function renderAttributeLabel(selections = selectedAttributeOptions()) {
            const fullSummary = attributeSummary(selections);
            const visibleSummary = fullSummary ? clipSummary(fullSummary) : 'Chọn thuộc tính';
            attributeLabel.textContent = visibleSummary;
            attributeTrigger.title = fullSummary || 'Chưa lọc theo thuộc tính';
            attributeTrigger.setAttribute('aria-label',
                fullSummary ? `Thuộc tính đã chọn: ${fullSummary}` : 'Chọn thuộc tính SKU');
        }

        function syncProductDraft() {
            let found = false;
            productOptions.forEach(option => {
                option.checked = option.value === productId.value;
                found = found || option.checked;
            });
            if (!found) {
                const allProducts = productOptions.find(option => option.value === '');
                if (allProducts) allProducts.checked = true;
            }
            productOptions.forEach(option => {
                option.closest('[data-filter-product-card]')?.classList.toggle('is-selected', option.checked);
            });
        }

        function syncAttributeDraft() {
            const committed = new Set(committedOptionIds());
            attributeDialog.querySelectorAll('[data-filter-attribute-option]').forEach(option => {
                option.checked = committed.has(option.value);
            });
        }

        function filterProducts() {
            const needle = String(productSearch.value || '').trim().toLowerCase();
            let matchingProducts = 0;
            productDialog.querySelectorAll('[data-filter-product-card]').forEach(card => {
                const isAllProducts = card.hasAttribute('data-filter-all-product');
                const matches = isAllProducts
                    || String(card.dataset.filterSearch || '').toLowerCase().includes(needle);
                card.hidden = !matches;
                if (matches && !isAllProducts) matchingProducts++;
            });
            productNoResults.hidden = !needle || matchingProducts > 0;
        }

        function filterAttributeOptions(search) {
            const group = search.closest('.sku-attribute-group');
            if (!group) return;
            const options = Array.from(group.querySelectorAll('[data-attribute-option]'));
            const count = root.SkuAttributePicker
                ? root.SkuAttributePicker.filterOptions(options, search.value, option => option.dataset.optionLabel)
                : options.filter(option => {
                    const matches = String(option.dataset.optionLabel || '').toLowerCase()
                        .includes(String(search.value || '').trim().toLowerCase());
                    option.hidden = !matches;
                    return matches;
                }).length;
            const noResults = group.querySelector('.sku-attribute-no-results');
            if (noResults) noResults.hidden = count > 0;
        }

        productTrigger.addEventListener('click', () => {
            syncProductDraft();
            productSearch.value = '';
            filterProducts();
            productDialog.showModal();
            productSearch.focus();
        });
        attributeTrigger.addEventListener('click', () => {
            syncAttributeDraft();
            attributeDialog.showModal();
        });
        productSearch.addEventListener('input', filterProducts);
        productDialog.addEventListener('change', event => {
            if (!event.target.matches('[data-filter-product-option]')) return;
            productOptions.forEach(option => {
                option.closest('[data-filter-product-card]')?.classList.toggle('is-selected', option.checked);
            });
        });
        productDialog.querySelector('[data-filter-product-apply]').addEventListener('click', () => {
            const selected = productOptions.find(option => option.checked);
            productId.value = selected?.value || '';
            renderProductLabel();
            productDialog.close();
            filterForm.requestSubmit();
        });
        attributeDialog.querySelectorAll('[data-filter-option-search]').forEach(search => {
            search.addEventListener('input', () => filterAttributeOptions(search));
        });
        attributeDialog.querySelector('[data-filter-attribute-apply]').addEventListener('click', () => {
            const selected = selectedAttributeOptions();
            optionInputs.replaceChildren();
            selected.forEach(option => {
                const input = doc.createElement('input');
                input.type = 'hidden';
                input.name = 'thuocTinhOptionLoc';
                input.value = option.id;
                input.dataset.filterOptionInput = '';
                optionInputs.appendChild(input);
            });
            renderAttributeLabel(selected);
            attributeDialog.close();
            filterForm.requestSubmit();
        });
        rootElement.querySelectorAll('[data-filter-dialog-close]').forEach(button => {
            button.addEventListener('click', () => button.closest('dialog')?.close());
        });
        rootElement.querySelector('[data-filter-reset]')?.addEventListener('click', () => {
            const cleared = resetState();
            productId.value = cleared.productId;
            query.value = cleared.query;
            optionInputs.replaceChildren();
            productSearch.value = '';
            filterProducts();
            attributeDialog.querySelectorAll('[data-filter-option-search]').forEach(search => {
                search.value = '';
                filterAttributeOptions(search);
            });
            productDialog.close();
            attributeDialog.close();
            syncProductDraft();
            syncAttributeDraft();
            renderProductLabel();
            renderAttributeLabel([]);
        });

        syncProductDraft();
        renderProductLabel();
        syncAttributeDraft();
        renderAttributeLabel();
        return { resetState, renderAttributeLabel };
    }

    const api = { attributeSummary, clipSummary, resetState, create };
    root.SkuListFilter = api;
    if (typeof module !== 'undefined' && module.exports) module.exports = api;

    if (root.document) {
        root.document.querySelectorAll('[data-sku-list-filter]').forEach(create);
    }
})(typeof globalThis !== 'undefined' ? globalThis : this);
