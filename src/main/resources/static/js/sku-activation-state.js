(function (root) {
    'use strict';

    function wizardState(stock, selected, manuallyChosen) {
        const available = Number(stock) > 0;
        return {
            checked: available && (manuallyChosen ? Boolean(selected) : true),
            disabled: !available
        };
    }

    function editState(stock, selected) {
        const available = Number(stock) > 0;
        return { checked: available && Boolean(selected), disabled: !available };
    }

    const api = { wizardState, editState };
    root.SkuActivationState = api;
    if (typeof module !== 'undefined' && module.exports) module.exports = api;
})(typeof globalThis !== 'undefined' ? globalThis : this);
