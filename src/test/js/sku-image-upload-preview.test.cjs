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

test('SKU wizard template uses unified media uploader and clears previews when closed', () => {
    const template = fs.readFileSync(path.join(resources, 'templates/admin/bien-the/hien-thi.html'), 'utf8');
    const fragment = fs.readFileSync(path.join(resources, 'templates/admin/fragments/media-album-uploader.html'), 'utf8');
    const closeStart = template.indexOf('function dongModalThemBienThe()');
    const closeEnd = template.indexOf('\n        }', closeStart);
    const close = template.slice(closeStart, closeEnd);

    assert.ok(template.includes("admin/fragments/media-album-uploader :: uploader('skuWizardMedia', 'inputMultiFiles', 'duongDanAnhUrlWizard'"));
    assert.match(fragment, /name="filesAnh"[\s\S]*multiple[\s\S]*accept="image\/\*"/);
    assert.match(template, /action="\/admin\/bien-the\/add" method="post"/);
    assert.match(template, /enctype="multipart\/form-data"/);
    assert.ok(template.includes("MediaAlbumUploader.create(document.getElementById('skuWizardMedia')"));
    assert.ok(template.includes('/js/media-album-uploader.js(v=1)'));
    assert.match(close, /thuHoiUrlAnhUploadSku\(\);[\s\S]*dongModal\('modalThemBienThe'\)/);
});

test('unified media uploader CSS enforces accessible remove buttons and cover badge', () => {
    const mediaCss = fs.readFileSync(path.join(resources, 'static/css/media-album-uploader.css'), 'utf8');
    const mediaJs = fs.readFileSync(path.join(resources, 'static/js/media-album-uploader.js'), 'utf8');

    assert.match(mediaCss, /\.media-tile-remove\s*\{[^}]*width:\s*24px;[^}]*height:\s*24px;/s);
    assert.match(mediaCss, /\.media-tile-remove:focus-visible/);
    assert.match(mediaCss, /\.media-tile-preview:focus-visible/);
    assert.match(mediaJs, /coverBadge\.textContent = 'Ảnh bìa'/);
    assert.match(mediaJs, /removeBtn\.textContent = '×'/);
});
