package vn.fpoly.simplain.db;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class SkuIdentityMigrationTest {

    @Test
    void migrationBackfillsAndChecksDuplicatesBeforeAddingFilteredUniqueIndex() throws IOException {
        String sql = Files.readString(Path.of(
                "src/main/resources/db/manual/migrate_sku_identity_key.sql")).toLowerCase();

        assertTrue(sql.contains("add sku_identity_key varchar(64) null"));
        assertTrue(sql.contains("hashbytes('sha2_256'"));
        assertTrue(sql.contains("order by definition.id"));
        assertTrue(sql.contains("having count_big(*) > 1"));
        assertTrue(sql.contains("create unique index ux_bien_the_san_pham_sku_identity_key"));
        assertTrue(sql.contains("where sku_identity_key is not null"));
        assertTrue(sql.contains("if xact_state() <> 0 rollback transaction"));
        assertFalse(sql.matches("(?s).*\\bdrop\\s+(table|column|constraint)\\b.*"));
    }
}
