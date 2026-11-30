package vn.fpoly.simplain.service;

import org.junit.jupiter.api.Test;
import vn.fpoly.simplain.entity.BienTheSanPham;
import vn.fpoly.simplain.entity.ThuocTinhBienThe;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class SkuAttributeFoundationTest {

    @Test
    void newAttributeKindsDefaultToGeneral() {
        assertEquals("GENERAL", new ThuocTinhBienThe().getLoaiThuocTinh());
    }

    @Test
    void imageFallbackUsesOnlyTheFixedColorIdAndLowestSkuId() {
        BienTheSanPham target = sku(100L, 7L, null);
        BienTheSanPham colorMatchHigherSkuId = sku(9L, 7L, "/sku-9.jpg");
        BienTheSanPham colorMatchLowerSkuId = sku(3L, 7L, "/sku-3.jpg");
        BienTheSanPham sameSizeDifferentColor = sku(2L, 8L, "/sku-2.jpg");

        assertEquals("/sku-3.jpg", SanPhamService.chonAnhTheoMauSac(
                target,
                List.of(colorMatchHigherSkuId, sameSizeDifferentColor, colorMatchLowerSkuId),
                Map.of(9L, "/sku-9.jpg", 3L, "/sku-3.jpg", 2L, "/sku-2.jpg")));
    }

    @Test
    void manualBackfillIsIdempotentAndChecksRowsBeforeCommit() throws Exception {
        String sql = Files.readString(Path.of(
                "src/main/resources/db/manual/migrate_sku_attribute_metadata.sql"));
        assertTrue(sql.contains("NOT EXISTS"));
        assertEquals(2, sql.split("AND NOT EXISTS", -1).length - 1);
        assertTrue(sql.contains("Backfill check failed"));
        assertTrue(sql.contains("NULLIF(LTRIM(RTRIM(ma_mau_hex)), '') IS NOT NULL"));
        assertTrue(sql.contains("COMMIT TRANSACTION"));
        assertFalse(sql.toUpperCase().contains("DROP COLUMN"));
    }

    private static BienTheSanPham sku(Long id, Long colorId, String image) {
        return BienTheSanPham.builder()
                .id(id)
                .maMauSacId(colorId)
                .anhDaiDienUrl(image)
                .build();
    }
}
