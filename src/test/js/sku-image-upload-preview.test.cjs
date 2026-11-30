const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { create } = require('../../main/resources/static/js/sku-image-upload-preview.js');

const resources = path.resolve(__dirname, '../../main/resources');

class FakeElement {
    constructor(tagName = 'div') {
        this.tagName = tagName.toUpperCase();
        this.dataset = {};
        this.attributes = new Map();
        this.children = [];
        this.listeners = new Map();
        this.parentElement = null;
        this.className = '';
        this.type = '';
        this.textContent = '';
        const classes = new Set();
        this.classList = {
            add: name => classes.add(name),
            remove: name => classes.delete(name),
            contains: name => classes.has(name),
            toggle(name, force) {
                if (force) classes.add(name);
                else classes.delete(name);
            }
        };
    }

    appendChild(child) {
        child.parentElement = this;
        this.children.push(child);
        return child;
    }

    replaceChildren(...children) {
        this.children.forEach(child => { child.parentElement = null; });
        this.children = [];
        children.forEach(child => this.appendChild(child));
    }

    addEventListener(type, listener) {
        const listeners = this.listeners.get(type) || [];
        listeners.push(listener);
        this.listeners.set(type, listeners);
    }

    dispatch(type) {
        const event = {
            type,
            target: this,
            defaultPrevented: false,
            propagationStopped: false,
            preventDefault() { this.defaultPrevented = true; },
            stopPropagation() { this.propagationStopped = true; }
        };
        for (let node = this; node; node = node.parentElement) {
            for (const listener of node.listeners.get(type) || []) listener(event);
            if (event.propagationStopped) break;
        }
        if (type === 'click' && this.type === 'submit' && !event.defaultPrevented) {
            this.form?.dispatch('submit');
        }
        return event;
    }

    click() {
        return this.dispatch('click');
    }

    closest(selector) {
        for (let node = this; node; node = node.parentElement) {
            if (selector === '[data-sku-upload-remove]' && node.dataset.skuUploadRemove !== undefined) return node;
        }
        return null;
    }

    setAttribute(name, value) {
        this.attributes.set(name, String(value));
    }
}

class FakeInput extends FakeElement {
    constructor(form) {
        super('input');
        this.form = form;
        this._files = [];
        this._value = '';
    }

    get files() { return this._files; }
    set files(files) { this._files = Array.from(files || []); }
    get value() { return this._value; }
    set value(value) {
        this._value = value;
        if (value === '') this._files = [];
    }
}

class FakeDataTransfer {
    constructor() {
        this.files = [];
        this.items = { add: file => this.files.push(file) };
    }
}

function makeFile(name, lastModified = 1) {
    return { name, size: 100, type: 'image/png', lastModified };
}

test('SKU previews append batches, remove one file without submitting, and clear URLs and count on reset', () => {
    const form = new FakeElement('form');
    let submitCount = 0;
    form.addEventListener('submit', () => { submitCount++; });
    const input = new FakeInput(form);
    const preview = new FakeElement();
    preview.parentElement = form;
    const countLabel = new FakeElement('span');
    const calls = [];
    let nextUrl = 0;
    const urlApi = {
        createObjectURL(file) {
            const url = `blob:${file.name}:${++nextUrl}`;
            calls.push(`create:${url}`);
            return url;
        },
        revokeObjectURL(url) { calls.push(`revoke:${url}`); }
    };
    const gallery = { close() { calls.push('close'); } };
    const controller = create({
        input,
        preview,
        countLabel,
        document: { createElement: tagName => new FakeElement(tagName) },
        DataTransfer: FakeDataTransfer,
        urlApi,
        gallery
    });

    const first = makeFile('front.png');
    const second = makeFile('side.png');
    input.files = [first, second];
    controller.appendBatch(input.files);
    assert.deepEqual(input.files, [first, second]);
    assert.equal(preview.children.length, 2);
    assert.equal(countLabel.innerText, '2 ảnh đã chọn');

    const repeatedFirst = makeFile('front.png');
    const third = makeFile('back.png');
    input.files = [repeatedFirst, third];
    controller.appendBatch(input.files);
    assert.deepEqual(input.files, [first, second, third]);
    assert.equal(preview.children.length, 3);
    assert.equal(countLabel.innerText, '3 ảnh đã chọn');

    const removeButton = preview.children[1].children[1];
    removeButton.form = form;
    assert.equal(removeButton.type, 'button');
    assert.equal(removeButton.attributes.get('aria-label'), 'Xóa ảnh side.png');
    const removeClick = removeButton.click();
    assert.equal(removeClick.defaultPrevented, true);
    assert.equal(submitCount, 0);
    assert.deepEqual(input.files, [first, third]);
    assert.equal(preview.children.length, 2);
    assert.equal(countLabel.innerText, '2 ảnh đã chọn');
    assert.ok(calls.indexOf('close') < calls.indexOf('revoke:blob:side.png:2'));
    assert.equal(calls.filter(call => call.startsWith('create:')).length, 3);

    const resetCallStart = calls.length;
    form.dispatch('reset');
    assert.deepEqual(input.files, []);
    assert.equal(input.value, '');
    assert.equal(preview.children.length, 0);
    assert.equal(preview.classList.contains('hidden'), true);
    assert.equal(preview.dataset.galleryItems, undefined);
    assert.equal(countLabel.innerText, '0 ảnh');
    assert.equal(calls[resetCallStart], 'close');
    assert.equal(calls.slice(resetCallStart).filter(call => call.startsWith('revoke:')).length, 2);
    assert.deepEqual(
        calls.filter(call => call.startsWith('revoke:')).sort(),
        ['revoke:blob:back.png:3', 'revoke:blob:front.png:1', 'revoke:blob:side.png:2'].sort()
    );
    assert.equal(submitCount, 0);
});

test('SKU wizard template keeps upload endpoint semantics and clears previews when closed', () => {
    const template = fs.readFileSync(path.join(resources, 'templates/admin/bien-the/hien-thi.html'), 'utf8');
    const styles = template.match(/<style>([\s\S]*?)<\/style>/)?.[1] || '';
    const closeStart = template.indexOf('function dongModalThemBienThe()');
    const closeEnd = template.indexOf('\n        }', closeStart);
    const close = template.slice(closeStart, closeEnd);

    assert.match(template, /name="filesAnh" id="inputMultiFiles" multiple accept="image\/\*"/);
    assert.match(template, /action="\/admin\/bien-the\/add" method="post"/);
    assert.match(template, /enctype="multipart\/form-data"/);
    assert.ok(template.includes('skuUploadPreview.appendBatch(input.files);'));
    assert.ok(template.includes('/js/sku-image-upload-preview.js(v=2)'));
    assert.match(close, /thuHoiUrlAnhUploadSku\(\);[\s\S]*dongModal\('modalThemBienThe'\)/);
    assert.match(styles, /\.sku-upload-preview-item:hover \.sku-upload-preview-remove/);
    assert.match(styles, /\.sku-upload-preview-item:focus-within \.sku-upload-preview-remove/);
    assert.match(styles, /\.sku-upload-preview-remove:focus-visible/);
    assert.match(styles, /@media \(hover: none\)\s*\{\s*\.sku-upload-preview-remove \{ opacity: 1; pointer-events: auto; \}/);
});

test('SKU upload remove button stays 24px with a centered 17px glyph and touch access', () => {
    const template = fs.readFileSync(path.join(resources, 'templates/admin/bien-the/hien-thi.html'), 'utf8');
    const styles = template.match(/<style>([\s\S]*?)<\/style>/)?.[1] || '';
    const detailTemplate = fs.readFileSync(path.join(resources, 'templates/admin/bien-the/view.html'), 'utf8');
    const detailStyles = detailTemplate.match(/<style>([\s\S]*?)<\/style>/)?.[1] || '';
    const uploadPreview = fs.readFileSync(path.join(resources, 'static/js/sku-image-upload-preview.js'), 'utf8');

    assert.match(template, /<div id="khungPreviewModal" class="hidden flex flex-wrap gap-1 pt-1"><\/div>/);
    assert.match(detailTemplate, /<div id="khungXemTruocAnhView" class="hidden flex flex-wrap gap-1 pt-1"><\/div>/);
    assert.doesNotMatch(detailTemplate, /id="khungXemTruocAnhView" class="[^"]*grid-cols-3|id="khungXemTruocAnhView" class="[^"]*gap-2/);
    assert.match(uploadPreview, /item\.className = 'sku-upload-preview-item relative w-12 h-12 overflow-visible';/);
    assert.match(uploadPreview, /thumbnail\.className = 'w-12 h-12 rounded-lg overflow-hidden/);
    assert.match(uploadPreview, /removeGlyph\.className = 'sku-upload-preview-remove-glyph';/);
    assert.match(uploadPreview, /removeGlyph\.textContent = '×';/);

    for (const pageStyles of [styles, detailStyles]) {
        const removeStyle = pageStyles.match(/(?:^|\n)\s*\.sku-upload-preview-remove\s*\{([^}]+)\}/)?.[1] || '';
        const glyphStyle = pageStyles.match(/(?:^|\n)\s*\.sku-upload-preview-remove-glyph\s*\{([^}]+)\}/)?.[1] || '';
        const hoverFocusReveal = pageStyles.match(/\.sku-upload-preview-item:hover \.sku-upload-preview-remove,\s*\.sku-upload-preview-item:focus-within \.sku-upload-preview-remove\s*\{([^}]+)\}/)?.[1] || '';
        const keyboardReveal = pageStyles.match(/\.sku-upload-preview-remove:focus-visible\s*\{([^}]+)\}/)?.[1] || '';
        const touchReveal = pageStyles.match(/@media \(hover: none\)\s*\{\s*\.sku-upload-preview-remove \{([^}]+)\}/)?.[1] || '';

        assert.match(removeStyle, /top:\s*-12px;/);
        assert.match(removeStyle, /right:\s*-12px;/);
        assert.match(removeStyle, /width:\s*24px;/);
        assert.match(removeStyle, /height:\s*24px;/);
        assert.match(removeStyle, /display:\s*grid;/);
        assert.match(removeStyle, /place-items:\s*center;/);
        assert.match(removeStyle, /opacity:\s*0;/);
        assert.match(removeStyle, /pointer-events:\s*none;/);
        assert.match(glyphStyle, /width:\s*17px;/);
        assert.match(glyphStyle, /height:\s*17px;/);
        assert.match(glyphStyle, /display:\s*grid;/);
        assert.match(glyphStyle, /place-items:\s*center;/);
        assert.match(glyphStyle, /border-radius:\s*50%;/);
        assert.match(pageStyles, /\.sku-upload-preview-item:hover \.sku-upload-preview-remove/);
        assert.match(pageStyles, /\.sku-upload-preview-item:focus-within \.sku-upload-preview-remove/);
        assert.match(pageStyles, /\.sku-upload-preview-remove:focus-visible/);
        assert.match(pageStyles, /@media \(hover: none\)\s*\{\s*\.sku-upload-preview-remove \{ opacity: 1; pointer-events: auto; \}/);
        assert.match(hoverFocusReveal, /opacity:\s*1;/);
        assert.match(hoverFocusReveal, /pointer-events:\s*auto;/);
        assert.match(keyboardReveal, /outline:/);
        assert.match(keyboardReveal, /opacity:\s*1;/);
        assert.match(touchReveal, /opacity:\s*1;/);
        assert.match(touchReveal, /pointer-events:\s*auto;/);
    }
});
