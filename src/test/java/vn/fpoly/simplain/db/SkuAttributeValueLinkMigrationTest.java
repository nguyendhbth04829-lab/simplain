package vn.fpoly.simplain.db;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class SkuAttributeValueLinkMigrationTest {

    private static final Path MIGRATION = Path.of(
            "src/main/resources/db/manual/migrate_sku_attribute_value_link.sql");

    @Test
    void migrationIsAdditiveIdempotentAndFailsClosedOnAmbiguousCatalogData() throws IOException {
        String sql = Files.readString(MIGRATION).toLowerCase();

        assertTrue(sql.contains("set xact_abort on"));
        assertTrue(sql.contains("begin transaction"));
        assertTrue(sql.contains("if xact_state() <> 0 rollback transaction"));
        assertTrue(sql.contains("from #optionseed s"));
        assertTrue(sql.contains("where not exists ("));
        assertTrue(sql.contains("set thuoc_tinh_bien_the_gia_tri_id = v.id"));
        assertTrue(sql.contains("where p.thuoc_tinh_bien_the_gia_tri_id is null"));
        assertTrue(sql.contains("duplicate canonical values already exist"));
        assertTrue(sql.contains("canonical key inconsistent with its display value"));
        assertTrue(sql.contains("not every legacy sku attribute snapshot links"));
        assertTrue(sql.contains("#snapshotbefore"));
        assertFalse(sql.contains("update dbo.thuoc_tinh_bien_the_gia_tri"));
        assertFalse(sql.contains("set p.gia_tri"));
        assertFalse(sql.contains("set p.ma_mau_hex"));
        assertFalse(sql.matches("(?s).*\\bdrop\\s+(table|column|constraint)\\b.*"));
    }
}
