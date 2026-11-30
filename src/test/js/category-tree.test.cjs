const test = require('node:test');
const assert = require('node:assert/strict');
const CategoryTree = require('../../main/resources/static/js/category-tree.js');

const hierarchy = [
    { id: '1', parentId: null, match: false },
    { id: '2', parentId: '1', match: false },
    { id: '3', parentId: '2', match: true },
    { id: '4', parentId: '3', match: false },
    { id: '5', parentId: null, match: false },
    { id: '6', parentId: '5', match: false }
];

test('filtered trees keep exact matches and ancestor context; show-others stays collapsed off-match', () => {
    const focused = CategoryTree.buildTreeState(hierarchy, { filterActive: true });
    assert.deepEqual([...focused.visible].sort(), ['1', '2', '3']);
    assert.deepEqual([...focused.highlighted], ['3']);
    assert.deepEqual([...focused.expanded].sort(), ['1', '2']);

    const showOthers = CategoryTree.buildTreeState(hierarchy, { filterActive: true, showOthers: true });
    assert.deepEqual([...showOthers.visible].sort(), ['1', '2', '3', '4', '5', '6']);
    assert.deepEqual([...showOthers.highlighted], ['3']);
    assert.deepEqual([...showOthers.expanded].sort(), ['1', '2'],
        'the match node and unrelated branches are not opened by default');

    const noFilters = CategoryTree.buildTreeState(hierarchy, { showOthers: true });
    assert.deepEqual([...noFilters.highlighted], []);
    assert.deepEqual([...noFilters.expanded], []);
    assert.equal(CategoryTree.buildTreeState(hierarchy).expanded.size, 0,
        'ordinary unfiltered tree starts collapsed');
});

function classList(initial = []) {
    const values = new Set(initial);
    return {
        add: (...names) => names.forEach(name => values.add(name)),
        remove: (...names) => names.forEach(name => values.delete(name)),
        contains: name => values.has(name),
        toggle(name, force) {
            const add = force === undefined ? !values.has(name) : force;
            if (add) values.add(name);
            else values.delete(name);
            return add;
        }
    };
}

function fakeElement(id, dataset = {}, classes = []) {
    const attributes = new Map();
    const selectors = new Map();
    return {
        id,
        dataset,
        hidden: false,
        classList: classList(classes),
        setAttribute(name, value) {
            attributes.set(name, String(value));
            if (name === 'hidden') this.hidden = true;
        },
        removeAttribute(name) {
            attributes.delete(name);
            if (name === 'hidden') this.hidden = false;
        },
        getAttribute: name => attributes.get(name) ?? null,
        querySelector: selector => selectors.get(selector) || null,
        querySelectorAll: selector => selector === '[data-tree-toggle]' && selectors.get(selector)
            ? [selectors.get(selector)] : [],
        addSelector(selector, element) { selectors.set(selector, element); }
    };
}

function treeFixture() {
    const elements = new Map();
    const tree = fakeElement('categoryTree', { filterActive: 'true', showOthers: 'true' });
    const wrappers = [];
    const toggles = [];
    tree.querySelectorAll = selector => selector === '[data-category-node-id]' ? wrappers
        : selector === '[data-tree-toggle]' ? toggles : [];
    tree.getElementById = id => elements.get(id) || null;
    tree.querySelector = selector => {
        const id = /^\[id="([^"]+)"\]$/.exec(selector)?.[1];
        return id ? elements.get(id) || null : null;
    };

    function addNode(id, parentId, match, hasChildren = false) {
        const wrapper = fakeElement(`node-${id}`, {
            categoryNodeId: String(id),
            categoryParentId: parentId == null ? '' : String(parentId),
            categoryFilterMatch: String(match)
        });
        const card = fakeElement(`card-${id}`);
        wrapper.addSelector('.category-tree-card', card);
        wrappers.push(wrapper);
        elements.set(wrapper.id, wrapper);
        if (hasChildren) {
            const toggle = fakeElement(`tree-toggle-${id}`, { nodeId: String(id), categoryName: `Node ${id}` });
            toggle.setAttribute('aria-expanded', 'false');
            const container = fakeElement(`children-${id}`, {}, ['hidden']);
            container.hidden = true;
            container.setAttribute('hidden', '');
            const chevron = fakeElement(`chevron-${id}`);
            wrapper.addSelector('[data-tree-toggle]', toggle);
            toggles.push(toggle);
            elements.set(toggle.id, toggle);
            elements.set(container.id, container);
            elements.set(chevron.id, chevron);
        }
        return wrapper;
    }

    addNode(1, null, false, true);
    addNode(2, 1, true, true);
    addNode(3, 2, false);
    addNode(10, null, false, true);
    addNode(11, 10, false);
    const doc = {
        getElementById: id => id === 'categoryTree' ? tree : elements.get(id) || null,
        querySelector: selector => selector === '#categoryTree' ? tree : null
    };
    return { doc, tree, elements, wrappers, toggles };
}

test('tree initialization and manual controls keep hidden, class, chevron, and ARIA state synchronized', () => {
    const { doc, elements, wrappers } = treeFixture();
    const state = CategoryTree.initialize(doc);
    assert.deepEqual([...state.expanded].sort(), ['1']);
    assert.equal(elements.get('children-1').hidden, false);
    assert.equal(elements.get('children-1').classList.contains('hidden'), false);
    assert.equal(elements.get('children-1').getAttribute('hidden'), null);
    assert.equal(elements.get('tree-toggle-1').getAttribute('aria-expanded'), 'true');
    assert.equal(elements.get('tree-toggle-1').getAttribute('aria-label'), 'Thu gọn danh mục con của Node 1');
    assert.equal(elements.get('chevron-1').classList.contains('rotate-chevron'), true);
    assert.equal(elements.get('children-2').hidden, true, 'the matching category itself stays collapsed');
    assert.equal(elements.get('tree-toggle-2').getAttribute('aria-expanded'), 'false');
    assert.equal(wrappers[1].querySelector('.category-tree-card').classList.contains('category-tree-match'), true);
    assert.equal(wrappers[0].querySelector('.category-tree-card').classList.contains('category-tree-match'), false);

    CategoryTree.toggle('1', doc);
    assert.equal(elements.get('children-1').hidden, true);
    assert.equal(elements.get('children-1').classList.contains('hidden'), true);
    assert.equal(elements.get('children-1').getAttribute('hidden'), '');
    assert.equal(elements.get('tree-toggle-1').getAttribute('aria-expanded'), 'false');
    assert.equal(elements.get('tree-toggle-1').getAttribute('aria-label'), 'Mở danh mục con của Node 1');
    assert.equal(elements.get('chevron-1').classList.contains('rotate-chevron'), false);

    CategoryTree.toggle('1', doc);
    assert.equal(elements.get('children-1').hidden, false, 'manual expand opens the branch again');
    assert.equal(elements.get('children-1').classList.contains('hidden'), false);
    assert.equal(elements.get('tree-toggle-1').getAttribute('aria-expanded'), 'true');
    assert.equal(elements.get('chevron-1').classList.contains('rotate-chevron'), true);

    CategoryTree.setAllBranches(true, doc);
    for (const id of ['1', '2', '10']) {
        assert.equal(elements.get(`children-${id}`).hidden, false);
        assert.equal(elements.get(`tree-toggle-${id}`).getAttribute('aria-expanded'), 'true');
    }
    CategoryTree.setAllBranches(false, doc);
    for (const id of ['1', '2', '10']) {
        assert.equal(elements.get(`children-${id}`).hidden, true);
        assert.equal(elements.get(`children-${id}`).classList.contains('hidden'), true);
        assert.equal(elements.get(`tree-toggle-${id}`).getAttribute('aria-expanded'), 'false');
    }
});
