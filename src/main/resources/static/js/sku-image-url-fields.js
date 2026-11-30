(function (root) {
    'use strict';

    function create(container, options = {}) {
        const list = container.querySelector('[data-sku-image-url-list]');
        const addButton = container.querySelector('[data-sku-image-url-add]');
        const serialized = container.querySelector('[data-sku-image-url-value]');
        const preview = options.preview || container.querySelector('[data-sku-image-url-preview]');
        const form = container.closest('form');
        const doc = container.ownerDocument || root.document;
        const states = new WeakMap();
        let nextFieldId = list.querySelectorAll('[data-sku-image-url-input]').length + 1;

        function rows() {
            return Array.from(list.querySelectorAll('[data-sku-image-url-row]'));
        }

        function stateFor(row) {
            if (!states.has(row)) states.set(row, { status: 'idle', source: '', verifiedUrl: '', requestId: 0 });
            return states.get(row);
        }

        function renderStatus(row, message) {
            const state = stateFor(row);
            const status = row.querySelector('[data-sku-image-url-status]');
            if (!status) return;
            status.dataset.status = state.status;
            status.textContent = message || ({
                idle: 'Chưa kiểm tra',
                checking: 'Đang kiểm tra…',
                success: 'Ảnh tải được, chờ lưu',
                failure: 'Không tải được ảnh. Hãy kiểm tra URL hoặc quyền truy cập.'
            }[state.status]);
        }

        function invalidate(row) {
            const state = stateFor(row);
            state.requestId++;
            state.status = 'idle';
            state.source = '';
            state.verifiedUrl = '';
            renderStatus(row);
        }

        function verifiedUrl(row, field) {
            const state = stateFor(row);
            return state.status === 'success' && state.source === field.value.trim()
                ? state.verifiedUrl
                : '';
        }

        function renderPreview() {
            if (!preview) return;
            const items = rows().map((row, index) => {
                const field = row.querySelector('[data-sku-image-url-input]');
                const src = verifiedUrl(row, field);
                return src
                    ? { src, title: `Ảnh từ liên kết ${index + 1}`, alt: `Ảnh xem trước ${index + 1}` }
                    : null;
            }).filter(Boolean);

            preview.replaceChildren();
            if (!items.length) {
                delete preview.dataset.galleryItems;
                preview.hidden = true;
                return;
            }

            preview.dataset.galleryItems = JSON.stringify(items);
            items.forEach((item, index) => {
                const button = doc.createElement('button');
                button.type = 'button';
                button.className = 'sku-image-url-preview-item';
                button.dataset.imageGalleryTrigger = '';
                button.dataset.galleryStartIndex = String(index);
                button.setAttribute('aria-label', `Xem ${item.title}`);

                const image = doc.createElement('img');
                image.src = item.src;
                image.alt = '';
                image.loading = 'lazy';
                image.decoding = 'async';
                const fallback = doc.createElement('span');
                fallback.className = 'sku-image-url-preview-fallback';
                fallback.textContent = 'Ảnh';
                fallback.hidden = true;
                image.addEventListener('error', () => {
                    image.hidden = true;
                    fallback.hidden = false;
                }, { once: true });

                button.appendChild(image);
                button.appendChild(fallback);
                preview.appendChild(button);
            });
            preview.hidden = false;
        }

        function serialize() {
            const urls = rows().map((row, index) => {
                const field = row.querySelector('[data-sku-image-url-input]');
                return verifiedUrl(row, field) ? field.value.trim() : '';
            }).filter(Boolean);
            // shortcut: commas in a URL are delimiters; revisit if the endpoint accepts a safer list format.
            serialized.value = urls.join(',');
            serialized.disabled = urls.length === 0;
            renderPreview();
        }

        function updateLabels() {
            rows().forEach((row, index) => {
                const input = row.querySelector('[data-sku-image-url-input]');
                const verifyButton = row.querySelector('[data-sku-image-url-verify]');
                const removeButton = row.querySelector('[data-sku-image-url-remove]');
                if (index > 0) input.setAttribute('aria-label', `Đường dẫn ảnh ${index + 1}`);
                if (verifyButton) {
                    verifyButton.setAttribute('aria-label', `Tìm kiếm và kiểm tra URL ảnh ${index + 1}`);
                    verifyButton.title = verifyButton.getAttribute('aria-label');
                }
                if (removeButton) {
                    removeButton.setAttribute('aria-label', `Xóa URL ảnh ${index + 1}`);
                    removeButton.title = removeButton.getAttribute('aria-label');
                }
            });
        }

        function removeRow(row) {
            stateFor(row).requestId++;
            const previousRow = row.previousElementSibling;
            row.remove();
            updateLabels();
            serialize();
            const focusTarget = previousRow || rows()[0];
            (focusTarget?.querySelector('[data-sku-image-url-input]') || addButton).focus();
        }

        function bindRemoveButton(row, button) {
            button.addEventListener('click', () => removeRow(row));
        }

        function createImageLoader(ImageConstructor) {
            return src => new Promise((resolve, reject) => {
                if (typeof ImageConstructor !== 'function') {
                    reject(new Error('Image loading is unavailable'));
                    return;
                }
                const image = new ImageConstructor();
                image.onload = async () => {
                    try {
                        if (typeof image.decode === 'function') await image.decode();
                        resolve();
                    } catch (error) {
                        reject(error);
                    }
                };
                image.onerror = () => reject(new Error('Image failed to load'));
                image.src = src;
            });
        }

        const imageLoader = options.imageLoader || createImageLoader(options.Image || root.Image);

        async function verify(row) {
            const field = row.querySelector('[data-sku-image-url-input]');
            const state = stateFor(row);
            const source = field.value.trim();
            state.requestId++;
            const requestId = state.requestId;
            state.source = '';
            state.verifiedUrl = '';

            let url;
            try {
                url = new URL(source);
                if (!source || !['http:', 'https:'].includes(url.protocol) || !url.hostname || url.username || url.password) {
                    throw new Error('Invalid URL');
                }
            } catch (_) {
                state.status = 'failure';
                renderStatus(row, 'URL không hợp lệ. Chỉ hỗ trợ HTTP/HTTPS.');
                serialize();
                return;
            }

            state.status = 'checking';
            renderStatus(row);
            serialize();
            try {
                await imageLoader(url.href);
                if (state.requestId !== requestId || row.parentElement !== list || field.value.trim() !== source) return;
                state.status = 'success';
                state.source = source;
                state.verifiedUrl = url.href;
            } catch (_) {
                if (state.requestId !== requestId || row.parentElement !== list || field.value.trim() !== source) return;
                state.status = 'failure';
            }
            renderStatus(row);
            serialize();
        }

        function makeVerifyButton(row) {
            const button = doc.createElement('button');
            button.type = 'button';
            button.className = 'sku-image-url-verify';
            button.dataset.skuImageUrlVerify = '';
            button.setAttribute('aria-label', 'Tìm kiếm và kiểm tra URL ảnh');
            button.title = 'Tìm kiếm và kiểm tra URL ảnh';
            const icon = doc.createElement('i');
            icon.className = 'fa-solid fa-magnifying-glass';
            icon.setAttribute('aria-hidden', 'true');
            button.appendChild(icon);
            button.addEventListener('click', () => { void verify(row); });
            return button;
        }

        function makeRemoveButton(row) {
            const button = doc.createElement('button');
            button.type = 'button';
            button.className = 'sku-image-url-remove';
            button.dataset.skuImageUrlRemove = '';
            button.setAttribute('aria-label', 'Xóa URL ảnh');
            button.title = 'Xóa URL ảnh';
            button.textContent = '×';
            bindRemoveButton(row, button);
            return button;
        }

        function makeStatus(row) {
            const status = doc.createElement('span');
            status.className = 'sku-image-url-status';
            status.dataset.skuImageUrlStatus = '';
            status.setAttribute('role', 'status');
            status.setAttribute('aria-live', 'polite');
            row.appendChild(status);
            renderStatus(row);
            return status;
        }

        function addField() {
            const row = doc.createElement('div');
            row.className = 'sku-image-url-row';
            row.dataset.skuImageUrlRow = '';

            const input = doc.createElement('input');
            input.type = 'url';
            input.id = `${container.id}-input-${nextFieldId++}`;
            input.className = 'sku-image-url-input';
            input.dataset.skuImageUrlInput = '';
            input.setAttribute('aria-label', `Đường dẫn ảnh ${rows().length + 1}`);
            input.placeholder = 'https://example.com/image.jpg';
            input.addEventListener('input', () => {
                invalidate(row);
                serialize();
            });
            row.appendChild(makeVerifyButton(row));
            row.appendChild(input);
            row.appendChild(makeRemoveButton(row));
            makeStatus(row);

            list.appendChild(row);
            updateLabels();
            serialize();
            input.focus();
        }

        function clear() {
            rows().forEach(row => {
                stateFor(row).requestId++;
                row.remove();
            });
            updateLabels();
            serialize();
        }

        rows().forEach(row => {
            const field = row.querySelector('[data-sku-image-url-input]');
            field.addEventListener('input', () => {
                invalidate(row);
                serialize();
            });
            row.querySelector('[data-sku-image-url-verify]')?.addEventListener('click', () => { void verify(row); });
            if (!row.querySelector('[data-sku-image-url-verify]')) row.appendChild(makeVerifyButton(row));
            const remove = row.querySelector('[data-sku-image-url-remove]');
            if (remove) bindRemoveButton(row, remove);
            else row.appendChild(makeRemoveButton(row));
            if (!row.querySelector('[data-sku-image-url-status]')) makeStatus(row);
            renderStatus(row);
        });
        updateLabels();
        addButton.addEventListener('click', addField);
        form?.addEventListener('submit', event => {
            serialize();
            const unverified = rows().find(row => {
                const field = row.querySelector('[data-sku-image-url-input]');
                return field.value.trim() && !verifiedUrl(row, field);
            });
            if (!unverified) return;
            event.preventDefault();
            const field = unverified.querySelector('[data-sku-image-url-input]');
            const state = stateFor(unverified);
            if (state.status === 'success') invalidate(unverified);
            renderStatus(unverified, 'Vui lòng nhấn “Kiểm tra & thêm ảnh” trước khi gửi.');
            unverified.querySelector('[data-sku-image-url-verify]')?.focus();
        });
        serialize();

        return { addField, clear, serialize };
    }

    const api = { create };
    root.SkuImageUrlFields = api;
    if (typeof module !== 'undefined' && module.exports) module.exports = api;
})(typeof globalThis !== 'undefined' ? globalThis : this);
