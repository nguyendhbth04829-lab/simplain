(function (root) {
    'use strict';

    function buildTreeState(nodes, { filterActive = false, showOthers = false } = {}) {
        const byId = new Map(nodes.map(node => [String(node.id), node]));
        const matches = new Set(filterActive
            ? nodes.filter(node => node.match).map(node => String(node.id))
            : []);
        const ancestors = new Set();

        for (const id of matches) {
            const visited = new Set([id]);
            let parentId = byId.get(id)?.parentId;
            while (parentId != null && byId.has(String(parentId)) && !visited.has(String(parentId))) {
                parentId = String(parentId);
                visited.add(parentId);
                ancestors.add(parentId);
                parentId = byId.get(parentId)?.parentId;
            }
        }

        const visible = new Set();
        if (!filterActive || showOthers) {
            nodes.forEach(node => visible.add(String(node.id)));
        } else {
            matches.forEach(id => visible.add(id));
            ancestors.forEach(id => visible.add(id));
        }
        return { visible, highlighted: matches, expanded: ancestors };
    }

    function getTree(root) {
        if (!root) return null;
        if (root.id === 'categoryTree') return root;
        return root.getElementById?.('categoryTree')
            || root.querySelector?.('#categoryTree')
            || null;
    }

    function getById(root, id) {
        const tree = getTree(root);
        return root.getElementById?.(id)
            || tree?.querySelector?.(`[id="${id}"]`)
            || null;
    }

    function setBranchExpanded(id, expanded, doc = root.document) {
        const tree = getTree(doc);
        const container = getById(tree || doc, `children-${id}`);
        const toggle = getById(tree || doc, `tree-toggle-${id}`);
        const chevron = getById(tree || doc, `chevron-${id}`);
        if (!container) return;

        container.hidden = !expanded;
        container.classList.toggle('hidden', !expanded);
        if (expanded) container.removeAttribute('hidden');
        else container.setAttribute('hidden', '');

        if (chevron) chevron.classList.toggle('rotate-chevron', expanded);
        if (toggle) {
            toggle.setAttribute('aria-expanded', String(expanded));
            toggle.setAttribute('aria-label',
                `${expanded ? 'Thu gọn' : 'Mở'} danh mục con của ${toggle.dataset.categoryName || ''}`);
        }
    }

    function toggle(id, doc = root.document) {
        const button = getById(doc, `tree-toggle-${id}`);
        if (button) setBranchExpanded(id, button.getAttribute('aria-expanded') !== 'true', doc);
    }

    function setAllBranches(expanded, doc = root.document) {
        const tree = getTree(doc);
        if (!tree) return;
        tree.querySelectorAll('[data-tree-toggle]').forEach(button => {
            setBranchExpanded(button.dataset.nodeId, expanded, tree);
        });
    }

    function initialize(doc = root.document) {
        const tree = getTree(doc);
        if (!tree) return null;
        const nodes = Array.from(tree.querySelectorAll('[data-category-node-id]')).map(element => ({
            id: element.dataset.categoryNodeId,
            parentId: element.dataset.categoryParentId || null,
            match: element.dataset.categoryFilterMatch === 'true',
            element
        }));
        const state = buildTreeState(nodes, {
            filterActive: tree.dataset.filterActive === 'true',
            showOthers: tree.dataset.showOthers === 'true'
        });

        nodes.forEach(node => {
            const id = String(node.id);
            const visible = state.visible.has(id);
            node.element.classList.toggle('hidden', !visible);
            node.element.setAttribute('aria-hidden', String(!visible));
            const card = node.element.querySelector('.category-tree-card');
            if (card) card.classList.toggle('category-tree-match', state.highlighted.has(id));
            if (node.element.querySelector('[data-tree-toggle]')) {
                setBranchExpanded(id, state.expanded.has(id), tree);
            }
        });
        return state;
    }

    const api = { buildTreeState, initialize, setBranchExpanded, toggle, setAllBranches };
    root.CategoryTree = api;
    root.initializeCategoryTree = initialize;
    root.toggleCayDanhMuc = id => toggle(id);
    root.moRongTatCa = () => setAllBranches(true);
    root.thuGonTatCa = () => setAllBranches(false);

    if (root.document) {
        if (root.document.readyState === 'loading') {
            root.document.addEventListener('DOMContentLoaded', () => initialize());
        } else {
            initialize();
        }
    }
    if (typeof module !== 'undefined' && module.exports) module.exports = api;
})(typeof globalThis !== 'undefined' ? globalThis : this);
