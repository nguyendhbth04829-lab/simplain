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

    function toSlug(value) {
        return String(value || '')
            .toLowerCase()
            .normalize('NFD')
            .replace(/[\u0300-\u036f]/g, '')
            .replace(/đ/g, 'd')
            .replace(/[^a-z0-9\s-]/g, '')
            .trim()
            .replace(/\s+/g, '-')
            .replace(/-+/g, '-');
    }

    function create(form, options = {}) {
        if (!form) return null;
        const win = options.window || root;
        const doc = options.document || form.ownerDocument || root.document;
        const scope = doc && typeof doc.querySelector === 'function' ? doc : form;
        const fetchImpl = options.fetch || win.fetch?.bind(win);
        const confirmFn = options.confirm || win.confirm?.bind(win);

        const errorBanner = scope.querySelector('[data-edit-error-banner]') || form.querySelector('[data-edit-error-banner]');
        const errorText = scope.querySelector('[data-edit-error-text]') || form.querySelector('[data-edit-error-text]');
        const fieldErrorEls = Array.from(scope.querySelectorAll?.('[data-client-field-error]') || form.querySelectorAll?.('[data-client-field-error]') || []);

        const categoryDialog = doc?.getElementById?.('productCategoryDialog') || null;
        const collectionDialog = doc?.getElementById?.('productCollectionDialog') || null;
        const catRoot = categoryDialog || form;
        const colRoot = collectionDialog || form;

        const openCatBtn = scope.querySelector('[data-open-category-dialog]');
        const closeCatBtns = Array.from(scope.querySelectorAll?.('[data-close-category-dialog]') || []);
        const openColBtn = scope.querySelector('[data-open-collection-dialog]');
        const closeColBtns = Array.from(scope.querySelectorAll?.('[data-close-collection-dialog]') || []);

        const categoryInput = doc?.getElementById?.('inputDanhMucEdit') || form.querySelector('#inputDanhMucEdit');
        const categorySearch = catRoot.querySelector?.('[data-category-search]') || null;
        const categoryNodes = Array.from(catRoot.querySelectorAll?.('[data-category-node]') || []);
        const categoryToggles = Array.from(catRoot.querySelectorAll?.('[data-category-toggle]') || []);
        const categoryOptions = Array.from(catRoot.querySelectorAll?.('[data-category-option]') || []);
        const categoryEmpty = catRoot.querySelector?.('[data-category-empty]') || null;
        const selectedCategoryLabel = scope.querySelector('[data-selected-category-label]');
        const categoryBreadcrumb = catRoot.querySelector?.('[data-category-breadcrumb]') || null;
        const categoryBreadcrumbText = catRoot.querySelector?.('[data-category-breadcrumb-text]') || null;
        const categoryClearBtn = catRoot.querySelector?.('[data-category-clear]') || null;

        const collectionInput = doc?.getElementById?.('inputBoSuuTapEdit') || form.querySelector('#inputBoSuuTapEdit');
        const collectionSearch = colRoot.querySelector?.('[data-collection-search]') || null;
        const collectionOptions = Array.from(colRoot.querySelectorAll?.('[data-collection-option]') || []);
        const collectionEmpty = colRoot.querySelector?.('[data-collection-empty]') || null;
        const selectedCollectionLabel = scope.querySelector('[data-selected-collection-label]');
        const selectedCollectionSlug = scope.querySelector('[data-selected-collection-slug]');
        const selectedCollectionThumb = scope.querySelector('[data-selected-collection-thumb]');

        const nameInput = doc?.getElementById?.('tenSanPhamInput') || form.querySelector('#tenSanPhamInput');
        const slugInput = doc?.getElementById?.('duongDanSlugInput') || form.querySelector('#duongDanSlugInput');
        const codeInput = doc?.getElementById?.('maSanPhamInput') || form.querySelector('#maSanPhamInput');
        const descInput = doc?.getElementById?.('moTaChiTietInput') || form.querySelector('#moTaChiTietInput');
        const regenerateSlugBtn = form.querySelector('[data-regenerate-slug]') || scope.querySelector('[data-regenerate-slug]');
        const descCounter = form.querySelector('[data-desc-counter]') || scope.querySelector('[data-desc-counter]');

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

        function setFieldError(name, message) {
            const el = fieldErrorEls.find(item => item.dataset?.clientFieldError === name);
            if (!el) return;
            el.textContent = message || '';
            el.classList.toggle('hidden', !message);
        }

        function clearBanner() {
            if (errorBanner) errorBanner.classList.add('hidden');
            if (errorText) errorText.textContent = '';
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
            if (categoryBreadcrumb) categoryBreadcrumb.classList.toggle('hidden', !value);
            if (categoryBreadcrumbText) categoryBreadcrumbText.textContent = value ? (label || `Danh mục #${value}`) : '';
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

        function syncCollectionSummary(matchedOption, id, label) {
            const value = id ? String(id) : '';
            if (selectedCollectionLabel) {
                selectedCollectionLabel.textContent = value ? (label || 'Bộ sưu tập') : 'Không gắn bộ sưu tập';
            }
            if (selectedCollectionSlug) {
                const slug = matchedOption?.dataset?.collectionSlug || '';
                selectedCollectionSlug.textContent = value
                    ? (slug ? `/${slug}` : 'Thuộc bộ sưu tập')
                    : 'Hiển thị độc lập theo danh mục';
            }
            if (selectedCollectionThumb) {
                const bannerUrl = matchedOption?.dataset?.collectionBanner || '';
                const img = selectedCollectionThumb.querySelector?.('img');
                const placeholder = selectedCollectionThumb.querySelector?.('[data-collection-thumb-placeholder]');
                if (img) {
                    if (value && bannerUrl) {
                        img.src = bannerUrl;
                        img.alt = label || '';
                        img.classList?.remove('hidden');
                        placeholder?.classList?.add('hidden');
                        selectedCollectionThumb.disabled = false;
                        selectedCollectionThumb.classList?.add('is-zoomable');
                        selectedCollectionThumb.setAttribute?.('data-image-gallery-trigger', '');
                        selectedCollectionThumb.setAttribute?.('data-gallery-src', bannerUrl);
                        selectedCollectionThumb.setAttribute?.('data-gallery-title', label || 'Ảnh bộ sưu tập');
                        selectedCollectionThumb.setAttribute?.('aria-label', `Xem ảnh bộ sưu tập ${label || ''}`.trim());
                    } else {
                        img.removeAttribute?.('src');
                        img.classList?.add('hidden');
                        placeholder?.classList?.remove('hidden');
                        selectedCollectionThumb.disabled = true;
                        selectedCollectionThumb.classList?.remove('is-zoomable');
                        selectedCollectionThumb.removeAttribute?.('data-image-gallery-trigger');
                        selectedCollectionThumb.removeAttribute?.('data-gallery-src');
                        selectedCollectionThumb.removeAttribute?.('data-gallery-title');
                        selectedCollectionThumb.setAttribute?.('aria-label', 'Chưa có ảnh bộ sưu tập');
                    }
                }
            }
        }

        function selectCollection(id, label) {
            const value = id ? String(id) : '';
            if (collectionInput) collectionInput.value = value;
            let matchedOption = null;
            collectionOptions.forEach(opt => {
                const selected = String(opt.dataset?.collectionId || '') === value;
                opt.classList.toggle('is-selected', selected);
                opt.setAttribute('aria-pressed', String(selected));
                if (selected) matchedOption = opt;
            });
            syncCollectionSummary(matchedOption, value, label || matchedOption?.dataset?.collectionLabel);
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

        function updateDescCounter() {
            if (!descInput || !descCounter) return;
            const len = String(descInput.value || '').trim().length;
            descCounter.textContent = `${len} / tối thiểu 10 ký tự`;
            descCounter.classList.toggle('text-emerald-600', len >= 10);
            descCounter.classList.toggle('text-slate-400', len < 10);
        }

        function validateAll() {
            const errors = {};
            let firstInvalid = null;
            const record = (key, target, message) => {
                if (!message) return;
                errors[key] = message;
                if (!firstInvalid && target) firstInvalid = target;
            };

            if (categoryInput && !String(categoryInput.value || '').trim()) {
                record('maDanhMucId', openCatBtn || categorySearch, 'Vui lòng chọn danh mục cho sản phẩm');
            }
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

            ['maDanhMucId', 'tenSanPham', 'duongDanSlug', 'maSanPham', 'moTaChiTiet'].forEach(key => {
                setFieldError(key, errors[key] || '');
            });

            if (firstInvalid) {
                if (errorBanner && errorText) {
                    errorText.textContent = 'Dữ liệu cập nhật sản phẩm chưa hợp lệ, vui lòng kiểm tra lại các trường báo đỏ!';
                    errorBanner.classList.remove('hidden');
                }
                firstInvalid.focus?.();
                return false;
            }

            clearBanner();
            return true;
        }

        function bindDialogClose(dialog, closeButtons) {
            if (!dialog) return;
            closeButtons.forEach(btn => btn.addEventListener('click', () => dialog.close?.()));
            dialog.addEventListener?.('click', event => {
                if (event.target === dialog) dialog.close?.();
            });
        }

        openCatBtn?.addEventListener('click', () => {
            if (categorySearch) categorySearch.value = '';
            renderCategoryTree();
            categoryDialog?.showModal?.();
            categorySearch?.focus?.();
        });
        bindDialogClose(categoryDialog, closeCatBtns);

        openColBtn?.addEventListener('click', () => {
            if (collectionSearch) collectionSearch.value = '';
            filterCollections('');
            collectionDialog?.showModal?.();
            collectionSearch?.focus?.();
        });
        bindDialogClose(collectionDialog, closeColBtns);

        // Tree & Collection interactions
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
                categoryDialog?.close?.();
            });
        });
        categoryClearBtn?.addEventListener('click', () => selectCategory('', ''));

        collectionSearch?.addEventListener('input', () => filterCollections(collectionSearch.value));
        collectionOptions.forEach(opt => {
            opt.addEventListener('click', event => {
                if (event?.target?.closest?.('[data-image-gallery-trigger]')) return;
                selectCollection(opt.dataset?.collectionId || '', opt.dataset?.collectionLabel || opt.textContent.trim());
                collectionDialog?.close?.();
            });
        });

        regenerateSlugBtn?.addEventListener('click', () => {
            if (!slugInput || !nameInput) return;
            slugInput.value = toSlug(nameInput.value);
            setFieldError('duongDanSlug', '');
            slugInput.focus?.();
        });

        nameInput?.addEventListener('input', () => setFieldError('tenSanPham', ''));
        slugInput?.addEventListener('input', () => setFieldError('duongDanSlug', ''));
        codeInput?.addEventListener('input', () => setFieldError('maSanPham', ''));
        descInput?.addEventListener('input', () => {
            setFieldError('moTaChiTiet', '');
            updateDescCounter();
        });

        // Initialize from persisted product values
        if (categoryInput?.value) {
            const matchedCat = categoryOptions.find(opt => opt.dataset?.categoryId === String(categoryInput.value));
            if (matchedCat) selectCategory(matchedCat.dataset.categoryId, matchedCat.dataset.categoryLabel || matchedCat.textContent.trim());
            else renderCategoryTree();
        } else {
            renderCategoryTree();
        }

        if (collectionInput?.value) {
            const matchedCol = collectionOptions.find(opt => opt.dataset?.collectionId === String(collectionInput.value));
            if (matchedCol) selectCollection(matchedCol.dataset.collectionId, matchedCol.dataset.collectionLabel || matchedCol.textContent.trim());
            else selectCollection('', 'Không gắn bộ sưu tập');
        } else {
            selectCollection('', 'Không gắn bộ sưu tập');
        }

        updateDescCounter();

        const savedGrid = scope.querySelector('[data-saved-image-grid]');
        const savedCount = scope.querySelector('[data-saved-image-count]');
        const savedStatus = scope.querySelector('[data-saved-image-status]');

        function showSavedImageStatus(message, isError = false) {
            if (!savedStatus) return;
            if (!message) {
                savedStatus.textContent = '';
                savedStatus.classList.add('hidden');
                return;
            }
            savedStatus.textContent = message;
            savedStatus.className = isError
                ? 'text-xs font-semibold px-3 py-2 rounded-lg bg-rose-50 border border-rose-200 text-rose-700'
                : 'text-xs font-semibold px-3 py-2 rounded-lg bg-emerald-50 border border-emerald-200 text-emerald-700';
        }

        function createEl(tag, className, text) {
            const el = doc.createElement(tag);
            if (className) el.className = className;
            if (text !== undefined) el.textContent = text;
            return el;
        }

        function renderSavedImages(images) {
            const list = Array.isArray(images) ? images : [];
            if (savedCount) {
                savedCount.textContent = `${list.length} ảnh`;
                savedCount.classList?.toggle('hidden', list.length === 0);
            }
            if (!savedGrid) return;
            savedGrid.classList?.toggle('hidden', list.length === 0);
            if (typeof doc?.createElement !== 'function' || typeof savedGrid.replaceChildren !== 'function') return;

            const productName = savedGrid.dataset?.productName || nameInput?.value || 'Sản phẩm';
            const cards = list.map((imgItem, idx) => {
                const count = idx + 1;
                const src = String(imgItem.duongDanAnh || '');
                const isCover = Boolean(imgItem.laAnhDaiDien);
                const card = createEl('div',
                    `relative rounded-xl overflow-hidden border border-slate-200 bg-slate-50 group${isCover ? ' product-image-primary' : ''}`);

                const mediaWrap = createEl('div', 'h-36 w-full bg-slate-100 overflow-hidden');
                const zoomBtn = createEl('button', 'h-full w-full border-0 p-0 bg-slate-100 cursor-zoom-in block');
                zoomBtn.type = 'button';
                zoomBtn.setAttribute('data-image-gallery-trigger', '');
                zoomBtn.setAttribute('data-gallery-src', src);
                zoomBtn.setAttribute('data-gallery-title', `${productName} · Ảnh ${count}`);
                zoomBtn.setAttribute('aria-label', `Xem ảnh ${count} của ${productName}`);

                const imgEl = createEl('img', 'block w-full h-full object-cover');
                imgEl.src = src;
                imgEl.alt = `${productName} - Ảnh ${count}`;
                zoomBtn.appendChild(imgEl);

                list.forEach((albumImg, albumIdx) => {
                    const itemSpan = createEl('span');
                    itemSpan.hidden = true;
                    itemSpan.setAttribute('data-gallery-item', '');
                    itemSpan.setAttribute('data-gallery-src', String(albumImg.duongDanAnh || ''));
                    itemSpan.setAttribute('data-gallery-title', `${productName} · Ảnh ${albumIdx + 1}`);
                    itemSpan.setAttribute('data-gallery-alt', `${productName} - Ảnh ${albumIdx + 1}`);
                    zoomBtn.appendChild(itemSpan);
                });
                mediaWrap.appendChild(zoomBtn);
                card.appendChild(mediaWrap);

                if (isCover) {
                    const badge = createEl('div',
                        'absolute top-2 left-2 bg-blue-600 text-white text-[10px] font-semibold px-2 py-0.5 rounded-md shadow-xs');
                    const star = createEl('i', 'fa-solid fa-star mr-1 text-[9px]');
                    star.setAttribute('aria-hidden', 'true');
                    badge.appendChild(star);
                    badge.appendChild(doc.createTextNode('Ảnh bìa'));
                    card.appendChild(badge);
                }

                const bar = createEl('div', 'p-2 bg-white border-t border-slate-100 flex items-center justify-between gap-1');
                if (isCover) {
                    bar.appendChild(createEl('span', 'text-[11px] font-semibold text-emerald-600 truncate', 'Chính'));
                } else {
                    const coverBtn = createEl('button',
                        'text-[11px] font-semibold text-blue-600 hover:underline truncate cursor-pointer border-0 bg-transparent p-0',
                        'Làm ảnh bìa');
                    coverBtn.type = 'button';
                    coverBtn.setAttribute('data-saved-image-action', 'cover');
                    coverBtn.setAttribute('data-image-id', String(imgItem.id));
                    bar.appendChild(coverBtn);
                }

                const controls = createEl('div', 'flex items-center gap-1 flex-shrink-0');
                [
                    { action: 'move', dir: 'trai', icon: 'fa-solid fa-arrow-left', title: 'Di chuyển lên trước', label: 'Di chuyển ảnh lên trước', cls: 'w-6 h-6 rounded bg-slate-100 hover:bg-slate-200 text-slate-600 flex items-center justify-center text-[10px] transition cursor-pointer border-0' },
                    { action: 'move', dir: 'phai', icon: 'fa-solid fa-arrow-right', title: 'Di chuyển ra sau', label: 'Di chuyển ảnh ra sau', cls: 'w-6 h-6 rounded bg-slate-100 hover:bg-slate-200 text-slate-600 flex items-center justify-center text-[10px] transition cursor-pointer border-0' },
                    { action: 'delete', icon: 'fa-solid fa-trash-can', title: 'Xóa ảnh này', label: 'Xóa ảnh này', cls: 'w-6 h-6 rounded bg-rose-50 text-rose-600 hover:bg-rose-600 hover:text-white flex items-center justify-center text-[10px] transition cursor-pointer border-0' }
                ].forEach(cfg => {
                    const btn = createEl('button', cfg.cls);
                    btn.type = 'button';
                    btn.setAttribute('data-saved-image-action', cfg.action);
                    btn.setAttribute('data-image-id', String(imgItem.id));
                    if (cfg.dir) btn.setAttribute('data-direction', cfg.dir);
                    btn.title = cfg.title;
                    btn.setAttribute('aria-label', cfg.label);
                    const ico = createEl('i', cfg.icon);
                    ico.setAttribute('aria-hidden', 'true');
                    btn.appendChild(ico);
                    controls.appendChild(btn);
                });
                bar.appendChild(controls);
                card.appendChild(bar);
                return card;
            });

            savedGrid.replaceChildren(...cards);
        }

        let imageRequestBusy = false;
        savedGrid?.addEventListener?.('click', async event => {
            const actionBtn = event.target?.closest?.('[data-saved-image-action]');
            if (!actionBtn || imageRequestBusy || typeof fetchImpl !== 'function') return;

            const action = actionBtn.dataset?.savedImageAction;
            const imageId = actionBtn.dataset?.imageId;
            const productId = savedGrid.dataset?.productId || doc?.getElementById?.('id')?.value || form.querySelector?.('input[name="id"]')?.value;
            if (!action || !imageId || !productId) return;

            if (action === 'delete' && typeof confirmFn === 'function' && !confirmFn('Xóa hình ảnh này khỏi sản phẩm?')) {
                return;
            }

            const endpointMap = {
                cover: '/admin/san-pham/api/chon-anh-dai-dien',
                move: '/admin/san-pham/api/doi-thu-tu-anh',
                delete: '/admin/san-pham/api/xoa-anh'
            };
            const url = endpointMap[action];
            if (!url) return;

            const params = new URLSearchParams();
            params.set('sanPhamId', String(productId));
            params.set('hinhAnhId', String(imageId));
            if (action === 'move') params.set('huongDi', actionBtn.dataset?.direction || 'phai');

            imageRequestBusy = true;
            const actionButtons = Array.from(savedGrid.querySelectorAll?.('[data-saved-image-action]') || []);
            actionButtons.forEach(btn => { btn.disabled = true; });
            try {
                const response = await fetchImpl(url, {
                    method: 'POST',
                    headers: { 'Accept': 'application/json' },
                    body: params
                });
                const data = await response.json().catch(() => ({}));
                if (!response.ok || data.success === false) {
                    throw new Error(data.message || 'Không thể cập nhật hình ảnh sản phẩm.');
                }
                renderSavedImages(data.danhSachHinhAnh || []);
                showSavedImageStatus(data.message || 'Đã cập nhật hình ảnh sản phẩm.', false);
            } catch (err) {
                showSavedImageStatus(err?.message || 'Không thể cập nhật hình ảnh sản phẩm.', true);
            } finally {
                imageRequestBusy = false;
                Array.from(savedGrid.querySelectorAll?.('[data-saved-image-action]') || []).forEach(btn => {
                    btn.disabled = false;
                });
            }
        });

        form.addEventListener('submit', event => {
            if (event.defaultPrevented) return;
            if (!validateAll()) {
                event.preventDefault();
            }
        });

        return {
            selectCategory,
            toggleCategoryBranch,
            filterCategories,
            selectCollection,
            filterCollections,
            validateAll,
            renderSavedImages
        };
    }

    function attachAll(doc = root.document, options = {}) {
        if (!doc) return null;
        const form = doc.getElementById('productEditForm');
        const instance = create(form, { ...options, document: doc });
        if (instance) root.productEditForm = instance;
        return instance;
    }

    const api = { create, attachAll, normalizeText, toSlug };
    root.ProductEditForm = api;
    if (typeof module !== 'undefined' && module.exports) module.exports = api;

    if (root.document) {
        const init = () => attachAll(root.document);
        if (root.document.readyState === 'loading') {
            root.document.addEventListener('DOMContentLoaded', init);
        } else {
            init();
        }
    }
})(typeof globalThis !== 'undefined' ? globalThis : this);
