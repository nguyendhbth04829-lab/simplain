const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const SkuAttributePicker = require('../../main/resources/static/js/sku-attribute-picker.js');
const {
    filterOptions,
    selected,
    isRequiredSelectionMissing,
    isValidHex
} = SkuAttributePicker;

test('the wizard inline script remains valid JavaScript', () => {
    const template = fs.readFileSync(path.resolve(__dirname, '../../main/resources/templates/admin/bien-the/hien-thi.html'), 'utf8');
    const inlineScript = template.match(/<script th:inline="javascript">([\s\S]*?)<\/script>/)?.[1];

    assert.ok(inlineScript);
    assert.doesNotThrow(() => new Function(inlineScript));
});

test('step two skips definitions without catalog values and keeps populated groups renderable', () => {
    const template = fs.readFileSync(path.resolve(__dirname, '../../main/resources/templates/admin/bien-the/hien-thi.html'), 'utf8');
    const controller = fs.readFileSync(path.resolve(__dirname, '../../main/java/vn/fpoly/simplain/controller/BienTheSanPhamController.java'), 'utf8');
    const stepStart = template.indexOf('id="skuWizardStep2"');
    const stepEnd = template.indexOf('id="skuWizardStep3"', stepStart);
    const stepTwo = template.slice(stepStart, stepEnd);
    const fieldsetStart = stepTwo.indexOf('<fieldset th:each="thuocTinh : ${listThuocTinhTaoSku}"');
    const fieldsetEnd = stepTwo.indexOf('</fieldset>', fieldsetStart);
    const group = stepTwo.slice(fieldsetStart, fieldsetEnd);

    assert.ok(controller.includes('valuesByAttribute.values().stream().anyMatch(values -> values != null && !values.isEmpty())'));
    assert.ok(stepTwo.includes('th:unless="${coNhomThuocTinhTaoSku}"'));
    assert.ok(stepTwo.includes('th:if="${coNhomThuocTinhTaoSku}"'));
    assert.match(group, /th:if="\$\{!#lists\.isEmpty\(giaTriThuocTinhTaoSku\[thuocTinh\.id\]\)\}"/);
    assert.ok(group.includes('th:each="catalogOption : ${giaTriThuocTinhTaoSku[thuocTinh.id]}"'));
    assert.ok(group.includes('th:required="${thuocTinh.maThuocTinh == \'mauSac\' or thuocTinh.maThuocTinh == \'kichThuoc\'}"'));
});

test('filter matches attribute values case-insensitively and leaves selection untouched', () => {
    const options = [
        { label: 'Đỏ đậm', hidden: false, checked: true },
        { label: 'Xanh navy', hidden: false, checked: false },
        { label: 'Trắng', hidden: false, checked: false }
    ];

    assert.equal(filterOptions(options, 'NAVY', option => option.label), 1);
    assert.deepEqual(options.map(option => option.hidden), [true, false, true]);
    assert.equal(selected(options), options[0]);
    assert.equal(options[0].checked, true);
});

test('an empty query restores only the supplied attribute group', () => {
    const colors = [{ label: 'Đỏ', hidden: true }];
    const sizes = [{ label: 'S', hidden: true }];

    assert.equal(filterOptions(colors, '', option => option.label), 1);
    assert.equal(colors[0].hidden, false);
    assert.equal(sizes[0].hidden, true);
});

test('selection returns only the checked option and no selection stays optional', () => {
    const options = [{ value: '1', checked: false }, { value: '2', checked: true }];

    assert.equal(selected(options).value, '2');
    assert.equal(selected(options.map(option => ({ ...option, checked: false }))), null);
});

test('radio clicks clear only a previously selected option after native activation finishes', () => {
    const listeners = new Map();
    const queuedTasks = [];
    const document = {
        addEventListener(type, listener) {
            const handlers = listeners.get(type) || [];
            handlers.push(listener);
            listeners.set(type, handlers);
        }
    };
    class TestEvent {
        constructor(type, options = {}) {
            this.type = type;
            this.bubbles = Boolean(options.bubbles);
            this.cancelable = Boolean(options.cancelable);
            this.defaultPrevented = false;
        }
        preventDefault() {
            if (this.cancelable) this.defaultPrevented = true;
        }
    }
    const sandbox = {
        document,
        Event: TestEvent,
        setTimeout: callback => queuedTasks.push(callback)
    };
    const pickerSource = fs.readFileSync(path.resolve(__dirname, '../../main/resources/static/js/sku-attribute-picker.js'), 'utf8');
    vm.runInNewContext(pickerSource, sandbox, { filename: 'sku-attribute-picker.js' });

    function dispatchDocument(type, target, options = {}) {
        const event = new TestEvent(type, options);
        event.target = target;
        event.key = options.key;
        event.code = options.code;
        for (const listener of listeners.get(type) || []) listener(event);
        return event;
    }

    function makeRadio(value, legacyId, { checked = false, disabled = false } = {}) {
        const inputListeners = new Map();
        let input;
        const choice = {
            querySelector(selector) {
                return selector === 'input[type="radio"][data-clear-on-repeat]' ? input : null;
            }
        };
        const clearGlyph = {
            closest: selector => selector === '.sku-attribute-choice' ? choice : null
        };
        input = {
            checked,
            disabled,
            value,
            dataset: { legacyId },
            matches: selector => selector === 'input[type="radio"][data-clear-on-repeat]',
            closest: selector => selector === '.sku-attribute-choice' ? choice : null,
            addEventListener(type, listener) {
                const handlers = inputListeners.get(type) || [];
                handlers.push(listener);
                inputListeners.set(type, handlers);
            },
            dispatchEvent(event) {
                event.target = this;
                for (const listener of inputListeners.get(event.type) || []) listener(event);
                return true;
            }
        };
        return { input, clearGlyph };
    }

    const first = makeRadio('red', 'legacy-red', { checked: true });
    const second = makeRadio('blue', 'legacy-blue');
    const options = [first.input, second.input];
    let hiddenLegacyColorId = 'legacy-red';
    let previewOption = 'red';
    const emitted = [];
    options.forEach(input => ['input', 'change'].forEach(type => input.addEventListener(type, event => {
        if (event.type === 'change') {
            const current = SkuAttributePicker.selected(options);
            hiddenLegacyColorId = current?.dataset.legacyId || '';
            previewOption = current?.value || '';
        }
        emitted.push({ type: event.type, bubbles: event.bubbles });
    })));

    function nativeRadioClick(input) {
        const previousState = options.map(option => option.checked);
        const changed = !input.checked;
        options.forEach(option => { option.checked = option === input; });
        const click = dispatchDocument('click', input, { cancelable: true });
        if (click.defaultPrevented) {
            options.forEach((option, index) => { option.checked = previousState[index]; });
        } else if (changed) {
            input.dispatchEvent(new TestEvent('input', { bubbles: true }));
            input.dispatchEvent(new TestEvent('change', { bubbles: true }));
        }
        return click;
    }

    function userClick(target, input) {
        if (input.disabled) return null;
        dispatchDocument('pointerdown', target, { pointerId: 1 });
        dispatchDocument('pointerup', target, { pointerId: 1 });
        if (target === input) return nativeRadioClick(input);

        const labelClick = dispatchDocument('click', target, { cancelable: true });
        return labelClick.defaultPrevented ? labelClick : nativeRadioClick(input);
    }

    function runQueuedTasks() {
        while (queuedTasks.length) queuedTasks.shift()();
    }

    const repeatedClick = userClick(first.input, first.input);
    assert.equal(repeatedClick.defaultPrevented, true);
    assert.equal(first.input.checked, true, 'canceled native activation restores the checked radio');
    assert.equal(hiddenLegacyColorId, 'legacy-red');
    runQueuedTasks();
    assert.equal(first.input.checked, false);
    assert.equal(hiddenLegacyColorId, '');
    assert.equal(previewOption, '');
    assert.deepEqual(emitted, [
        { type: 'input', bubbles: true },
        { type: 'change', bubbles: true }
    ]);
    assert.equal(SkuAttributePicker.selected(options), null, 'the edit draft also observes the cleared checked state');
    assert.equal(isRequiredSelectionMissing(options.map(option => ({ required: true, checked: option.checked }))), true);

    const newSelection = userClick(second.clearGlyph, second.input);
    assert.equal(newSelection.defaultPrevented, false, 'clicking an unselected tile keeps native selection');
    assert.equal(second.input.checked, true);
    assert.equal(first.input.checked, false);
    assert.equal(isRequiredSelectionMissing(options.map(option => ({ required: true, checked: option.checked }))), false);
    assert.equal(hiddenLegacyColorId, 'legacy-blue');
    assert.equal(previewOption, 'blue');

    const clearGlyphClick = userClick(second.clearGlyph, second.input);
    assert.equal(clearGlyphClick.defaultPrevented, true, 'clicking the selected tile X cancels label reactivation');
    assert.equal(second.input.checked, true, 'clearing waits until the click default action has finished');
    runQueuedTasks();
    assert.equal(second.input.checked, false);
    assert.equal(hiddenLegacyColorId, '');
    assert.equal(previewOption, '');

    const disabled = makeRadio('disabled', 'legacy-disabled', { checked: true, disabled: true });
    assert.equal(userClick(disabled.input, disabled.input), null);
    assert.equal(disabled.input.checked, true);

    const wizardTemplate = fs.readFileSync(path.resolve(__dirname, '../../main/resources/templates/admin/bien-the/hien-thi.html'), 'utf8');
    const wizardUpdateStart = wizardTemplate.indexOf('function capNhatThongTinWizard()');
    const wizardUpdateEnd = wizardTemplate.indexOf('\n        function capNhatTomTatThuocTinhWizard', wizardUpdateStart);
    const wizardUpdate = wizardTemplate.slice(wizardUpdateStart, wizardUpdateEnd);
    assert.ok(wizardTemplate.includes('onchange="capNhatThongTinWizard()"'));
    assert.ok(wizardUpdate.includes('const selected = SkuAttributePicker.selected(group.querySelectorAll(\'input[data-sku-option]\'))'));
    assert.ok(wizardUpdate.includes('legacyColor.value = legacyId'));
    assert.ok(wizardUpdate.includes('tuDongGhepSku()'));
});

test('clicking the large-group disclosure updates content and accessible state', () => {
    const template = fs.readFileSync(path.resolve(__dirname, '../../main/resources/templates/admin/bien-the/hien-thi.html'), 'utf8');
    const stepStart = template.indexOf('id="skuWizardStep2"');
    const stepEnd = template.indexOf('id="skuWizardStep3"', stepStart);
    const stepTwo = template.slice(stepStart, stepEnd);
    const toggleClass = stepTwo.indexOf('class="sku-attribute-toggle"');
    const buttonStart = stepTwo.lastIndexOf('<button', toggleClass);
    const buttonEnd = stepTwo.indexOf('>', toggleClass);
    const toggleButton = stepTwo.slice(buttonStart, buttonEnd + 1);
    const pickerSource = fs.readFileSync(path.resolve(__dirname, '../../main/resources/static/js/sku-attribute-picker.js'), 'utf8');
    const listeners = new Map();
    const document = {
        addEventListener(type, listener) {
            const handlers = listeners.get(type) || [];
            handlers.push(listener);
            listeners.set(type, handlers);
        },
        click(target) {
            const event = { type: 'click', target };
            for (const listener of listeners.get('click') || []) listener(event);
        }
    };

    class Element {
        constructor(attributes = {}, textContent = '') {
            this.attributes = new Map(Object.entries(attributes));
            this.children = [];
            this.parentElement = null;
            this.textContent = textContent;
            this.dataset = new Proxy({}, {
                get: (_, name) => this.attributes.get(`data-${String(name).replace(/[A-Z]/g, letter => `-${letter.toLowerCase()}`)}`),
                set: (_, name, value) => {
                    this.attributes.set(`data-${String(name).replace(/[A-Z]/g, letter => `-${letter.toLowerCase()}`)}`, String(value));
                    return true;
                }
            });
            const classes = new Set((attributes.class || '').split(/\s+/).filter(Boolean));
            this.classList = {
                contains: name => classes.has(name),
                toggle(name, force) {
                    if (force) classes.add(name);
                    else classes.delete(name);
                }
            };
        }
        get hidden() { return this.attributes.has('hidden'); }
        set hidden(value) {
            if (value) this.attributes.set('hidden', '');
            else this.attributes.delete('hidden');
        }
        append(child) {
            child.parentElement = this;
            this.children.push(child);
            return child;
        }
        matches(selector) {
            if (selector.startsWith('.')) return (this.attributes.get('class') || '').split(/\s+/).includes(selector.slice(1));
            const attribute = selector.match(/^\[([^\]]+)\]$/)?.[1];
            return Boolean(attribute && this.attributes.has(attribute));
        }
        closest(selector) {
            for (let element = this; element; element = element.parentElement) {
                if (element.matches(selector)) return element;
            }
            return null;
        }
        querySelector(selector) {
            for (const child of this.children) {
                if (child.matches(selector)) return child;
                const nested = child.querySelector(selector);
                if (nested) return nested;
            }
            return null;
        }
        click() { document.click(this); }
        setAttribute(name, value) { this.attributes.set(name, String(value)); }
        getAttribute(name) { return this.attributes.get(name) ?? null; }
    }

    assert.ok(toggleButton, 'large option groups render a disclosure button');
    assert.match(toggleButton, /type="button"/);
    assert.doesNotMatch(toggleButton, /\bonclick=/);
    assert.ok(stepTwo.includes('th:hidden="${#lists.size(giaTriThuocTinhTaoSku[thuocTinh.id]) > 10}"'));

    const group = new Element({ class: 'sku-attribute-group', 'data-expanded': 'false' });
    const button = group.append(new Element({ 'data-attribute-toggle': '', 'aria-expanded': 'false' }));
    const label = button.append(new Element({ 'data-attribute-toggle-label': '' }, 'Mở danh sách giá trị'));
    const chevron = button.append(new Element({
        'data-attribute-toggle-chevron': '',
        class: 'fa-chevron-down'
    }));
    const content = group.append(new Element({ 'data-attribute-content': '', hidden: '' }));
    const choice = { checked: true, required: true, value: 'navy' };
    const sandbox = { document };
    vm.runInNewContext(pickerSource, sandbox, { filename: 'sku-attribute-picker.js' });
    assert.ok(sandbox.SkuAttributePicker, 'the production picker script initializes');

    chevron.click();
    assert.equal(content.hidden, false);
    assert.equal(content.getAttribute('hidden'), null);
    assert.equal(group.getAttribute('data-expanded'), 'true');
    assert.equal(button.getAttribute('aria-expanded'), 'true');
    assert.equal(label.textContent, 'Thu gọn danh sách');
    assert.equal(chevron.classList.contains('fa-chevron-up'), true);
    assert.equal(chevron.classList.contains('fa-chevron-down'), false);
    assert.equal(selected([choice]), choice);
    assert.equal(isRequiredSelectionMissing([choice]), false);

    button.click();
    assert.equal(content.hidden, true);
    assert.equal(content.getAttribute('hidden'), '');
    assert.equal(group.getAttribute('data-expanded'), 'false');
    assert.equal(button.getAttribute('aria-expanded'), 'false');
    assert.equal(label.textContent, 'Mở danh sách giá trị');
    assert.equal(chevron.classList.contains('fa-chevron-up'), false);
    assert.equal(chevron.classList.contains('fa-chevron-down'), true);
    assert.equal(selected([choice]), choice);
});

test('required attribute validation only fails until one of its required radio choices is selected', () => {
    const options = [{ required: true, checked: false }, { required: true, checked: false }];

    assert.equal(isRequiredSelectionMissing(options), true);
    options[1].checked = true;
    assert.equal(isRequiredSelectionMissing(options), false);
    assert.equal(isRequiredSelectionMissing([{ required: false, checked: false }]), false);
});

test('small groups stay directly visible while large groups start collapsed and expose search on expansion', () => {
    const template = fs.readFileSync(path.resolve(__dirname, '../../main/resources/templates/admin/bien-the/hien-thi.html'), 'utf8');
    const stepStart = template.indexOf('id="skuWizardStep2"');
    const stepEnd = template.indexOf('id="skuWizardStep3"', stepStart);
    const stepTwo = template.slice(stepStart, stepEnd);
    const styles = template.match(/<style>([\s\S]*?)<\/style>/)?.[1] || '';

    assert.ok(stepTwo.includes('data-large-options=${#lists.size(giaTriThuocTinhTaoSku[thuocTinh.id]) > 10}'));
    assert.ok(stepTwo.includes('th:if="${#lists.size(giaTriThuocTinhTaoSku[thuocTinh.id]) > 10}"'));
    assert.ok(stepTwo.includes('class="sku-attribute-picker-content" data-attribute-content'));
    assert.ok(stepTwo.includes('class="sku-attribute-toggle" data-attribute-toggle'));
    assert.ok(stepTwo.includes('aria-expanded="false"'));
    assert.ok(stepTwo.includes("aria-controls=${'skuWizardPicker-' + thuocTinh.maThuocTinh}"));
    assert.ok(stepTwo.includes('data-expanded="false"'));
    assert.ok(stepTwo.includes('th:hidden="${#lists.size(giaTriThuocTinhTaoSku[thuocTinh.id]) > 10}"'));
    assert.ok(stepTwo.includes('data-clear-on-repeat'));
    assert.ok(stepTwo.includes('fa-check sku-attribute-choice-check'));
    assert.ok(stepTwo.includes('fa-xmark sku-attribute-choice-clear'));
    assert.ok(styles.includes('.sku-attribute-picker-content[hidden] { display: none !important; }'));
    assert.ok(stepTwo.includes('data-attribute-search=true'));
    assert.ok(stepTwo.includes('data-attribute-selected-label'));
    assert.ok(stepTwo.includes("th:name=\"${'giaTriThuocTinhOptionIds[' + thuocTinh.maThuocTinh + ']'}\""));
    assert.ok(stepTwo.includes('th:required="${thuocTinh.maThuocTinh == \'mauSac\' or thuocTinh.maThuocTinh == \'kichThuoc\'}"'));
    assert.ok(template.includes('sku-attribute-picker.js(v=2)'));
    assert.ok(stepTwo.includes('data-legacy-id=${catalogOption.legacyLookupId}'));
    assert.equal(stepTwo.includes('<select'), false);
});

test('required-group validation expands the missing group before focusing its search or option', () => {
    const template = fs.readFileSync(path.resolve(__dirname, '../../main/resources/templates/admin/bien-the/hien-thi.html'), 'utf8');
    const script = template.match(/<script th:inline="javascript">([\s\S]*?)<\/script>/)?.[1] || '';
    const start = script.indexOf('function validateWizardPanel(panel)');
    const end = script.indexOf('\n        function dongBoLuaChonSanPhamWizard()', start);
    const validation = script.slice(start, end);
    const expand = validation.indexOf('setNhomThuocTinhWizardExpanded(requiredAttribute, true)');
    const focus = validation.indexOf('(search || visibleOption || requiredAttribute)?.focus()');

    assert.ok(validation.includes('SkuAttributePicker.isRequiredSelectionMissing'));
    assert.ok(expand >= 0 && focus > expand);
});

test('valid color hex values can render swatches while invalid values cannot', () => {
    assert.equal(isValidHex('#abc'), true);
    assert.equal(isValidHex('#12ab'), true);
    assert.equal(isValidHex('#123456'), true);
    assert.equal(isValidHex('#12345678'), true);
    assert.equal(isValidHex('red'), false);
    assert.equal(isValidHex('#12'), false);
});
