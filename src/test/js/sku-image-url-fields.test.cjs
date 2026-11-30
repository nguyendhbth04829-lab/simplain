const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const { create } = require('../../main/resources/static/js/sku-image-url-fields.js');

const resources = path.resolve(__dirname, '../../main/resources');

class FakeElement {
    constructor(tagName = 'div', ownerDocument = null) {
        this.tagName = tagName.toUpperCase();
        this.ownerDocument = ownerDocument;
        this.dataset = {};
        this.attributes = new Map();
        this.children = [];
        this.listeners = new Map();
        this.parentElement = null;
        this.className = '';
        this.value = '';
        this.type = '';
        this.textContent = '';
        this.id = '';
        this.hidden = false;
        this.disabled = false;
    }

    appendChild(child) {
        child.parentElement = this;
        child.ownerDocument = this.ownerDocument;
        this.children.push(child);
        return child;
    }

    replaceChildren(...children) {
        this.children.forEach(child => { child.parentElement = null; });
        this.children = [];
        children.forEach(child => this.appendChild(child));
    }

    remove() {
        if (!this.parentElement) return;
        this.parentElement.children = this.parentElement.children.filter(child => child !== this);
        this.parentElement = null;
    }

    get previousElementSibling() {
        if (!this.parentElement) return null;
        const siblings = this.parentElement.children;
        return siblings[siblings.indexOf(this) - 1] || null;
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
            preventDefault() { this.defaultPrevented = true; }
        };
        for (const listener of this.listeners.get(type) || []) listener(event);
        return event;
    }

    querySelector(selector) {
        return this.querySelectorAll(selector)[0] || null;
    }

    querySelectorAll(selector) {
        const dataKey = selector.match(/^\[data-(.+)\]$/)?.[1]
            .replace(/-([a-z])/g, (_, letter) => letter.toUpperCase());
        const matches = [];
        const visit = node => {
            node.children.forEach(child => {
                if (dataKey && child.dataset[dataKey] !== undefined) matches.push(child);
                visit(child);
            });
        };
        visit(this);
        return matches;
    }

    closest(selector) {
        for (let node = this; node; node = node.parentElement) {
            if (selector === 'form' && node.tagName === 'FORM') return node;
        }
        return null;
    }

    setAttribute(name, value) {
        this.attributes.set(name, String(value));
    }

    getAttribute(name) {
        return this.attributes.get(name) ?? null;
    }

    focus() {
        if (this.ownerDocument) this.ownerDocument.activeElement = this;
    }
}

class FakeDocument {
    constructor() {
        this.baseURI = 'http://localhost/';
    }

    createElement(tagName) {
        return new FakeElement(tagName, this);
    }
}

function makeFixture(options = {}) {
    const document = new FakeDocument();
    const form = new FakeElement('form', document);
    const container = new FakeElement('div', document);
    container.id = 'imageUrls';
    const imageArea = new FakeElement('div', document);
    const list = new FakeElement('div', document);
    list.dataset.skuImageUrlList = '';
    let firstRow = null;
    let firstInput = null;
    let firstVerify = null;
    let firstRemove = null;
    let firstStatus = null;
    if (options.initialRows !== 0) {
        firstRow = new FakeElement('div', document);
        firstRow.dataset.skuImageUrlRow = '';
        firstVerify = new FakeElement('button', document);
        firstVerify.dataset.skuImageUrlVerify = '';
        firstRow.appendChild(firstVerify);
        firstInput = new FakeElement('input', document);
        firstInput.dataset.skuImageUrlInput = '';
        firstRow.appendChild(firstInput);
        firstRemove = new FakeElement('button', document);
        firstRemove.dataset.skuImageUrlRemove = '';
        firstRow.appendChild(firstRemove);
        firstStatus = new FakeElement('span', document);
        firstStatus.dataset.skuImageUrlStatus = '';
        firstRow.appendChild(firstStatus);
        list.appendChild(firstRow);
    }
    const addButton = new FakeElement('button', document);
    addButton.dataset.skuImageUrlAdd = '';
    const preview = new FakeElement('div', document);
    preview.dataset.skuImageUrlPreview = '';
    preview.hidden = true;
    const serialized = new FakeElement('input', document);
    serialized.dataset.skuImageUrlValue = '';
    container.appendChild(list);
    container.appendChild(addButton);
    container.appendChild(serialized);
    imageArea.appendChild(preview);
    imageArea.appendChild(container);
    form.appendChild(imageArea);
    const controller = create(container, { ...options, preview });
    return {
        document, form, container, list, firstRow, firstInput, firstVerify, firstRemove, firstStatus,
        preview, addButton, serialized, controller
    };
}

function deferred() {
    let resolve;
    let reject;
    const promise = new Promise((yes, no) => { resolve = yes; reject = no; });
    return { promise, resolve, reject };
}

function settle() {
    return new Promise(resolve => setImmediate(resolve));
}

test('typing alone does not test, preview, or serialize the URL', () => {
    let loadCount = 0;
    const fixture = makeFixture({ imageLoader: () => { loadCount++; return Promise.resolve(); } });
    fixture.firstInput.value = 'https://example.com/front.jpg';
    fixture.firstInput.dispatch('input');

    assert.equal(loadCount, 0);
    assert.equal(fixture.serialized.value, '');
    assert.equal(fixture.serialized.disabled, true);
    assert.equal(fixture.preview.hidden, true);
    assert.equal(fixture.preview.dataset.galleryItems, undefined);
    assert.equal(fixture.firstStatus.dataset.status, 'idle');
});

test('an empty URL list is optional and the first added row can be removed and added again', () => {
    const fixture = makeFixture({ initialRows: 0 });
    assert.equal(fixture.list.querySelectorAll('[data-sku-image-url-row]').length, 0);
    assert.equal(fixture.serialized.value, '');
    assert.equal(fixture.serialized.disabled, true);
    assert.equal(fixture.preview.hidden, true);
    assert.equal(fixture.form.dispatch('submit').defaultPrevented, false);

    fixture.addButton.dispatch('click');
    const firstRow = fixture.list.querySelector('[data-sku-image-url-row]');
    const firstInput = firstRow.querySelector('[data-sku-image-url-input]');
    const firstId = firstInput.id;
    assert.equal(fixture.list.querySelectorAll('[data-sku-image-url-row]').length, 1);
    assert.equal(fixture.document.activeElement, firstInput);

    firstRow.querySelector('[data-sku-image-url-remove]').dispatch('click');
    assert.equal(fixture.list.querySelectorAll('[data-sku-image-url-row]').length, 0);
    assert.equal(fixture.serialized.value, '');
    assert.equal(fixture.preview.hidden, true);
    assert.equal(fixture.document.activeElement, fixture.addButton);

    fixture.addButton.dispatch('click');
    const repeatedRow = fixture.list.querySelector('[data-sku-image-url-row]');
    assert.notEqual(repeatedRow.querySelector('[data-sku-image-url-input]').id, firstId);
    repeatedRow.querySelector('[data-sku-image-url-remove]').dispatch('click');
    assert.equal(fixture.list.querySelectorAll('[data-sku-image-url-row]').length, 0);
});

test('verification waits for browser image load and decode, then adds preview and hidden value', async () => {
    const loaded = [];
    class FakeImage {
        set src(value) {
            this.url = value;
            loaded.push(this);
            queueMicrotask(() => this.onload());
        }

        decode() {
            this.decoded = true;
            return Promise.resolve();
        }
    }
    const fixture = makeFixture({ Image: FakeImage });
    fixture.firstInput.value = 'https://example.com/front.jpg';
    fixture.firstInput.dispatch('input');
    fixture.firstVerify.dispatch('click');
    assert.equal(fixture.firstStatus.dataset.status, 'checking');
    assert.equal(fixture.serialized.value, '');
    assert.equal(fixture.preview.hidden, true);

    await settle();
    assert.equal(loaded.length, 1);
    assert.equal(loaded[0].url, 'https://example.com/front.jpg');
    assert.equal(loaded[0].decoded, true);
    assert.equal(fixture.firstStatus.dataset.status, 'success');
    assert.equal(fixture.firstStatus.textContent, 'Ảnh tải được, chờ lưu');
    assert.equal(fixture.serialized.value, 'https://example.com/front.jpg');
    assert.equal(fixture.serialized.disabled, false);
    assert.equal(fixture.preview.hidden, false);
    assert.deepEqual(JSON.parse(fixture.preview.dataset.galleryItems).map(item => item.src), [
        'https://example.com/front.jpg'
    ]);
    assert.equal(fixture.preview.children[0].dataset.imageGalleryTrigger, '');
});

test('invalid and failed image URLs never enter the preview or hidden value', async () => {
    let loadCount = 0;
    const fixture = makeFixture({ imageLoader: () => {
        loadCount++;
        return Promise.reject(new Error('hotlink denied'));
    } });
    fixture.firstInput.value = 'javascript:alert(1)';
    fixture.firstInput.dispatch('input');
    fixture.firstVerify.dispatch('click');
    await settle();
    assert.equal(loadCount, 0, 'invalid schemes are rejected before loading');
    assert.equal(fixture.firstStatus.dataset.status, 'failure');
    assert.equal(fixture.serialized.value, '');

    fixture.firstInput.value = 'https://example.com/blocked.jpg';
    fixture.firstInput.dispatch('input');
    fixture.firstVerify.dispatch('click');
    await settle();
    assert.equal(loadCount, 1);
    assert.equal(fixture.firstStatus.dataset.status, 'failure');
    assert.equal(fixture.serialized.value, '');
    assert.equal(fixture.preview.hidden, true);
});

test('editing a verified URL immediately invalidates its preview and serialized value', async () => {
    const fixture = makeFixture({ imageLoader: () => Promise.resolve() });
    fixture.firstInput.value = 'https://example.com/verified.jpg';
    fixture.firstInput.dispatch('input');
    fixture.firstVerify.dispatch('click');
    await settle();
    assert.equal(fixture.serialized.value, 'https://example.com/verified.jpg');

    fixture.firstInput.value = 'https://example.com/changed.jpg';
    fixture.firstInput.dispatch('input');
    assert.equal(fixture.firstStatus.dataset.status, 'idle');
    assert.equal(fixture.serialized.value, '');
    assert.equal(fixture.preview.hidden, true);
});

test('verified URLs keep row order and the existing comma-delimited hidden-field format', async () => {
    const fixture = makeFixture({ imageLoader: () => Promise.resolve() });
    fixture.firstInput.value = 'https://example.com/front.jpg';
    fixture.firstInput.dispatch('input');
    fixture.firstVerify.dispatch('click');
    await settle();

    fixture.addButton.dispatch('click');
    const secondRow = fixture.list.querySelectorAll('[data-sku-image-url-row]')[1];
    const secondInput = secondRow.querySelector('[data-sku-image-url-input]');
    secondInput.value = 'https://example.com/back.jpg';
    secondInput.dispatch('input');
    secondRow.querySelector('[data-sku-image-url-verify]').dispatch('click');
    await settle();

    assert.equal(fixture.serialized.value, 'https://example.com/front.jpg,https://example.com/back.jpg');
    assert.deepEqual(JSON.parse(fixture.preview.dataset.galleryItems).map(item => item.src), [
        'https://example.com/front.jpg',
        'https://example.com/back.jpg'
    ]);
});

test('stale verification after URL change or row removal is ignored', async () => {
    const requests = [];
    const fixture = makeFixture({ imageLoader: url => {
        const request = deferred();
        requests.push({ url, ...request });
        return request.promise;
    } });
    fixture.firstInput.value = 'https://example.com/old.jpg';
    fixture.firstInput.dispatch('input');
    fixture.firstVerify.dispatch('click');
    fixture.firstInput.value = 'https://example.com/new.jpg';
    fixture.firstInput.dispatch('input');
    requests[0].resolve();
    await settle();
    assert.equal(fixture.serialized.value, '');
    assert.equal(fixture.preview.hidden, true);

    fixture.addButton.dispatch('click');
    const removedRow = fixture.list.querySelectorAll('[data-sku-image-url-row]')[1];
    const removedField = removedRow.querySelector('[data-sku-image-url-input]');
    removedField.value = 'https://example.com/removed.jpg';
    removedField.dispatch('input');
    removedRow.querySelector('[data-sku-image-url-verify]').dispatch('click');
    const remove = removedRow.querySelector('[data-sku-image-url-remove]');
    remove.dispatch('click');
    requests[1].resolve();
    await settle();
    assert.equal(fixture.list.querySelectorAll('[data-sku-image-url-row]').length, 1);
    assert.equal(fixture.serialized.value, '');
    assert.equal(fixture.preview.hidden, true);
});

test('submission is blocked and focuses verify action until every non-empty URL is verified', async () => {
    const fixture = makeFixture({ imageLoader: () => Promise.resolve() });
    fixture.firstInput.value = 'https://example.com/front.jpg';
    fixture.firstInput.dispatch('input');
    const blocked = fixture.form.dispatch('submit');
    assert.equal(blocked.defaultPrevented, true);
    assert.equal(fixture.document.activeElement, fixture.firstVerify);
    assert.match(fixture.firstStatus.textContent, /Kiểm tra & thêm ảnh/);

    fixture.firstVerify.dispatch('click');
    await settle();
    const allowed = fixture.form.dispatch('submit');
    assert.equal(allowed.defaultPrevented, false);
    assert.equal(fixture.serialized.value, 'https://example.com/front.jpg');
});

test('added URL rows place accessible verify and remove controls around the input', () => {
    const fixture = makeFixture();
    fixture.addButton.dispatch('click');
    const rows = fixture.list.querySelectorAll('[data-sku-image-url-row]');
    assert.equal(rows.length, 2);
    assert.deepEqual(rows[1].children.slice(0, 3).map(child => child.dataset.skuImageUrlVerify !== undefined
        ? 'verify'
        : child.dataset.skuImageUrlInput !== undefined ? 'input' : 'remove'), ['verify', 'input', 'remove']);
    const verify = rows[1].querySelector('[data-sku-image-url-verify]');
    assert.equal(verify.getAttribute('aria-label'), 'Tìm kiếm và kiểm tra URL ảnh 2');
    assert.equal(verify.children[0].className, 'fa-solid fa-magnifying-glass');
    assert.equal(rows[1].querySelector('[data-sku-image-url-remove]').textContent, '×');
    assert.equal(fixture.form.dispatch('submit').defaultPrevented, false);
    rows[1].querySelector('[data-sku-image-url-remove]').dispatch('click');
    assert.equal(fixture.list.querySelectorAll('[data-sku-image-url-row]').length, 1);
});

test('X removes a populated single URL row and clears its payload and preview', async () => {
    const fixture = makeFixture({ imageLoader: () => Promise.resolve() });
    fixture.firstInput.value = 'https://example.com/front.jpg';
    fixture.firstInput.dispatch('input');
    fixture.firstVerify.dispatch('click');
    await settle();
    assert.equal(fixture.serialized.value, 'https://example.com/front.jpg');

    fixture.firstRemove.dispatch('click');
    assert.equal(fixture.list.querySelectorAll('[data-sku-image-url-row]').length, 0);
    assert.equal(fixture.serialized.value, '');
    assert.equal(fixture.preview.hidden, true);
    assert.equal(fixture.document.activeElement, fixture.addButton);
});

test('create and edit forms start with no URL rows and keep optional shared URL controls', () => {
    const createTemplate = fs.readFileSync(path.join(resources, 'templates/admin/bien-the/hien-thi.html'), 'utf8');
    const editTemplate = fs.readFileSync(path.join(resources, 'templates/admin/bien-the/view.html'), 'utf8');
    const fieldsScript = fs.readFileSync(path.join(resources, 'static/js/sku-image-url-fields.js'), 'utf8');

    assert.match(createTemplate, /action="\/admin\/bien-the\/add"/);
    assert.match(editTemplate, /action="\/admin\/bien-the\/upload-anh"/);
    for (const template of [createTemplate, editTemplate]) {
        assert.match(template, /class="sku-image-url-preview" data-sku-image-url-preview/);
        assert.match(template, /sku-image-url-fields\.css\(v=5\)/);
        assert.match(template, /sku-image-url-fields\.js\(v=7\)/);
        assert.match(template, /type="hidden" name="duongDanAnhUrl" data-sku-image-url-value/);
        const list = template.match(/<div id="skuImageUrlList(?:Wizard|View)"[^>]*data-sku-image-url-list>([\s\S]*?)<\/div>/)?.[1];
        assert.equal(list?.includes('data-sku-image-url-row'), false, 'URL list starts empty');
        assert.match(template, /data-sku-image-url-add[^>]*[\s\S]*?<span>Thêm URL ảnh<\/span>/);
    }

    assert.match(fieldsScript, /row\.appendChild\(makeVerifyButton\(row\)\);[\s\S]*?row\.appendChild\(input\);[\s\S]*?row\.appendChild\(makeRemoveButton\(row\)\);[\s\S]*?makeStatus\(row\);/);
    assert.match(fieldsScript, /button\.addEventListener\('click', \(\) => removeRow\(row\)\)/);
    assert.match(fieldsScript, /const focusTarget = previousRow \|\| rows\(\)\[0\];[\s\S]*\|\| addButton\)\.focus\(\)/);
    const styles = fs.readFileSync(path.join(resources, 'static/css/sku-image-url-fields.css'), 'utf8');
    assert.match(styles, /\.sku-image-url-verify\s*\{[^}]*width:\s*40px;[^}]*height:\s*40px;/s);
    assert.match(styles, /\.sku-image-url-remove:focus-visible/);
    assert.match(styles, /\.sku-image-url-verify:focus-visible/);
});
