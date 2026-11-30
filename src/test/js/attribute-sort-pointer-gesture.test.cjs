const assert = require("node:assert/strict");
const fs = require("node:fs");
const path = require("node:path");
const test = require("node:test");
const vm = require("node:vm");

const templatePath = path.join(
    __dirname,
    "../../main/resources/templates/admin/thuoc-tinh-bien-the/index.html"
);
const template = fs.readFileSync(templatePath, "utf8");
const start = template.indexOf("        const finishPointerGesture =");
const end = template.indexOf('        list.addEventListener("lostpointercapture"', start);
assert.notEqual(start, -1);
assert.notEqual(end, -1);
const handlers = `let pointerGesture = null;\n${template.slice(start, end)}`;
const ACTION_SELECTOR = "button,input,select,textarea,form,a:not([data-values-link]),[role='button'],[role='link'],[tabindex]:not([tabindex='-1']),[contenteditable]:not([contenteditable='false'])";

function setup(ids = [1, 2], heights = ids.map(() => 40)) {
    const link = { href: "/admin/thuoc-tinh-bien-the?tab=values&thuocTinhId=1" };
    const rows = [];
    const listTop = 100;
    const makeRow = id => {
        const row = {
            dataset: { attributeId: String(id) },
            classList: { add() {}, remove() {} },
            querySelector: () => link,
            setPointerCapture() { throw new Error("Pointer capture must not follow a reordered row"); },
            offsetHeight: heights[rows.length],
            getBoundingClientRect: () => {
                const index = rows.indexOf(row);
                const top = listTop + rows.slice(0, index).reduce((height, item) => height + item.offsetHeight, 0);
                return { top, bottom: top + row.offsetHeight, height: row.offsetHeight };
            }
        };
        row.closest = selector => selector === "tr[data-attribute-id]" ? row : null;
        Object.defineProperty(row, "nextElementSibling", {
            get: () => rows[rows.indexOf(row) + 1] || null
        });
        rows.push(row);
        return row;
    };
    ids.forEach(makeRow);
    const row = rows[0];
    const otherRow = rows[1];
    const action = { closest: selector => selector === ACTION_SELECTOR ? action : null };
    row.contains = element => element === action;
    const list = {
        listeners: {},
        capturedPointerId: null,
        setPointerCapture(pointerId) { this.capturedPointerId = pointerId; },
        getBoundingClientRect: () => ({
            left: 0,
            right: 800,
            top: listTop,
            bottom: listTop + rows.reduce((height, item) => height + item.offsetHeight, 0)
        }),
        addEventListener(type, callback) { this.listeners[type] = callback; },
        dispatch(type, event) { this.listeners[type](event); },
        insertBefore(item, before) {
            rows.splice(rows.indexOf(item), 1);
            rows.splice(before ? rows.indexOf(before) : rows.length, 0, item);
        }
    };
    const location = { href: "" };
    const context = {
        list,
        rows: () => [...rows],
        window: { location },
        updateButtons() {},
        announcePosition() {}
    };
    vm.runInNewContext(handlers, context);

    const target = (kind, targetRow = row) => ({
        closest(selector) {
            if (selector === "tr[data-attribute-id]") return targetRow;
            if (selector === 'a[data-values-link]') return kind === "link" ? link : null;
            if (selector === ACTION_SELECTOR) return kind === "action" ? action : null;
            return null;
        }
    });
    const pointer = (eventTarget, x = 10, y = listTop + row.offsetHeight / 2) => ({
        target: eventTarget,
        pointerType: "mouse",
        button: 0,
        isPrimary: true,
        pointerId: 7,
        clientX: x,
        clientY: y,
        preventDefault() {}
    });
    return {
        list, row, otherRow, rows, link, location, pointer, target
    };
}

test("stationary release on row whitespace opens that row's values page", () => {
    const h = setup();
    h.list.dispatch("pointerdown", h.pointer(h.target("cell")));
    h.list.dispatch("pointerup", h.pointer(h.target("cell")));
    assert.equal(h.location.href, h.link.href);
});

test("values link remains a permitted stationary pointer navigation target", () => {
    const h = setup();
    h.list.dispatch("pointerdown", h.pointer(h.target("link")));
    h.list.dispatch("pointerup", h.pointer(h.target("link")));
    assert.equal(h.location.href, h.link.href);
});

test("captures the active pointer on the stationary list instead of the dragged row", () => {
    const h = setup();
    h.list.dispatch("pointerdown", h.pointer(h.target("cell")));
    assert.equal(h.list.capturedPointerId, 7);
});

test("moving within a row does not navigate; crossing rows reorders without navigation", () => {
    const sameRow = setup();
    sameRow.list.dispatch("pointerdown", sameRow.pointer(sameRow.target("cell")));
    sameRow.list.dispatch("pointermove", sameRow.pointer(sameRow.target("cell"), 20, 122));
    sameRow.list.dispatch("pointerup", sameRow.pointer(sameRow.target("cell"), 20, 122));
    assert.deepEqual(sameRow.rows, [sameRow.row, sameRow.otherRow]);
    assert.equal(sameRow.location.href, "");

    const acrossRows = setup();
    acrossRows.list.dispatch("pointerdown", acrossRows.pointer(acrossRows.target("cell")));
    acrossRows.list.dispatch("pointermove", acrossRows.pointer(acrossRows.target("cell"), 10, 170));
    acrossRows.list.dispatch("pointerup", acrossRows.pointer(acrossRows.target("cell"), 10, 170));
    assert.deepEqual(acrossRows.rows, [acrossRows.otherRow, acrossRows.row]);
    assert.equal(acrossRows.location.href, "");
});

test("one pointer move can jump multiple variable-height rows in either direction", () => {
    const down = setup([1, 2, 3, 4], [30, 60, 40, 80]);
    const firstRow = down.rows[0];
    down.list.dispatch("pointerdown", down.pointer(down.target("cell", firstRow), 10, 115));
    down.list.dispatch("pointermove", down.pointer(down.target("cell", firstRow), 10, 300));
    down.list.dispatch("pointerup", down.pointer(down.target("cell", firstRow), 10, 300));
    assert.deepEqual(down.rows.map(row => row.dataset.attributeId), ["2", "3", "4", "1"]);
    assert.equal(down.location.href, "");

    const up = setup([1, 2, 3, 4], [30, 60, 40, 80]);
    const lastRow = up.rows[3];
    up.list.dispatch("pointerdown", up.pointer(up.target("cell", lastRow), 10, 270));
    up.list.dispatch("pointermove", up.pointer(up.target("cell", lastRow), 10, 101));
    up.list.dispatch("pointerup", up.pointer(up.target("cell", lastRow), 10, 101));
    assert.deepEqual(up.rows.map(row => row.dataset.attributeId), ["4", "1", "2", "3"]);
    assert.equal(up.location.href, "");
});

test("moving outside the list does not reorder or navigate", () => {
    const h = setup();
    h.list.dispatch("pointerdown", h.pointer(h.target("cell")));
    h.list.dispatch("pointermove", h.pointer(h.target("cell"), 10, 190));
    h.list.dispatch("pointerup", h.pointer(h.target("cell"), 10, 190));
    assert.deepEqual(h.rows, [h.row, h.otherRow]);
    assert.equal(h.location.href, "");
});

test("action elements do not start pointer gestures", () => {
    const h = setup();
    h.list.dispatch("pointerdown", h.pointer(h.target("action")));
    h.list.dispatch("pointerup", h.pointer(h.target("action")));
    assert.equal(h.location.href, "");
});
