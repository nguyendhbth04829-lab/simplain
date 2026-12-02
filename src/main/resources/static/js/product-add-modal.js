(function (root) {
    'use strict';

    const FLASH_KEY = 'productFlashSuccess';

    function normalizeText(value) {
        return String(value || '')
            .toLowerCase()
            .normalize('NFD')
            .replace(/[\u0300-\u036f]/g, '')
            .replace(/đ/g, 'd')
            .trim();
    }

    function create(form, options = {}) {
        if (!form) return null;
        const win = options.window || root;
        const doc = options.document || root.document;
        const fetchImpl = options.fetch || win.fetch?.bind(win);
        const FormDataImpl = options.FormData || win.FormData;

        const stepButtons = Array.from(form.querySelectorAll('[data-wizard-step]') || []);
        const panels = Array.from(form.querySelectorAll('[data-wizard-panel]') || []);
        const cancelBtn = form.querySelector('[data-wizard-cancel]');
        const prevBtn = form.querySelector('[data-wizard-prev]');
        const primaryBtn = form.querySelector('[data-wizard-primary]');

        const errorBanner = form.querySelector('[data-modal-error-banner]');
        const errorText = form.querySelector('[data-modal-error-text]');
        const fieldErrorEls = Array.from(form.querySelectorAll('[data-client-field-error]') || []);

        // Step 1 controls: Category tree & Collection pickers
        const categoryInput = doc?.getElementById?.('inputDanhMucSP') || form.querySelector('#inputDanhMucSP');
        const categorySearch = form.querySelector('[data-category-search]');
        const categoryNodes = Array.from(form.querySelectorAll('[data-category-node]') || []);
        const categoryToggles = Array.from(form.querySelectorAll('[data-category-toggle]') || []);
        const categoryOptions = Array.from(form.querySelectorAll('[data-category-option]') || []);
        const categoryEmpty = form.querySelector('[data-category-empty]');
        const selectedCategoryLabel = form.querySelector('[data-selected-category-label]');
        const categoryBreadcrumb = form.querySelector('[data-category-breadcrumb]');
        const categoryBreadcrumbText = form.querySelector('[data-category-breadcrumb-text]');
        const categoryClearBtn = form.querySelector('[data-category-clear]');

        const collectionInput = doc?.getElementById?.('inputBoSuuTapSP') || form.querySelector('#inputBoSuuTapSP');
        const collectionSearch = form.querySelector('[data-collection-search]');
        const collectionOptions = Array.from(form.querySelectorAll('[data-collection-option]') || []);
        const collectionEmpty = form.querySelector('[data-collection-empty]');
        const selectedCollectionLabel = form.querySelector('[data-selected-collection-label]');

        // Step 2 controls (no giaCoBan input — synced from SKUs)
        const nameInput = doc?.getElementById?.('inputTenSP') || form.querySelector('#inputTenSP');
        const slugInput = doc?.getElementById?.('inputSlugSP') || form.querySelector('#inputSlugSP');
        const codeInput = doc?.getElementById?.('inputMaSP') || form.querySelector('#inputMaSP');
        const descInput = doc?.getElementById?.('inputMoTa') || form.querySelector('#inputMoTa');
        const descCounter = form.querySelector('[data-desc-counter]');
        const activeToggle = doc?.getElementById?.('productAddActive') || form.querySelector('#productAddActive');
        const featuredToggle = doc?.getElementById?.('productAddFeatured') || form.querySelector('#productAddFeatured');

        // Step 3 controls: Initialize shared MediaAlbumUploader BEFORE AJAX submit listener
        const mediaContainer = form.querySelector('[data-media-uploader]');
        const mediaApi = options.MediaAlbumUploader || root.MediaAlbumUploader;
        const mediaUploader = (mediaApi?.create && mediaContainer)
            ? mediaApi.create(mediaContainer, { imageLoader: options.imageLoader, gallery: win.ImageGallery })
            : null;

        let currentStep = 1;
        const expandedCategoryIds = new Set();

        const nodeById = new Map();
        categoryNodes.forEach(node => {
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
            const needle = normalizeText(categorySearch?.value || '');
            let visibleCount = 0;

            if (!categoryNodes.length) {
                categoryOptions.forEach(opt => {
                    const haystack = normalizeText(opt.dataset?.searchText || opt.textContent);
                    const match = !needle || haystack.includes(needle);
                    opt.classList.toggle('hidden', !match);
                    if (match) visibleCount++;
                });
                if (categoryEmpty) categoryEmpty.classList.toggle('hidden', visibleCount > 0);
                return;
            }

            const directMatches = new Set();
            const searchVisible = new Set();
            const searchExpanded = new Set();

            if (needle) {
                categoryNodes.forEach(node => {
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

            categoryNodes.forEach(node => {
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

                const toggle = node.querySelector?.('[data-category-toggle]');
                if (toggle) {
                    const expanded = needle ? searchExpanded.has(id) : expandedCategoryIds.has(id);
                    toggle.setAttribute('aria-expanded', String(expanded));
                }
            });

            if (categoryEmpty) categoryEmpty.classList.toggle('hidden', visibleCount > 0);
        }

        function toggleCategoryBranch(categoryId) {
            const id = String(categoryId || '').trim();
            if (!id) return false;
            const nextExpanded = !expandedCategoryIds.has(id);
            if (nextExpanded) expandedCategoryIds.add(id);
            else expandedCategoryIds.delete(id);
            renderCategoryTree();
            return nextExpanded;
        }

        function fieldErrorEl(name) {
            return fieldErrorEls.find(el => el.dataset?.clientFieldError === name) || null;
        }

        function setFieldError(name, message) {
            const el = fieldErrorEl(name);
            if (!el) return;
            el.textContent = message || '';
            el.classList.toggle('hidden', !message);
        }

        function clearErrors() {
            if (errorBanner) errorBanner.classList.add('hidden');
            if (errorText) errorText.textContent = '';
            fieldErrorEls.forEach(el => {
                el.textContent = '';
                el.classList.add('hidden');
            });
        }

        function updateStepUi() {
            const isLastStep = currentStep === 3;
            stepButtons.forEach(btn => {
                const stepNum = Number(btn.dataset.wizardStep);
                const active = stepNum === currentStep;
                const completed = stepNum < currentStep;
                btn.classList.toggle('is-active', active);
                btn.classList.toggle('is-complete', completed);
                btn.setAttribute('aria-selected', String(active));
                if (active) btn.setAttribute('aria-current', 'step');
                else btn.removeAttribute('aria-current');
            });

            panels.forEach(panel => {
                panel.classList.toggle('hidden', Number(panel.dataset.wizardPanel) !== currentStep);
            });

            if (cancelBtn) cancelBtn.classList.toggle('hidden', currentStep !== 1);
            if (prevBtn) prevBtn.classList.toggle('hidden', currentStep === 1);
            if (primaryBtn) {
                primaryBtn.type = isLastStep ? 'submit' : 'button';
                primaryBtn.textContent = isLastStep ? 'Lưu sản phẩm' : 'Tiếp tục →';
                if (primaryBtn.dataset) primaryBtn.dataset.mode = isLastStep ? 'submit' : 'next';
            }
        }

        function goToStep(step) {
            currentStep = Math.max(1, Math.min(3, Number(step) || 1));
            updateStepUi();
            return currentStep;
        }

        function selectCategory(id, label) {
            const value = id ? String(id) : '';
            if (categoryInput) categoryInput.value = value;
            categoryOptions.forEach(opt => {
                const selected = Boolean(value) && opt.dataset?.categoryId === value;
                opt.classList.toggle('is-selected', selected);
                opt.setAttribute('aria-pressed', String(selected));
            });
            if (selectedCategoryLabel) {
                selectedCategoryLabel.textContent = value ? (label || `Đã chọn #${value}`) : 'Chưa chọn danh mục';
            }
            if (categoryBreadcrumb) {
                categoryBreadcrumb.classList.toggle('hidden', !value);
            }
            if (categoryBreadcrumbText) {
                categoryBreadcrumbText.textContent = value ? (label || `Danh mục #${value}`) : '';
            }
            if (value && nodeById.size) {
                getAncestorIds(value).forEach(ancId => expandedCategoryIds.add(ancId));
                renderCategoryTree();
            }
            setFieldError('maDanhMucId', '');
        }

        function filterCategories(query) {
            if (categorySearch && query !== undefined) categorySearch.value = query;
            renderCategoryTree();
        }

        function selectCollection(id, label) {
            if (collectionInput) collectionInput.value = id ? String(id) : '';
            collectionOptions.forEach(opt => {
                const selected = String(opt.dataset?.collectionId || '') === String(id || '');
                opt.classList.toggle('is-selected', selected);
                opt.setAttribute('aria-pressed', String(selected));
            });
            if (selectedCollectionLabel) {
                selectedCollectionLabel.textContent = label || 'Không gắn bộ sưu tập';
            }
        }

        function filterCollections(query) {
            const needle = normalizeText(query);
            let visibleCount = 0;
            collectionOptions.forEach(opt => {
                const haystack = normalizeText(opt.dataset?.searchText || opt.textContent);
                const match = !needle || haystack.includes(needle);
                opt.classList.toggle('hidden', !match);
                if (match) visibleCount++;
            });
            if (collectionEmpty) collectionEmpty.classList.toggle('hidden', visibleCount > 0);
        }

        function validateStep2Fields() {
            const errors = {};
            let firstInvalid = null;

            const record = (key, input, message) => {
                if (!message) return;
                errors[key] = message;
                if (!firstInvalid && input) firstInvalid = input;
            };

            if (nameInput) {
                const ten = String(nameInput.value || '').trim();
                if (!ten) record('tenSanPham', nameInput, 'Tên sản phẩm không được để trống');
                else if (ten.length < 3 || ten.length > 255) record('tenSanPham', nameInput, 'Tên sản phẩm phải từ 3 đến 255 ký tự');
            }

            if (slugInput) {
                const slug = String(slugInput.value || '').trim().toLowerCase();
                if (!slug) record('duongDanSlug', slugInput, 'Đường dẫn slug không được để trống');
                else if (slug.length < 3 || slug.length > 255) record('duongDanSlug', slugInput, 'Đường dẫn slug phải từ 3 đến 255 ký tự');
                else if (!/^[a-z0-9]+(-[a-z0-9]+)*$/.test(slug)) record('duongDanSlug', slugInput, 'Slug chỉ gồm chữ thường không dấu, chữ số và dấu gạch ngang (VD: ao-polo-nam-excool)');
            }

            if (codeInput) {
                const code = String(codeInput.value || '').trim();
                if (!code) record('maSanPham', codeInput, 'Mã sản phẩm không được để trống');
                else if (code.length < 3 || code.length > 50) record('maSanPham', codeInput, 'Mã sản phẩm phải từ 3 đến 50 ký tự');
                else if (!/^[A-Za-z0-9_-]+$/.test(code)) record('maSanPham', codeInput, 'Mã sản phẩm chỉ gồm chữ cái không dấu, chữ số, dấu gạch ngang (-) hoặc gạch dưới (_)');
            }

            if (descInput) {
                const desc = String(descInput.value || '').trim();
                if (!desc) record('moTaChiTiet', descInput, 'Mô tả chi tiết sản phẩm không được để trống');
                else if (desc.length < 10 || desc.length > 5000) record('moTaChiTiet', descInput, 'Mô tả chi tiết sản phẩm phải từ 10 đến 5000 ký tự');
            }

            ['tenSanPham', 'duongDanSlug', 'maSanPham', 'moTaChiTiet'].forEach(key => {
                setFieldError(key, errors[key] || '');
            });

            if (firstInvalid) {
                if (errorBanner && errorText) {
                    errorText.textContent = 'Dữ liệu sản phẩm chưa hợp lệ, vui lòng kiểm tra lại các trường báo đỏ!';
                    errorBanner.classList.remove('hidden');
                }
                firstInvalid.focus?.();
                return false;
            }

            const step2Panel = panels.find(p => Number(p.dataset.wizardPanel) === 2);
            const step2Fields = step2Panel?.querySelectorAll
                ? Array.from(step2Panel.querySelectorAll('input, select, textarea'))
                : [nameInput, slugInput, codeInput, descInput].filter(Boolean);
            const invalidField = step2Fields.find(field => typeof field.checkValidity === 'function' && !field.checkValidity());
            if (invalidField) {
                invalidField.reportValidity?.();
                invalidField.focus?.();
                return false;
            }

            if (errorBanner) errorBanner.classList.add('hidden');
            if (errorText) errorText.textContent = '';
            return true;
        }

        function validateStep(step) {
            if (step === 1) {
                const catVal = String(categoryInput?.value || '').trim();
                if (!catVal) {
                    setFieldError('maDanhMucId', 'Vui lòng chọn danh mục cho sản phẩm.');
                    categorySearch?.focus?.();
                    return false;
                }
                setFieldError('maDanhMucId', '');
                return true;
            }
            if (step === 2) {
                return validateStep2Fields();
            }
            return true;
        }

        async function checkStep2Duplicates() {
            const validateUrl = form.dataset?.validateUrl || form.getAttribute?.('data-validate-url');
            if (!validateUrl || typeof fetchImpl !== 'function') return true;

            if (primaryBtn) primaryBtn.disabled = true;
            try {
                const response = await fetchImpl(validateUrl, {
                    method: 'POST',
                    headers: {
                        'Content-Type': 'application/json',
                        'X-Requested-With': 'XMLHttpRequest',
                        'Accept': 'application/json'
                    },
                    body: JSON.stringify({
                        maSanPham: String(codeInput?.value || '').trim(),
                        tenSanPham: String(nameInput?.value || '').trim(),
                        duongDanSlug: String(slugInput?.value || '').trim()
                    })
                });
                const data = await response.json().catch(() => ({}));
                if ((!response.ok || data.ok === false) && data.fieldErrors && Object.keys(data.fieldErrors).length > 0) {
                    showErrors(data.message || 'Thông tin sản phẩm bị trùng lặp, vui lòng kiểm tra lại!', data.fieldErrors);
                    return false;
                }
                return true;
            } catch (_) {
                return true;
            } finally {
                if (primaryBtn) primaryBtn.disabled = false;
            }
        }

        async function advanceFrom(stepTarget) {
            const target = Math.max(1, Math.min(3, Number(stepTarget) || 1));
            for (let step = 1; step < target; step++) {
                if (!validateStep(step)) {
                    goToStep(step);
                    return false;
                }
            }
            if (target === 3 && !(await checkStep2Duplicates())) {
                goToStep(2);
                return false;
            }
            goToStep(target);
            if (target === 2) nameInput?.focus?.();
            return true;
        }

        function updateDescCounter() {
            if (!descInput || !descCounter) return;
            const len = String(descInput.value || '').trim().length;
            descCounter.textContent = `${len} / tối thiểu 10 ký tự`;
            descCounter.classList.toggle('text-emerald-600', len >= 10);
            descCounter.classList.toggle('text-slate-400', len < 10);
        }

        function showErrors(message, errors = {}) {
            const step1Error = Boolean(errors.maDanhMucId);
            const lower = String(message || '').toLowerCase();
            const hasStep2Errors = ['maSanPham', 'tenSanPham', 'duongDanSlug', 'moTaChiTiet']
                .some(key => Boolean(errors[key]));
            const imageError = !step1Error && !hasStep2Errors && (lower.includes('ảnh') || lower.includes('file') || lower.includes('url'));

            if (step1Error) goToStep(1);
            else if (imageError) goToStep(3);
            else goToStep(2);

            if (errorBanner && errorText) {
                errorText.textContent = message || 'Không thể lưu sản phẩm, vui lòng kiểm tra lại.';
                errorBanner.classList.remove('hidden');
            }
            fieldErrorEls.forEach(el => {
                const key = el.dataset?.clientFieldError;
                const fieldMessage = key ? errors[key] : '';
                el.textContent = fieldMessage || '';
                el.classList.toggle('hidden', !fieldMessage);
            });

            if (step1Error) categorySearch?.focus?.();
            else if (!imageError) {
                if (errors.maSanPham || lower.includes('mã sản phẩm')) codeInput?.focus?.();
                else if (errors.duongDanSlug || lower.includes('slug')) slugInput?.focus?.();
                else if (errors.tenSanPham || lower.includes('tên sản phẩm')) nameInput?.focus?.();
                else if (errors.moTaChiTiet || lower.includes('mô tả')) descInput?.focus?.();
            }
        }

        function resetAll() {
            form.reset?.();
            clearErrors();
            if (slugInput) slugInput.dataset.daSuaThuCong = 'false';
            if (activeToggle) activeToggle.checked = true;
            if (featuredToggle) featuredToggle.checked = false;
            expandedCategoryIds.clear();
            if (categorySearch) categorySearch.value = '';
            renderCategoryTree();
            selectCategory('', '');
            if (collectionSearch) collectionSearch.value = '';
            filterCollections('');
            selectCollection('', 'Không gắn bộ sưu tập');
            mediaUploader?.clear?.();
            updateDescCounter();
            goToStep(1);
        }

        // Event bindings
        stepButtons.forEach(btn => {
            btn.addEventListener('click', async () => {
                const target = Number(btn.dataset.wizardStep);
                if (target <= currentStep) {
                    goToStep(target);
                } else {
                    await advanceFrom(target);
                }
            });
        });

        prevBtn?.addEventListener('click', () => goToStep(currentStep - 1));
        primaryBtn?.addEventListener('click', async event => {
            if (currentStep < 3) {
                event.preventDefault();
                await advanceFrom(currentStep + 1);
                return;
            }
            if (!validateStep(1)) {
                event.preventDefault();
                goToStep(1);
            } else if (!validateStep(2)) {
                event.preventDefault();
                goToStep(2);
            }
        });

        categorySearch?.addEventListener('input', () => renderCategoryTree());
        categoryToggles.forEach(btn => {
            btn.addEventListener('click', event => {
                event.stopPropagation?.();
                toggleCategoryBranch(btn.dataset?.categoryId);
            });
        });
        categoryOptions.forEach(opt => {
            opt.addEventListener('click', () => {
                selectCategory(opt.dataset?.categoryId, opt.dataset?.categoryLabel || opt.textContent.trim());
            });
        });
        categoryClearBtn?.addEventListener('click', () => selectCategory('', ''));

        collectionSearch?.addEventListener('input', () => filterCollections(collectionSearch.value));
        collectionOptions.forEach(opt => {
            opt.addEventListener('click', event => {
                if (event?.target?.closest?.('[data-image-gallery-trigger]')) return;
                selectCollection(opt.dataset?.collectionId || '', opt.dataset?.collectionLabel || opt.textContent.trim());
            });
        });

        slugInput?.addEventListener('input', () => {
            slugInput.dataset.daSuaThuCong = 'true';
            setFieldError('duongDanSlug', '');
        });
        nameInput?.addEventListener('input', () => {
            setFieldError('tenSanPham', '');
            if (slugInput && slugInput.dataset.daSuaThuCong !== 'true') {
                setFieldError('duongDanSlug', '');
            }
        });
        codeInput?.addEventListener('input', () => setFieldError('maSanPham', ''));
        descInput?.addEventListener('input', () => {
            setFieldError('moTaChiTiet', '');
            updateDescCounter();
        });
        updateDescCounter();

        // Sync initial selections from server-rendered values (e.g. after non-AJAX POST fallback)
        if (categoryInput?.value) {
            const matchedCat = categoryOptions.find(opt => opt.dataset?.categoryId === String(categoryInput.value));
            if (matchedCat) selectCategory(matchedCat.dataset.categoryId, matchedCat.dataset.categoryLabel || matchedCat.textContent.trim());
        } else {
            renderCategoryTree();
        }
        if (collectionInput?.value) {
            const matchedCol = collectionOptions.find(opt => opt.dataset?.collectionId === String(collectionInput.value));
            if (matchedCol) selectCollection(matchedCol.dataset.collectionId, matchedCol.dataset.collectionLabel || matchedCol.textContent.trim());
        } else {
            selectCollection('', 'Không gắn bộ sưu tập');
        }

        form.addEventListener('submit', async event => {
            if (event.defaultPrevented) {
                goToStep(3);
                return;
            }
            if (!validateStep(1)) {
                event.preventDefault();
                goToStep(1);
                return;
            }
            if (!validateStep(2)) {
                event.preventDefault();
                goToStep(2);
                return;
            }
            if (typeof fetchImpl !== 'function' || typeof FormDataImpl !== 'function') return;

            event.preventDefault();
            clearErrors();
            if (primaryBtn) primaryBtn.disabled = true;

            try {
                const action = form.getAttribute?.('action') || form.action || '/admin/san-pham/add';
                const response = await fetchImpl(action, {
                    method: 'POST',
                    headers: {
                        'X-Requested-With': 'XMLHttpRequest',
                        'Accept': 'application/json'
                    },
                    body: new FormDataImpl(form)
                });
                const data = await response.json().catch(() => ({}));

                if (response.ok && data.ok !== false) {
                    if (data.message) {
                        try {
                            win.sessionStorage?.setItem(FLASH_KEY, data.message);
                        } catch (_) {}
                    }
                    win.location?.assign?.(data.redirectUrl || '/admin/san-pham/hien-thi');
                    return;
                }

                showErrors(data.message || 'Không thể lưu sản phẩm.', data.fieldErrors || {});
            } catch (_) {
                showErrors('Không thể kết nối đến máy chủ, vui lòng thử lại.');
            } finally {
                if (primaryBtn) primaryBtn.disabled = false;
            }
        });

        win.addEventListener?.('pagehide', () => mediaUploader?.revokePreviewUrls?.());
        updateStepUi();

        return {
            goToStep,
            validateStep,
            selectCategory,
            toggleCategoryBranch,
            filterCategories,
            selectCollection,
            filterCollections,
            clearErrors,
            showErrors,
            resetAll,
            getCurrentStep: () => currentStep,
            getMediaUploader: () => mediaUploader
        };
    }

    function consumeFlashSuccess(doc = root.document, win = root) {
        let message = '';
        try {
            message = win.sessionStorage?.getItem(FLASH_KEY) || '';
            if (message) win.sessionStorage?.removeItem(FLASH_KEY);
        } catch (_) {
            return '';
        }
        if (!message || !doc) return '';

        const banner = doc.querySelector('[data-client-flash-success]');
        const text = doc.querySelector('[data-client-flash-success-text]');
        if (banner && text) {
            text.textContent = message;
            banner.classList.remove('hidden');
        }
        return message;
    }

    function attachAll(doc = root.document, options = {}) {
        if (!doc) return null;
        const form = doc.getElementById('productAddForm');
        const instance = create(form, { ...options, document: doc });
        if (instance) root.productAddModal = instance;
        return instance;
    }

    const api = { create, attachAll, consumeFlashSuccess, normalizeText, FLASH_KEY };
    root.ProductAddModal = api;
    if (typeof module !== 'undefined' && module.exports) module.exports = api;

    if (root.document) {
        const init = () => {
            consumeFlashSuccess(root.document, root);
            attachAll(root.document);
        };
        if (root.document.readyState === 'loading') {
            root.document.addEventListener('DOMContentLoaded', init);
        } else {
            init();
        }
    }
})(typeof globalThis !== 'undefined' ? globalThis : this);
