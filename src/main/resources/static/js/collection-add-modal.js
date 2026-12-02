(function (root) {
    'use strict';

    const FLASH_KEY = 'collectionFlashSuccess';

    function create(form, options = {}) {
        if (!form) return null;
        const win = options.window || root;
        const doc = options.document || root.document;
        const fetchImpl = options.fetch || win.fetch?.bind(win);
        const FormDataImpl = options.FormData || win.FormData;

        const errorBanner = form.querySelector('[data-modal-error-banner]');
        const errorText = form.querySelector('[data-modal-error-text]');
        const fieldErrors = Array.from(form.querySelectorAll('[data-client-field-error]') || []);
        const submitBtn = form.querySelector('button[type="submit"]');

        function clearErrors() {
            if (errorBanner) errorBanner.classList.add('hidden');
            if (errorText) errorText.textContent = '';
            fieldErrors.forEach(el => {
                el.textContent = '';
                el.classList.add('hidden');
            });
        }

        function showErrors(message, errors = {}) {
            if (errorBanner && errorText) {
                errorText.textContent = message || 'Không thể lưu bộ sưu tập, vui lòng thử lại.';
                errorBanner.classList.remove('hidden');
            }
            fieldErrors.forEach(el => {
                const key = el.dataset?.clientFieldError;
                const fieldMessage = key ? errors[key] : '';
                el.textContent = fieldMessage || '';
                el.classList.toggle('hidden', !fieldMessage);
            });

            const lowerMessage = String(message || '').toLowerCase();
            if (errors.duongDanSlug || lowerMessage.includes('slug')) {
                doc?.getElementById?.('duongDanSlugBstInput')?.focus?.();
            } else if (errors.tenBoSuuTap || lowerMessage.includes('tên')) {
                doc?.getElementById?.('tenBoSuuTapInput')?.focus?.();
            }
        }

        form.addEventListener('submit', async event => {
            if (event.defaultPrevented) return;
            if (typeof form.checkValidity === 'function' && !form.checkValidity()) {
                form.reportValidity?.();
                return;
            }
            if (typeof fetchImpl !== 'function' || typeof FormDataImpl !== 'function') return;

            event.preventDefault();
            clearErrors();
            if (submitBtn) submitBtn.disabled = true;

            try {
                const action = form.getAttribute?.('action') || form.action || '/admin/bo-suu-tap/add';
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
                    win.location?.assign?.(data.redirectUrl || '/admin/bo-suu-tap/hien-thi');
                    return;
                }

                showErrors(data.message || 'Không thể lưu bộ sưu tập.', data.fieldErrors || {});
            } catch (_) {
                showErrors('Không thể kết nối đến máy chủ, vui lòng thử lại.');
            } finally {
                if (submitBtn) submitBtn.disabled = false;
            }
        });

        return { clearErrors, showErrors };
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
        const form = doc.getElementById('collectionAddForm');
        const instance = create(form, { ...options, document: doc });
        if (instance) root.collectionAddModal = instance;
        return instance;
    }

    const api = { create, attachAll, consumeFlashSuccess, FLASH_KEY };
    root.CollectionAddModal = api;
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
