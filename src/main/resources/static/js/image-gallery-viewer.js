(function (root) {
    'use strict';

    function normalizeItems(items) {
        if (!Array.isArray(items)) return [];
        return items.map(item => {
            if (typeof item === 'string') return { src: item, title: '', alt: '' };
            if (!item || typeof item !== 'object') return null;
            return {
                src: String(item.src || item.url || '').trim(),
                title: String(item.title || item.label || ''),
                alt: String(item.alt || item.title || item.label || '')
            };
        }).filter(item => item && item.src);
    }

    function getGalleryLayout(itemCount) {
        const showNavigation = Number(itemCount) > 1;
        return { showNavigation, isSingleImage: !showNavigation };
    }

    function getThumbnailCapacity(viewportWidth, thumbnailWidth, gap = 0) {
        const width = Number(viewportWidth);
        const itemWidth = Number(thumbnailWidth);
        const spacing = Number(gap);
        if (!Number.isFinite(width) || !Number.isFinite(itemWidth) || itemWidth <= 0) return 1;
        const safeGap = Number.isFinite(spacing) ? Math.max(0, spacing) : 0;
        return Math.max(1, Math.floor((Math.max(0, width) + safeGap) / (itemWidth + safeGap)));
    }

    function clampThumbnailStart(start, total, capacity) {
        const count = Math.max(0, Math.floor(Number(total) || 0));
        const visible = Math.max(1, Math.floor(Number(capacity) || 1));
        return Math.max(0, Math.min(Math.floor(Number(start) || 0), count - visible));
    }

    function getThumbnailNavigationState(start, total, capacity) {
        const count = Math.max(0, Math.floor(Number(total) || 0));
        const visible = Math.max(1, Math.floor(Number(capacity) || 1));
        const current = clampThumbnailStart(start, count, visible);
        const hasOverflow = count > visible;
        return {
            start: current,
            capacity: visible,
            hasOverflow,
            previousDisabled: !hasOverflow || current === 0,
            nextDisabled: !hasOverflow || current >= count - visible
        };
    }

    function moveThumbnailStart(start, direction, total, capacity) {
        const visible = Math.max(1, Math.floor(Number(capacity) || 1));
        const step = Math.max(1, Math.floor(visible / 2));
        const sign = direction < 0 ? -1 : direction > 0 ? 1 : 0;
        return clampThumbnailStart(start + sign * step, total, visible);
    }

    function keepSelectedThumbnailVisible(start, selectedIndex, total, capacity) {
        const count = Math.max(0, Math.floor(Number(total) || 0));
        const visible = Math.max(1, Math.floor(Number(capacity) || 1));
        const current = clampThumbnailStart(start, count, visible);
        const selected = Math.max(0, Math.min(Math.floor(Number(selectedIndex) || 0), count - 1));
        if (selected < current) return selected;
        if (selected >= current + visible) return clampThumbnailStart(selected - visible + 1, count, visible);
        return current;
    }

    function createViewer(doc) {
        const dialog = doc.createElement('dialog');
        dialog.className = 'shared-image-gallery';
        dialog.setAttribute('aria-labelledby', 'sharedImageGalleryTitle');
        dialog.innerHTML = `
            <header class="shared-image-gallery__header">
                <strong id="sharedImageGalleryTitle" class="shared-image-gallery__title"></strong>
                <span class="shared-image-gallery__count" aria-live="polite"></span>
                <button type="button" class="shared-image-gallery__close" aria-label="Đóng thư viện ảnh">×</button>
            </header>
            <div class="shared-image-gallery__stage">
                <button type="button" class="shared-image-gallery__arrow shared-image-gallery__previous" aria-label="Ảnh trước">‹</button>
                <div class="shared-image-gallery__image-wrap">
                    <img class="shared-image-gallery__image" alt="">
                    <p class="shared-image-gallery__error" role="status" hidden>Không tải được ảnh này.</p>
                </div>
                <button type="button" class="shared-image-gallery__arrow shared-image-gallery__next" aria-label="Ảnh tiếp theo">›</button>
            </div>
            <div class="shared-image-gallery__thumbnail-nav" hidden>
                <button type="button" class="shared-image-gallery__thumbnail-arrow shared-image-gallery__thumbnail-previous" aria-label="Ảnh thu nhỏ trước" hidden>‹</button>
                <div class="shared-image-gallery__thumbnails" role="group" aria-label="Chọn ảnh">
                    <div class="shared-image-gallery__thumbnail-track"></div>
                </div>
                <button type="button" class="shared-image-gallery__thumbnail-arrow shared-image-gallery__thumbnail-next" aria-label="Ảnh thu nhỏ tiếp theo" hidden>›</button>
            </div>`;
        doc.body.appendChild(dialog);
        return dialog;
    }

    function createApi(doc) {
        let dialog = null;
        let elements = null;
        let items = [];
        let index = 0;
        let returnFocus = null;
        let thumbnailStart = 0;
        let thumbnailButtons = [];
        let resizeObserver = null;
        let resizeHandler = null;

        function clearDialogContent() {
            if (!elements) return;
            elements.image.removeAttribute('src');
            elements.image.alt = '';
            elements.error.hidden = true;
            elements.title.textContent = '';
            elements.count.textContent = '';
            elements.thumbnailTrack.replaceChildren();
            elements.thumbnailNav.hidden = true;
            elements.stage.classList.remove('shared-image-gallery__stage--single');
            thumbnailButtons = [];
            items = [];
            thumbnailStart = 0;
        }

        function ensureDialog() {
            if (dialog?.isConnected) return;
            resizeObserver?.disconnect();
            if (resizeHandler) {
                root.removeEventListener?.('resize', resizeHandler);
                root.removeEventListener?.('orientationchange', resizeHandler);
            }
            dialog = createViewer(doc);
            elements = {
                title: dialog.querySelector('#sharedImageGalleryTitle'),
                count: dialog.querySelector('.shared-image-gallery__count'),
                image: dialog.querySelector('.shared-image-gallery__image'),
                error: dialog.querySelector('.shared-image-gallery__error'),
                stage: dialog.querySelector('.shared-image-gallery__stage'),
                previous: dialog.querySelector('.shared-image-gallery__previous'),
                next: dialog.querySelector('.shared-image-gallery__next'),
                close: dialog.querySelector('.shared-image-gallery__close'),
                thumbnailNav: dialog.querySelector('.shared-image-gallery__thumbnail-nav'),
                thumbnailPrevious: dialog.querySelector('.shared-image-gallery__thumbnail-previous'),
                thumbnailNext: dialog.querySelector('.shared-image-gallery__thumbnail-next'),
                thumbnails: dialog.querySelector('.shared-image-gallery__thumbnails'),
                thumbnailTrack: dialog.querySelector('.shared-image-gallery__thumbnail-track')
            };

            elements.close.addEventListener('click', () => dialog.close());
            elements.previous.addEventListener('click', () => setIndex(index - 1));
            elements.next.addEventListener('click', () => setIndex(index + 1));
            elements.thumbnailPrevious.addEventListener('click', () => moveThumbnails(-1));
            elements.thumbnailNext.addEventListener('click', () => moveThumbnails(1));
            dialog.addEventListener('click', event => {
                if (event.target === dialog) dialog.close();
            });
            dialog.addEventListener('keydown', event => {
                if (event.key === 'ArrowLeft' && items.length > 1) {
                    event.preventDefault();
                    setIndex(index - 1);
                } else if (event.key === 'ArrowRight' && items.length > 1) {
                    event.preventDefault();
                    setIndex(index + 1);
                }
            });
            dialog.addEventListener('close', () => {
                const target = returnFocus;
                returnFocus = null;
                clearDialogContent();
                if (target?.isConnected && !target.closest('[hidden]')) target.focus();
            });

            resizeHandler = () => updateThumbnailNavigation(true);
            root.addEventListener?.('resize', resizeHandler);
            root.addEventListener?.('orientationchange', resizeHandler);
            if (typeof root.ResizeObserver === 'function') {
                resizeObserver = new root.ResizeObserver(resizeHandler);
                resizeObserver.observe(dialog);
                resizeObserver.observe(elements.thumbnails);
            }
        }

        function renderThumbnails() {
            elements.thumbnailTrack.replaceChildren();
            thumbnailButtons = [];
            thumbnailStart = 0;
            const layout = getGalleryLayout(items.length);
            elements.stage.classList.toggle('shared-image-gallery__stage--single', layout.isSingleImage);
            elements.thumbnailNav.hidden = !layout.showNavigation;
            elements.thumbnailPrevious.hidden = true;
            elements.thumbnailNext.hidden = true;

            if (!layout.showNavigation) return;
            items.forEach((thumbnail, thumbnailIndex) => {
                const button = doc.createElement('button');
                button.type = 'button';
                button.className = 'shared-image-gallery__thumbnail';
                button.setAttribute('aria-label', `Xem ảnh ${thumbnailIndex + 1}: ${thumbnail.title || thumbnail.alt || 'Ảnh sản phẩm'}`);
                const image = doc.createElement('img');
                image.src = thumbnail.src;
                image.alt = '';
                image.loading = 'lazy';
                button.appendChild(image);
                button.addEventListener('click', () => setIndex(thumbnailIndex));
                thumbnailButtons.push(button);
                elements.thumbnailTrack.appendChild(button);
            });
        }

        function measureThumbnailLayout() {
            const first = elements.thumbnailTrack.firstElementChild;
            const second = elements.thumbnailTrack.children[1];
            if (!first) return { capacity: 0, stride: 0 };
            const firstRect = first.getBoundingClientRect();
            const gap = second
                ? Math.max(0, second.getBoundingClientRect().left - firstRect.left - firstRect.width)
                : 0;
            const stride = second ? second.getBoundingClientRect().left - firstRect.left : firstRect.width + gap;
            return {
                capacity: getThumbnailCapacity(elements.thumbnails.clientWidth, firstRect.width, gap),
                stride
            };
        }

        function updateThumbnailNavigation(keepSelectedVisible = false) {
            if (!elements || items.length < 2) return;
            elements.thumbnailPrevious.hidden = true;
            elements.thumbnailNext.hidden = true;
            let layout = measureThumbnailLayout();
            let capacity = layout.capacity;
            if (items.length > capacity) {
                elements.thumbnailPrevious.hidden = false;
                elements.thumbnailNext.hidden = false;
                layout = measureThumbnailLayout();
                capacity = layout.capacity;
            } else {
                thumbnailStart = 0;
            }

            if (keepSelectedVisible) {
                thumbnailStart = keepSelectedThumbnailVisible(thumbnailStart, index, items.length, capacity);
            }
            const state = getThumbnailNavigationState(thumbnailStart, items.length, capacity);
            thumbnailStart = state.start;
            elements.thumbnailPrevious.disabled = state.previousDisabled;
            elements.thumbnailNext.disabled = state.nextDisabled;
            elements.thumbnailTrack.style.transform = `translate3d(-${thumbnailStart * layout.stride}px, 0, 0)`;
        }

        function moveThumbnails(direction) {
            const layout = measureThumbnailLayout();
            thumbnailStart = moveThumbnailStart(thumbnailStart, direction, items.length, layout.capacity);
            updateThumbnailNavigation();
        }

        function setIndex(nextIndex) {
            if (!items.length) return;
            index = (nextIndex + items.length) % items.length;
            const keepThumbnailFocus = elements.thumbnails.contains(doc.activeElement);
            const item = items[index];
            elements.title.textContent = item.title || item.alt || `Ảnh ${index + 1}`;
            elements.count.textContent = `${index + 1} / ${items.length}`;
            const layout = getGalleryLayout(items.length);
            elements.previous.hidden = !layout.showNavigation;
            elements.next.hidden = !layout.showNavigation;
            elements.image.hidden = false;
            elements.error.hidden = true;
            elements.image.alt = item.alt || item.title || '';
            elements.image.onerror = () => {
                elements.image.hidden = true;
                elements.error.hidden = false;
            };
            elements.image.src = item.src;
            thumbnailButtons.forEach((button, thumbnailIndex) => {
                if (thumbnailIndex === index) button.setAttribute('aria-current', 'true');
                else button.removeAttribute('aria-current');
            });
            if (keepThumbnailFocus) thumbnailButtons[index]?.focus();
            updateThumbnailNavigation(true);
        }

        function open(imageItems, startIndex, opener) {
            items = normalizeItems(imageItems);
            if (!items.length) return false;
            ensureDialog();
            const requested = Number.parseInt(startIndex, 10);
            index = Number.isInteger(requested) ? Math.max(0, Math.min(requested, items.length - 1)) : 0;
            returnFocus = opener || doc.activeElement;
            renderThumbnails();
            setIndex(index);
            if (!dialog.open) dialog.showModal();
            updateThumbnailNavigation(true);
            elements.close.focus();
            return true;
        }

        function openFromTrigger(trigger) {
            const galleryNode = trigger.closest('[data-gallery-items]');
            let imageItems = [];
            if (galleryNode?.dataset.galleryItems) {
                try {
                    imageItems = JSON.parse(galleryNode.dataset.galleryItems);
                } catch (_) {
                    imageItems = [];
                }
            } else {
                imageItems = Array.from(trigger.querySelectorAll('[data-gallery-item]')).map(item => ({
                    src: item.dataset.gallerySrc,
                    title: item.dataset.galleryTitle,
                    alt: item.dataset.galleryAlt
                }));
            }
            if (!imageItems.length && trigger.dataset.gallerySrc) {
                imageItems = [{
                    src: trigger.dataset.gallerySrc,
                    title: trigger.dataset.galleryTitle,
                    alt: trigger.dataset.galleryAlt || trigger.getAttribute('aria-label') || ''
                }];
            }
            const selectedSrc = trigger.dataset.gallerySrc
                || trigger.querySelector('img')?.currentSrc
                || trigger.querySelector('img')?.src;
            const startIndex = trigger.dataset.galleryStartIndex
                ?? imageItems.findIndex(item => (item.src || item.url) === selectedSrc);
            return open(imageItems, startIndex, trigger);
        }

        function close() {
            clearDialogContent();
            if (dialog?.open) dialog.close();
        }

        if (doc) {
            doc.addEventListener('click', event => {
                const trigger = event.target?.closest?.('[data-image-gallery-trigger]');
                if (trigger) openFromTrigger(trigger);
            });
            doc.addEventListener('keydown', event => {
                const trigger = event.target?.closest?.('[data-image-gallery-trigger][role="button"]');
                if (trigger && (event.key === 'Enter' || event.key === ' ')) {
                    event.preventDefault();
                    openFromTrigger(trigger);
                }
            });
        }

        return { open, close, normalizeItems };
    }

    const api = createApi(root.document);
    root.ImageGallery = api;
    if (typeof module !== 'undefined' && module.exports) module.exports = {
        ...api,
        normalizeItems,
        getGalleryLayout,
        getThumbnailCapacity,
        getThumbnailNavigationState,
        moveThumbnailStart,
        keepSelectedThumbnailVisible
    };
})(typeof globalThis !== 'undefined' ? globalThis : this);
