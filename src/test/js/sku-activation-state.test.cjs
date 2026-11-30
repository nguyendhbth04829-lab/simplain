const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const SkuActivationState = require('../../main/resources/static/js/sku-activation-state.js');

const resources = path.resolve(__dirname, '../../main/resources');

test('create wizard defaults active only until the user makes a choice and always pauses at zero', () => {
    assert.deepEqual(SkuActivationState.wizardState(0, true, false), { checked: false, disabled: true });
    assert.deepEqual(SkuActivationState.wizardState(4, false, false), { checked: true, disabled: false });
    assert.deepEqual(SkuActivationState.wizardState(4, false, true), { checked: false, disabled: false });
    assert.deepEqual(SkuActivationState.wizardState(0, true, true), { checked: false, disabled: true });
    assert.deepEqual(SkuActivationState.wizardState(4, false, true), { checked: false, disabled: false });
});

test('edit activation preserves the persisted choice, forces off at zero, and re-enables without reactivating', () => {
    assert.deepEqual(SkuActivationState.editState(8, true), { checked: true, disabled: false });
    assert.deepEqual(SkuActivationState.editState(8, false), { checked: false, disabled: false });
    assert.deepEqual(SkuActivationState.editState(0, true), { checked: false, disabled: true });
    assert.deepEqual(SkuActivationState.editState(8, false), { checked: false, disabled: false });
});

test('create and edit SKU templates wire their stock and activation controls to the shared state rules', () => {
    const createTemplate = fs.readFileSync(path.join(resources, 'templates/admin/bien-the/hien-thi.html'), 'utf8');
    const editTemplate = fs.readFileSync(path.join(resources, 'templates/admin/bien-the/view.html'), 'utf8');
    const repository = fs.readFileSync(path.join(resources, '../java/vn/fpoly/simplain/repository/BienTheSanPhamRepository.java'), 'utf8');

    assert.ok(createTemplate.includes('sku-activation-state.js(v=1)'));
    assert.match(createTemplate, /oninput="capNhatTrangThaiKichHoat\(\)"/);
    assert.match(createTemplate, /onchange="capNhatTrangThaiKichHoat\(true\)"/);
    assert.match(createTemplate, /SkuActivationState\.wizardState\(stock, preview\.checked, wizardActivationManuallyChosen\)/);
    assert.ok(editTemplate.includes('sku-activation-state.js(v=1)'));
    assert.match(editTemplate, /oninput="capNhatTrangThaiKichHoatEdit\(\)"/);
    assert.match(editTemplate, /SkuActivationState\.editState\(skuEditStockInput\.value, skuEditActivationInput\.checked\)/);
    assert.match(repository, /bt\.kichHoat = CASE WHEN bt\.soLuong = :soLuongTru THEN false ELSE bt\.kichHoat END/);
});
