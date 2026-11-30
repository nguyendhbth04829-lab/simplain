package vn.fpoly.simplain.dto;

import vn.fpoly.simplain.entity.ThuocTinhBienTheGiaTri;

public final class SkuCatalogOptionView {
    private final ThuocTinhBienTheGiaTri option;
    private final Long legacyLookupId;

    public SkuCatalogOptionView(ThuocTinhBienTheGiaTri option, Long legacyLookupId) {
        this.option = option;
        this.legacyLookupId = legacyLookupId;
    }

    public ThuocTinhBienTheGiaTri getOption() {
        return option;
    }

    public Long getLegacyLookupId() {
        return legacyLookupId;
    }
}
