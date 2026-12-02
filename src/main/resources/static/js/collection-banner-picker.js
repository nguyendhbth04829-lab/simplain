(function (root) {
    'use strict';

    function isValidBannerUrl(url) {
        const trimmed = String(url || '').trim();
        if (!trimmed) return false;
        if (trimmed.startsWith('/uploads/')) return true;
        try {
            const parsed = new URL(trimmed);
            return parsed.protocol === 'http:' || parsed.protocol === 'https:';
        } catch (_) {
            return false;
        }
    }

    function defaultProbeImage(url, win) {
        return new Promise((resolve, reject) => {
            const Img = win.Image;
            if (typeof Img !== 'function') {
                resolve(url);
                return;
            }
            const img = new Img();
            let settled = false;
            const finish = ok => {
                if (settled) return;
                settled = true;
                if (ok) resolve(url);
                else reject(new Error('Không tải được ảnh từ đường dẫn này.'));
            };
            img.onload = () => {
                if (typeof img.decode === 'function') {
                    img.decode().then(() => finish(true)).catch(() => finish(true));
                } else {
                    finish(true);
                }
            };
            img.onerror = () => finish(false);
            img.src = url;
        });
    }

    function create(container, options = {}) {
        if (!container) return null;
        const doc = options.document || root.document;
        const win = options.window || root;
        const probeImage = options.probeImage || (url => defaultProbeImage(url, win));

        const tabs = Array.from(container.querySelectorAll('[data-banner-tab]') || []);
        const panels = Array.from(container.querySelectorAll('[data-banner-panel]') || []);
        const fileInput = container.querySelector('input[type="file"][name="fileBanner"]');
        const urlInput = container.querySelector('input[name="hinhBannerUrl"]');
        const verifyBtn = container.querySelector('[data-banner-verify]');
        const urlClearBtn = container.querySelector('[data-banner-url-clear]');
        const urlStatus = container.querySelector('[data-banner-url-status]');
        const removeFlag = container.querySelector('[data-banner-remove-flag]');
        const previewWrap = container.querySelector('[data-banner-preview-wrap]');
        const previewTrigger = container.querySelector('[data-banner-preview-trigger]');
        const previewImg = container.querySelector('[data-banner-preview-img]');
        const removeBtn = container.querySelector('[data-banner-remove-btn]');
        const emptyState = container.querySelector('[data-banner-empty]');
        const form = container.closest?.('form') || null;

        let activeTab = tabs.find(tab => tab.classList?.contains('is-active'))?.dataset?.bannerTab || 'file';
        let verifiedUrl = String(urlInput?.value || '').trim();
        let verifyToken = 0;

        function setStatus(message, tone = 'muted') {
            if (!urlStatus) return;
            urlStatus.textContent = message || '';
            urlStatus.classList.toggle('hidden', !message);
            urlStatus.classList.toggle('text-emerald-700', tone === 'success');
            urlStatus.classList.toggle('text-rose-600', tone === 'error');
            urlStatus.classList.toggle('text-slate-500', tone === 'muted');
        }

        function showPreview(src) {
            if (!previewWrap || !previewImg) return;
            const clean = String(src || '').trim();
            if (!clean) {
                previewWrap.classList.add('hidden');
                previewImg.src = '';
                if (previewTrigger) previewTrigger.dataset.gallerySrc = '';
                if (emptyState) emptyState.classList.remove('hidden');
                return;
            }
            previewImg.src = clean;
            if (previewTrigger) previewTrigger.dataset.gallerySrc = clean;
            previewWrap.classList.remove('hidden');
            if (emptyState) emptyState.classList.add('hidden');
        }

        function setTab(nextTab) {
            activeTab = nextTab === 'url' ? 'url' : 'file';
            tabs.forEach(tab => {
                const selected = tab.dataset.bannerTab === activeTab;
                tab.classList.toggle('is-active', selected);
                tab.setAttribute('aria-selected', String(selected));
            });
            panels.forEach(panel => {
                panel.classList.toggle('hidden', panel.dataset.bannerPanel !== activeTab);
            });
        }

        function clearFileInput() {
            if (fileInput) fileInput.value = '';
        }

        function clearUrlInput() {
            verifyToken++;
            verifiedUrl = '';
            if (urlInput) urlInput.value = '';
            setStatus('');
        }

        function removeBanner() {
            clearFileInput();
            clearUrlInput();
            if (removeFlag) removeFlag.value = 'true';
            showPreview('');
        }

        async function verifyUrl() {
            const candidate = String(urlInput?.value || '').trim();
            if (!candidate) {
                setStatus('Vui lòng nhập đường dẫn ảnh trước khi kiểm tra.', 'error');
                urlInput?.focus?.();
                return false;
            }
            if (!isValidBannerUrl(candidate)) {
                setStatus('Link ảnh không hợp lệ (chỉ hỗ trợ http://, https:// hoặc /uploads/...).', 'error');
                urlInput?.focus?.();
                return false;
            }

            const token = ++verifyToken;
            if (verifyBtn) verifyBtn.disabled = true;
            setStatus('Đang kiểm tra ảnh...', 'muted');

            try {
                await probeImage(candidate);
                if (token !== verifyToken) return false;
                verifiedUrl = candidate;
                if (urlInput) urlInput.value = candidate;
                clearFileInput();
                if (removeFlag) removeFlag.value = 'false';
                showPreview(candidate);
                setStatus('Ảnh hợp lệ, đã cập nhật xem trước.', 'success');
                return true;
            } catch (error) {
                if (token !== verifyToken) return false;
                verifiedUrl = '';
                setStatus(error?.message || 'Không tải được ảnh từ đường dẫn này.', 'error');
                return false;
            } finally {
                if (verifyBtn) verifyBtn.disabled = false;
            }
        }

        function handleFileChange() {
            const file = fileInput?.files?.[0];
            if (!file) return;
            if (removeFlag) removeFlag.value = 'false';
            setStatus('');
            const Reader = options.FileReader || win.FileReader;
            if (typeof Reader === 'function') {
                const reader = new Reader();
                reader.onload = event => showPreview(event?.target?.result || '');
                reader.readAsDataURL(file);
            } else if (win.URL?.createObjectURL) {
                showPreview(win.URL.createObjectURL(file));
            }
        }

        function reset() {
            clearFileInput();
            clearUrlInput();
            if (removeFlag) removeFlag.value = 'false';
            showPreview('');
            setTab('file');
        }

        tabs.forEach(tab => {
            tab.addEventListener('click', () => setTab(tab.dataset.bannerTab));
        });

        fileInput?.addEventListener('change', handleFileChange);

        urlInput?.addEventListener('input', () => {
            const current = String(urlInput.value || '').trim();
            if (current !== verifiedUrl) {
                verifiedUrl = '';
                setStatus(current ? 'Bấm biểu tượng kính lúp để kiểm tra ảnh.' : '', 'muted');
            }
        });

        urlInput?.addEventListener('keydown', event => {
            if (event.key === 'Enter') {
                event.preventDefault();
                verifyUrl();
            }
        });

        verifyBtn?.addEventListener('click', verifyUrl);
        urlClearBtn?.addEventListener('click', () => {
            clearUrlInput();
            if (!fileInput?.files?.length) {
                if (removeFlag) removeFlag.value = 'true';
                showPreview('');
            }
            urlInput?.focus?.();
        });
        removeBtn?.addEventListener('click', removeBanner);

        form?.addEventListener('submit', event => {
            const currentUrl = String(urlInput?.value || '').trim();
            const hasFile = Boolean(fileInput?.files?.length);
            if (activeTab === 'url' && currentUrl && !hasFile && currentUrl !== verifiedUrl) {
                event.preventDefault();
                setStatus('Vui lòng bấm kiểm tra link ảnh trước khi lưu.', 'error');
                urlInput?.focus?.();
            }
        });

        setTab(activeTab);

        return {
            setTab,
            verifyUrl,
            removeBanner,
            reset,
            getActiveTab: () => activeTab,
            getVerifiedUrl: () => verifiedUrl
        };
    }

    function attachAll(doc = root.document, options = {}) {
        if (!doc) return [];
        const pickers = Array.from(doc.querySelectorAll('[data-banner-picker]') || []);
        return pickers.map(container => {
            const instance = create(container, { ...options, document: doc });
            if (container.id === 'collectionAddBannerPicker') {
                root.collectionAddBannerPicker = instance;
            }
            return instance;
        }).filter(Boolean);
    }

    const api = { create, attachAll, isValidBannerUrl };
    root.CollectionBannerPicker = api;
    if (typeof module !== 'undefined' && module.exports) module.exports = api;

    if (root.document) {
        if (root.document.readyState === 'loading') {
            root.document.addEventListener('DOMContentLoaded', () => attachAll(root.document));
        } else {
            attachAll(root.document);
        }
    }
})(typeof globalThis !== 'undefined' ? globalThis : this);
