(function (root) {
    'use strict';

    const IMAGE_EXTENSIONS = ['.jpg', '.jpeg', '.png', '.webp', '.gif', '.svg'];

    function isImageFile(file) {
        if (!file) return false;
        const type = String(file.type || '').toLowerCase();
        if (type.startsWith('image/')) return true;
        const name = String(file.name || '').toLowerCase();
        return IMAGE_EXTENSIONS.some(ext => name.endsWith(ext));
    }

    function sameFile(left, right) {
        return left === right || (
            left && right
            && left.name === right.name
            && left.size === right.size
            && left.lastModified === right.lastModified
            && left.type === right.type
        );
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
                } catch (err) {
                    reject(err);
                }
            };
            image.onerror = () => reject(new Error('Image failed to load'));
            image.src = src;
        });
    }

    function parseUrlTokens(rawText) {
        return String(rawText || '')
            .split(/[\r\n,]+/)
            .map(token => token.trim())
            .filter(Boolean);
    }

    function validateHttpUrl(source) {
        let parsed;
        try {
            parsed = new URL(source);
        } catch (_) {
            return null;
        }
        if (!['http:', 'https:'].includes(parsed.protocol) || !parsed.hostname || parsed.username || parsed.password) {
            return null;
        }
        return parsed.href;
    }

    function create(container, options = {}) {
        if (!container) return null;
        const doc = options.document || container.ownerDocument || root.document;
        const win = options.window || root;
        const urlApi = options.urlApi || win.URL || root.URL;
        const DataTransferCtor = options.DataTransfer || win.DataTransfer || root.DataTransfer;
        const gallery = options.gallery || win.ImageGallery || root.ImageGallery;
        const imageLoader = options.imageLoader || createImageLoader(options.Image || win.Image || root.Image);

        const fileInput = container.querySelector('[data-media-file-input]');
        const serializedUrls = container.querySelector('[data-media-url-value]');
        const dropzone = container.querySelector('[data-media-dropzone]');
        const grid = container.querySelector('[data-media-grid]');
        const countLabel = container.querySelector('[data-media-count]');
        const urlInput = container.querySelector('[data-media-url-input]');
        const urlAddBtn = container.querySelector('[data-media-url-add]');
        const urlStatus = container.querySelector('[data-media-url-status]');
        const form = container.closest?.('form') || null;
        const isCompact = container.classList?.contains('is-compact') || false;

        let items = [];
        let uidCounter = 1;
        let urlVerifyToken = 0;

        function setUrlStatus(status, message = '') {
            if (!urlStatus) return;
            urlStatus.dataset.status = status || 'idle';
            urlStatus.textContent = message;
        }

        function syncFormInputs() {
            if (fileInput) {
                const files = items.filter(item => item.kind === 'file').map(item => item.file);
                if (typeof DataTransferCtor === 'function') {
                    const transfer = new DataTransferCtor();
                    files.forEach(file => transfer.items.add(file));
                    fileInput.files = transfer.files;
                }
                if (files.length === 0) {
                    fileInput.value = '';
                }
            }
            if (serializedUrls) {
                const urls = items.filter(item => item.kind === 'url').map(item => item.url);
                // shortcut: commas delimit URLs to match the existing backend comma parser.
                serializedUrls.value = urls.join(',');
                serializedUrls.disabled = urls.length === 0;
            }
        }

        function updateCount() {
            if (!countLabel) return;
            const total = items.length;
            if (total === 0) {
                countLabel.textContent = '0 ảnh';
            } else if (isCompact) {
                countLabel.textContent = `${total} ảnh đã chọn`;
            } else {
                countLabel.textContent = `${total} ảnh · Ảnh đầu làm ảnh bìa`;
            }
            countLabel.classList?.toggle('has-items', total > 0);
        }

        function render() {
            const hasItems = items.length > 0;
            if (dropzone) dropzone.hidden = hasItems;
            updateCount();
            if (!grid) return;

            grid.replaceChildren();
            if (!hasItems) {
                delete grid.dataset.galleryItems;
                grid.hidden = true;
                return;
            }

            const galleryItems = items.map((item, index) => ({
                src: item.src,
                title: item.label || `Ảnh ${index + 1}`,
                alt: `Ảnh xem trước ${item.label || index + 1}`
            }));
            grid.dataset.galleryItems = JSON.stringify(galleryItems);
            grid.hidden = false;

            items.forEach((item, index) => {
                const tile = doc.createElement('div');
                tile.className = 'media-tile';
                tile.dataset.mediaTile = String(item.uid);

                const previewBtn = doc.createElement('button');
                previewBtn.type = 'button';
                previewBtn.className = 'media-tile-preview';
                previewBtn.dataset.imageGalleryTrigger = '';
                previewBtn.dataset.galleryStartIndex = String(index);
                previewBtn.setAttribute('aria-label', `Xem ảnh ${index + 1}: ${item.label}`);

                if (item.src) {
                    const img = doc.createElement('img');
                    img.src = item.src;
                    img.alt = '';
                    img.loading = 'lazy';
                    img.decoding = 'async';
                    previewBtn.appendChild(img);
                } else {
                    const fallback = doc.createElement('span');
                    fallback.className = 'media-tile-fallback';
                    fallback.textContent = 'Ảnh';
                    previewBtn.appendChild(fallback);
                }
                tile.appendChild(previewBtn);

                if (index === 0) {
                    const coverBadge = doc.createElement('span');
                    coverBadge.className = 'media-badge-cover';
                    coverBadge.textContent = 'Ảnh bìa';
                    tile.appendChild(coverBadge);
                }

                if (item.kind === 'url') {
                    const linkBadge = doc.createElement('span');
                    linkBadge.className = 'media-badge-link';
                    linkBadge.textContent = 'Link';
                    tile.appendChild(linkBadge);
                }

                const removeBtn = doc.createElement('button');
                removeBtn.type = 'button';
                removeBtn.className = 'media-tile-remove';
                removeBtn.dataset.mediaRemoveUid = String(item.uid);
                removeBtn.setAttribute('aria-label', `Xóa ảnh ${item.label}`);
                removeBtn.title = 'Xóa ảnh này';
                removeBtn.textContent = '×';
                tile.appendChild(removeBtn);

                grid.appendChild(tile);
            });

            const addTile = doc.createElement('button');
            addTile.type = 'button';
            addTile.className = 'media-tile-add';
            addTile.dataset.mediaPickTrigger = '';
            addTile.setAttribute('aria-label', 'Thêm ảnh từ máy tính');

            const plus = doc.createElement('span');
            plus.className = 'media-tile-add-plus';
            plus.setAttribute('aria-hidden', 'true');
            plus.textContent = '+';

            const text = doc.createElement('span');
            text.textContent = 'Thêm ảnh';

            addTile.appendChild(plus);
            addTile.appendChild(text);
            grid.appendChild(addTile);
        }

        function addFiles(batch) {
            let added = 0;
            Array.from(batch || []).forEach(file => {
                if (!isImageFile(file)) return;
                if (items.some(existing => existing.kind === 'file' && sameFile(existing.file, file))) return;
                const src = urlApi?.createObjectURL ? urlApi.createObjectURL(file) : '';
                items.push({
                    uid: uidCounter++,
                    kind: 'file',
                    file,
                    src,
                    label: file.name || 'Ảnh tải lên'
                });
                added++;
            });
            if (added > 0) {
                syncFormInputs();
                render();
                setUrlStatus('idle', '');
            }
            return added;
        }

        async function addUrl(rawText) {
            const tokens = parseUrlTokens(rawText !== undefined ? rawText : urlInput?.value);
            if (!tokens.length) {
                setUrlStatus('error', 'Vui lòng dán đường dẫn ảnh (HTTP/HTTPS).');
                urlInput?.focus?.();
                return false;
            }

            const token = ++urlVerifyToken;
            if (urlAddBtn) urlAddBtn.disabled = true;
            setUrlStatus('checking', 'Đang kiểm tra ảnh…');

            const failed = [];
            let added = 0;

            try {
                for (const raw of tokens) {
                    const href = validateHttpUrl(raw);
                    if (!href) {
                        failed.push({ raw, reason: 'URL không hợp lệ. Chỉ hỗ trợ HTTP/HTTPS.' });
                        continue;
                    }
                    if (items.some(existing => existing.kind === 'url' && existing.url === href)) {
                        continue;
                    }
                    try {
                        await imageLoader(href);
                        if (token !== urlVerifyToken) return false;
                        items.push({
                            uid: uidCounter++,
                            kind: 'url',
                            url: href,
                            src: href,
                            label: href
                        });
                        added++;
                    } catch (_) {
                        if (token !== urlVerifyToken) return false;
                        failed.push({ raw, reason: 'Không tải được ảnh. Hãy kiểm tra URL hoặc quyền truy cập.' });
                    }
                }
            } finally {
                if (urlAddBtn) urlAddBtn.disabled = false;
            }

            if (added > 0) {
                syncFormInputs();
                render();
            }

            if (failed.length > 0) {
                if (urlInput) urlInput.value = failed.map(entry => entry.raw).join(', ');
                setUrlStatus('error', failed[0].reason);
                urlInput?.focus?.();
                return false;
            }

            if (urlInput) urlInput.value = '';
            setUrlStatus('success', added > 0 ? 'Đã thêm ảnh vào album.' : 'Link ảnh này đã có trong album.');
            return true;
        }

        function removeByUid(uid) {
            const idx = items.findIndex(item => item.uid === uid);
            if (idx < 0) return false;
            gallery?.close?.();
            const [removed] = items.splice(idx, 1);
            if (removed.kind === 'file' && removed.src && urlApi?.revokeObjectURL) {
                urlApi.revokeObjectURL(removed.src);
            }
            syncFormInputs();
            render();
            return true;
        }

        function revokePreviewUrls() {
            gallery?.close?.();
            items.forEach(item => {
                if (item.kind === 'file' && item.src && urlApi?.revokeObjectURL) {
                    urlApi.revokeObjectURL(item.src);
                    item.src = '';
                }
            });
        }

        function clear() {
            urlVerifyToken++;
            revokePreviewUrls();
            items = [];
            if (urlInput) urlInput.value = '';
            if (urlAddBtn) urlAddBtn.disabled = false;
            setUrlStatus('idle', '');
            syncFormInputs();
            render();
        }

        function openPicker() {
            fileInput?.click?.();
        }

        // Event bindings
        fileInput?.addEventListener('change', () => {
            if (fileInput.files?.length) addFiles(fileInput.files);
        });

        dropzone?.addEventListener('click', openPicker);
        dropzone?.addEventListener('keydown', event => {
            if (event.key === 'Enter' || event.key === ' ') {
                event.preventDefault();
                openPicker();
            }
        });

        grid?.addEventListener('click', event => {
            const removeBtn = event.target?.closest?.('[data-media-remove-uid]');
            if (removeBtn) {
                event.preventDefault();
                event.stopPropagation();
                removeByUid(Number(removeBtn.dataset.mediaRemoveUid));
                return;
            }
            const pickBtn = event.target?.closest?.('[data-media-pick-trigger]');
            if (pickBtn) {
                event.preventDefault();
                openPicker();
            }
        });

        urlAddBtn?.addEventListener('click', () => {
            void addUrl();
        });

        urlInput?.addEventListener('keydown', event => {
            if (event.key === 'Enter') {
                event.preventDefault();
                void addUrl();
            }
        });

        urlInput?.addEventListener('input', () => {
            if (urlStatus?.dataset?.status === 'error' || urlStatus?.dataset?.status === 'success') {
                setUrlStatus('idle', '');
            }
        });

        container.addEventListener('dragover', event => {
            if (!event.dataTransfer?.types?.includes?.('Files')) return;
            event.preventDefault();
            container.classList?.add('is-dragover');
            dropzone?.classList?.add('is-dragover');
        });

        container.addEventListener('dragleave', event => {
            if (event.relatedTarget && container.contains?.(event.relatedTarget)) return;
            container.classList?.remove('is-dragover');
            dropzone?.classList?.remove('is-dragover');
        });

        container.addEventListener('drop', event => {
            container.classList?.remove('is-dragover');
            dropzone?.classList?.remove('is-dragover');
            const files = event.dataTransfer?.files;
            if (files?.length) {
                event.preventDefault();
                addFiles(files);
            }
        });

        container.addEventListener('paste', event => {
            const pastedFiles = Array.from(event.clipboardData?.files || []).filter(isImageFile);
            if (pastedFiles.length > 0) {
                event.preventDefault();
                addFiles(pastedFiles);
            }
        });

        form?.addEventListener('submit', event => {
            syncFormInputs();
            if (urlInput && urlInput.value.trim()) {
                event.preventDefault();
                setUrlStatus('error', 'Nhấn Enter hoặc nút "+ Thêm link" để kiểm tra ảnh trước khi lưu.');
                urlInput.focus?.();
            }
        });

        form?.addEventListener('reset', clear);

        syncFormInputs();
        render();

        return {
            addFiles,
            addUrl,
            removeByUid,
            clear,
            revokePreviewUrls,
            getItems: () => items.slice(),
            syncFormInputs
        };
    }

    function attachAll(doc = root.document, options = {}) {
        if (!doc?.querySelectorAll) return [];
        return Array.from(doc.querySelectorAll('[data-media-uploader]') || [])
            .map(el => create(el, { ...options, document: doc }))
            .filter(Boolean);
    }

    const api = { create, attachAll, validateHttpUrl, parseUrlTokens };
    root.MediaAlbumUploader = api;
    if (typeof module !== 'undefined' && module.exports) module.exports = api;
})(typeof globalThis !== 'undefined' ? globalThis : this);
