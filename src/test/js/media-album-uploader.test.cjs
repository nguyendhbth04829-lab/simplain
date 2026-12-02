const test = require('node:test');
const assert = require('node:assert/strict');
const MediaAlbumUploader = require('../../main/resources/static/js/media-album-uploader.js');

function createFakeDom(options = {}) {
    class FakeElement {
        constructor(tagName = 'div') {
            this.tagName = tagName.toUpperCase();
            this.children = [];
            this.parentElement = null;
            this.dataset = {};
            this.attributes = new Map();
            this.listeners = new Map();
            this.hidden = false;
            this.disabled = false;
            this.value = '';
            this.textContent = '';
            this._className = '';
            this.clicked = 0;
            this.focused = false;
            const self = this;
            this.classList = {
                _set: new Set(),
                add(...names) { names.forEach(n => this._set.add(n)); },
                remove(...names) { names.forEach(n => this._set.delete(n)); },
                toggle(n, force) {
                    const next = force === undefined ? !this._set.has(n) : Boolean(force);
                    if (next) this._set.add(n);
                    else this._set.delete(n);
                    return next;
                },
                contains(n) { return this._set.has(n); }
            };
            this.closest = selector => {
                let cursor = self;
                while (cursor) {
                    if (matches(cursor, selector)) return cursor;
                    cursor = cursor.parentElement;
                }
                return null;
            };
        }
        set className(val) {
            this._className = String(val || '');
            this.classList._set = new Set(this._className.split(/\s+/).filter(Boolean));
        }
        get className() {
            return Array.from(this.classList._set).join(' ');
        }
        appendChild(child) {
            child.parentElement = this;
            this.children.push(child);
            return child;
        }
        replaceChildren(...nodes) {
            this.children = [];
            nodes.forEach(n => this.appendChild(n));
        }
        setAttribute(name, val) {
            const v = String(val);
            this.attributes.set(name, v);
            if (name.startsWith('data-')) {
                const key = name.slice(5).replace(/-([a-z])/g, (_, c) => c.toUpperCase());
                this.dataset[key] = v;
            }
        }
        getAttribute(name) {
            return this.attributes.get(name) ?? null;
        }
        addEventListener(type, fn) {
            if (!this.listeners.has(type)) this.listeners.set(type, []);
            this.listeners.get(type).push(fn);
        }
        async dispatch(type, event = {}) {
            const evt = {
                target: this,
                defaultPrevented: false,
                preventDefault() { this.defaultPrevented = true; },
                stopPropagation() {},
                ...event
            };
            for (const fn of this.listeners.get(type) || []) {
                await fn(evt);
            }
            return evt;
        }
        querySelectorAll(selector) {
            const out = [];
            const visit = node => {
                for (const child of node.children) {
                    if (matches(child, selector)) out.push(child);
                    visit(child);
                }
            };
            visit(this);
            return out;
        }
        querySelector(selector) {
            return this.querySelectorAll(selector)[0] || null;
        }
        click() { this.clicked++; }
        focus() { this.focused = true; }
    }

    function matches(el, selector) {
        return selector.split(',').some(part => {
            const s = part.trim();
            const attrMatch = s.match(/^\[([^\]=]+)(?:="([^"]*)")?\]$/);
            if (attrMatch) {
                const attrName = attrMatch[1];
                if (attrName.startsWith('data-')) {
                    const key = attrName.slice(5).replace(/-([a-z])/g, (_, c) => c.toUpperCase());
                    return key in el.dataset && (attrMatch[2] === undefined || el.dataset[key] === attrMatch[2]);
                }
                return el.attributes.has(attrName);
            }
            if (s.startsWith('.')) return el.classList.contains(s.slice(1));
            return el.tagName.toLowerCase() === s.toLowerCase();
        });
    }

    const doc = { createElement: tag => new FakeElement(tag) };
    const form = new FakeElement('form');
    const rootEl = new FakeElement('div');
    rootEl.setAttribute('data-media-uploader', '');
    form.appendChild(rootEl);

    const fileInput = new FakeElement('input');
    fileInput.setAttribute('data-media-file-input', '');
    const serialized = new FakeElement('input');
    serialized.setAttribute('data-media-url-value', '');
    serialized.disabled = true;
    const dropzone = new FakeElement('div');
    dropzone.setAttribute('data-media-dropzone', '');
    const grid = new FakeElement('div');
    grid.setAttribute('data-media-grid', '');
    grid.hidden = true;
    const countLabel = new FakeElement('span');
    countLabel.setAttribute('data-media-count', '');
    const urlInput = new FakeElement('input');
    urlInput.setAttribute('data-media-url-input', '');
    const urlAddBtn = new FakeElement('button');
    urlAddBtn.setAttribute('data-media-url-add', '');
    const urlStatus = new FakeElement('p');
    urlStatus.setAttribute('data-media-url-status', '');

    [fileInput, serialized, dropzone, grid, countLabel, urlInput, urlAddBtn, urlStatus]
        .forEach(el => rootEl.appendChild(el));

    const revoked = [];
    let blobSeq = 1;
    let galleryClosed = 0;

    class FakeDataTransfer {
        constructor() {
            const list = [];
            this.files = list;
            this.items = { add: f => list.push(f) };
        }
    }

    const uploader = MediaAlbumUploader.create(rootEl, {
        document: doc,
        DataTransfer: FakeDataTransfer,
        urlApi: {
            createObjectURL: () => `blob:mock-${blobSeq++}`,
            revokeObjectURL: src => revoked.push(src)
        },
        gallery: { close: () => { galleryClosed++; } },
        imageLoader: options.imageLoader || (async () => {})
    });

    return { form, rootEl, fileInput, serialized, dropzone, grid, countLabel, urlInput, urlAddBtn, urlStatus, uploader, revoked, getGalleryClosed: () => galleryClosed };
}

test('MediaAlbumUploader combines files and verified URLs in one grid, blocks un-added URLs on submit, and cleans up', async () => {
    let shouldFailUrl = false;
    const dom = createFakeDom({
        imageLoader: async () => {
            if (shouldFailUrl) throw new Error('404');
        }
    });

    const f1 = { name: 'shirt-1.png', size: 120, lastModified: 1, type: 'image/png' };
    const f2 = { name: 'shirt-2.webp', size: 220, lastModified: 2, type: 'image/webp' };
    dom.uploader.addFiles([f1, f1, f2]);

    assert.equal(dom.fileInput.files.length, 2);
    assert.equal(dom.dropzone.hidden, true);
    assert.equal(dom.grid.hidden, false);
    assert.equal(dom.countLabel.textContent, '2 ảnh · Ảnh đầu làm ảnh bìa');

    // Add valid URL via Enter key
    dom.urlInput.value = 'https://cdn.example.com/look.jpg';
    const enterEvent = await dom.urlInput.dispatch('keydown', { key: 'Enter' });
    assert.equal(enterEvent.defaultPrevented, true);
    assert.equal(dom.urlInput.value, '');
    assert.equal(dom.serialized.disabled, false);
    assert.equal(dom.serialized.value, 'https://cdn.example.com/look.jpg');
    assert.equal(dom.uploader.getItems().length, 3);

    const galleryItems = JSON.parse(dom.grid.dataset.galleryItems);
    assert.equal(galleryItems.length, 3);
    assert.equal(galleryItems[2].src, 'https://cdn.example.com/look.jpg');
    assert.ok(dom.grid.querySelector('.media-badge-cover'));
    assert.ok(dom.grid.querySelector('.media-badge-link'));

    // Failing URL keeps text and shows inline error
    shouldFailUrl = true;
    dom.urlInput.value = 'https://cdn.example.com/broken.jpg';
    await dom.urlAddBtn.dispatch('click');
    assert.equal(dom.urlStatus.dataset.status, 'error');
    assert.equal(dom.urlInput.value, 'https://cdn.example.com/broken.jpg');

    // Submitting form while un-added URL sits in input blocks submission
    const submitBlocked = await dom.form.dispatch('submit');
    assert.equal(submitBlocked.defaultPrevented, true);
    assert.equal(dom.urlInput.focused, true);

    // Clear URL input -> submit succeeds & clear() revokes blob URLs
    dom.urlInput.value = '';
    const submitOk = await dom.form.dispatch('submit');
    assert.equal(submitOk.defaultPrevented, false);

    dom.uploader.clear();
    assert.deepEqual(dom.revoked, ['blob:mock-1', 'blob:mock-2']);
    assert.equal(dom.uploader.getItems().length, 0);
    assert.equal(dom.serialized.disabled, true);
    assert.equal(dom.dropzone.hidden, false);
    assert.equal(dom.grid.hidden, true);
    assert.ok(dom.getGalleryClosed() >= 1);
});
