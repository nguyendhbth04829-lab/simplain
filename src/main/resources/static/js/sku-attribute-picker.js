(function (root) {
    'use strict';

    function filterOptions(options, query, getLabel) {
        const needle = String(query || '').trim().toLowerCase();
        let visibleCount = 0;

        Array.from(options).forEach(option => {
            const matches = String(getLabel(option) || '').toLowerCase().includes(needle);
            option.hidden = !matches;
            if (matches) visibleCount++;
        });

        return visibleCount;
    }

    function selected(options) {
        return Array.from(options).find(option => option.checked) || null;
    }

    function setExpanded(group, button, expanded) {
        const isExpanded = Boolean(expanded);
        group.dataset.expanded = String(isExpanded);
        button.setAttribute('aria-expanded', String(isExpanded));
        const content = group.querySelector('[data-attribute-content]');
        if (content) content.hidden = !isExpanded;
        const label = button.querySelector('[data-attribute-toggle-label]');
        if (label) label.textContent = isExpanded ? 'Thu gọn danh sách' : 'Mở danh sách giá trị';
        const chevron = button.querySelector('[data-attribute-toggle-chevron]');
        if (chevron) {
            chevron.classList.toggle('fa-chevron-up', isExpanded);
            chevron.classList.toggle('fa-chevron-down', !isExpanded);
        }
        return isExpanded;
    }

    function toggleGroup(button) {
        const group = button?.closest('.sku-attribute-group');
        if (!group) return false;
        return setExpanded(group, button, button.getAttribute('aria-expanded') !== 'true');
    }

    const radioCheckedBeforeActivation = new WeakMap();

    function clearableRadio(target) {
        if (target?.matches?.('input[type="radio"][data-clear-on-repeat]')) return target;
        return target?.closest?.('.sku-attribute-choice')
            ?.querySelector?.('input[type="radio"][data-clear-on-repeat]') || null;
    }

    function rememberRadioCheckedState(event) {
        if (event.type === 'keydown' && event.key !== ' ' && event.code !== 'Space') return;
        const input = clearableRadio(event.target);
        if (input && !input.disabled) {
            radioCheckedBeforeActivation.set(input, { checked: input.checked });
        }
    }

    function expireRadioCheckedState(event) {
        if (event.type === 'keyup' && event.key !== ' ' && event.code !== 'Space') return;
        const input = clearableRadio(event.target);
        const state = input && radioCheckedBeforeActivation.get(input);
        if (state) {
            root.setTimeout(() => {
                if (radioCheckedBeforeActivation.get(input) === state) {
                    radioCheckedBeforeActivation.delete(input);
                }
            }, 0);
        }
    }

    function forgetRadioCheckedState(event) {
        const input = clearableRadio(event.target);
        if (input) radioCheckedBeforeActivation.delete(input);
    }

    function clearSelectedRadioOnClick(event) {
        const input = clearableRadio(event.target);
        if (!input || input.disabled || !input.checked) return false;

        const activationState = radioCheckedBeforeActivation.get(input);
        radioCheckedBeforeActivation.delete(input);
        const wasChecked = activationState
            ? activationState.checked
            : event.target !== input && input.checked;
        if (!wasChecked) return false;

        event.preventDefault();
        // Canceled radio activation restores checked before this task clears it.
        root.setTimeout(() => {
            if (!input.checked) return;
            input.checked = false;
            if (typeof root.Event === 'function') {
                input.dispatchEvent(new root.Event('input', { bubbles: true }));
                input.dispatchEvent(new root.Event('change', { bubbles: true }));
            }
        }, 0);
        return true;
    }

    if (root.document) {
        root.document.addEventListener('pointerdown', rememberRadioCheckedState, true);
        root.document.addEventListener('pointerup', expireRadioCheckedState, true);
        root.document.addEventListener('pointercancel', forgetRadioCheckedState, true);
        root.document.addEventListener('keydown', rememberRadioCheckedState, true);
        root.document.addEventListener('keyup', expireRadioCheckedState, true);
        root.document.addEventListener('click', clearSelectedRadioOnClick, true);
        root.document.addEventListener('click', event => {
            const button = event.target?.closest?.('[data-attribute-toggle]');
            if (button) toggleGroup(button);
        });
    }

    function isRequiredSelectionMissing(options) {
        const choices = Array.from(options);
        return choices.some(option => option.required) && !selected(choices);
    }

    function isValidHex(value) {
        return /^#(?:[0-9a-f]{3}|[0-9a-f]{4}|[0-9a-f]{6}|[0-9a-f]{8})$/i.test(String(value || '').trim());
    }

    const api = {
        filterOptions,
        selected,
        setExpanded,
        toggleGroup,
        clearSelectedRadioOnClick,
        isRequiredSelectionMissing,
        isValidHex
    };
    root.SkuAttributePicker = api;

    if (typeof module !== 'undefined' && module.exports) module.exports = api;
})(typeof globalThis !== 'undefined' ? globalThis : this);
