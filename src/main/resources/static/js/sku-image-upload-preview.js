(function (root) {
    'use strict';

    function create(options) {
        const input = options.input;
        const preview = options.preview;
        const countLabel = options.countLabel;
        const doc = options.document || root.document;
        const urlApi = options.urlApi || root.URL;
        const DataTransferConstructor = options.DataTransfer || root.DataTransfer;
        const gallery = options.gallery || root.ImageGallery;
        let files = [];
        let entries = [];

        function sameFile(left, right) {
            return left === right || (
                left.name === right.name
                && left.size === right.size
                && left.lastModified === right.lastModified
                && left.type === right.type
            );
        }

        function syncInputFiles() {
            const transfer = new DataTransferConstructor();
            files.forEach(file => transfer.items.add(file));
            input.files = transfer.files;
        }

        function revokePreviewUrls() {
            gallery?.close();
            entries.forEach(entry => {
                if (entry.src) {
                    urlApi.revokeObjectURL(entry.src);
                    entry.src = null;
                }
            });
        }

        function render() {
            preview.replaceChildren();
            const galleryItems = [];
            entries.forEach((entry, fileIndex) => {
                if (!entry.src) return;
                const { file, src } = entry;
                const imageIndex = galleryItems.length;
                const item = doc.createElement('div');
                item.className = 'sku-upload-preview-item relative w-12 h-12 overflow-visible';

                const thumbnail = doc.createElement('button');
                thumbnail.type = 'button';
                thumbnail.dataset.imageGalleryTrigger = '';
                thumbnail.dataset.galleryStartIndex = String(imageIndex);
                thumbnail.className = 'w-12 h-12 rounded-lg overflow-hidden border border-slate-200 bg-white cursor-zoom-in';
                thumbnail.setAttribute('aria-label', `Xem ảnh ${imageIndex + 1}: ${file.name}`);

                const image = doc.createElement('img');
                image.src = src;
                image.alt = '';
                image.className = 'w-full h-full object-cover';
                thumbnail.appendChild(image);
                item.appendChild(thumbnail);

                galleryItems.push({ src, title: file.name, alt: `Ảnh xem trước ${file.name}` });

                const remove = doc.createElement('button');
                remove.type = 'button';
                remove.dataset.skuUploadRemove = String(fileIndex);
                remove.className = 'sku-upload-preview-remove';
                remove.setAttribute('aria-label', `Xóa ảnh ${file.name}`);
                const removeGlyph = doc.createElement('span');
                removeGlyph.className = 'sku-upload-preview-remove-glyph';
                removeGlyph.setAttribute('aria-hidden', 'true');
                removeGlyph.textContent = '×';
                remove.appendChild(removeGlyph);
                item.appendChild(remove);
                preview.appendChild(item);
            });

            if (galleryItems.length) preview.dataset.galleryItems = JSON.stringify(galleryItems);
            else delete preview.dataset.galleryItems;
            preview.classList.toggle('hidden', galleryItems.length === 0);
            countLabel.innerText = files.length ? `${files.length} ảnh đã chọn` : '0 ảnh';
        }

        function appendBatch(batch) {
            Array.from(batch || []).forEach(file => {
                if (files.some(existing => sameFile(existing, file))) return;
                files.push(file);
                entries.push({
                    file,
                    src: String(file.type || '').startsWith('image/')
                        ? urlApi.createObjectURL(file)
                        : null
                });
            });
            syncInputFiles();
            render();
        }

        function removeFile(index) {
            if (!Number.isInteger(index) || !files[index]) return;
            gallery?.close();
            const [entry] = entries.splice(index, 1);
            files.splice(index, 1);
            if (entry.src) urlApi.revokeObjectURL(entry.src);
            syncInputFiles();
            render();
        }

        preview.addEventListener('click', event => {
            const button = event.target.closest?.('[data-sku-upload-remove]');
            if (!button) return;
            event.preventDefault();
            event.stopPropagation();
            removeFile(Number(button.dataset.skuUploadRemove));
        });

        input.form?.addEventListener('reset', () => {
            clear();
        });

        function clear() {
            revokePreviewUrls();
            files = [];
            entries = [];
            input.value = '';
            delete preview.dataset.galleryItems;
            preview.replaceChildren();
            preview.classList.add('hidden');
            countLabel.innerText = '0 ảnh';
        }

        return { appendBatch, clear, revokePreviewUrls };
    }

    const api = { create };
    root.SkuImageUploadPreview = api;
    if (typeof module !== 'undefined' && module.exports) module.exports = api;
})(typeof globalThis !== 'undefined' ? globalThis : this);
