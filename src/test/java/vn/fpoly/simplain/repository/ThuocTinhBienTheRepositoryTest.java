package vn.fpoly.simplain.repository;

import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Query;

import java.lang.reflect.Method;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ThuocTinhBienTheRepositoryTest {

    @Test
    void productCountQueryRequiresTwoDistinctNonBlankDefinitionsAndCountsDistinctProducts() throws Exception {
        Method method = ThuocTinhBienTheRepository.class.getMethod(
                "countDistinctProductsUsingAttributeWithAtLeastTwoDefinitions");
        Query query = method.getAnnotation(Query.class);
        String sql = query.value().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");

        assertTrue(query.nativeQuery());
        assertTrue(sql.contains("having count(distinct attr.ma_thuoc_tinh_id) >= 2"));
        assertTrue(sql.contains("count_big(distinct used_sku.ma_san_pham_id)"));
        assertTrue(sql.contains("ltrim(rtrim(attr.gia_tri)) <> n''"));
        assertTrue(sql.contains("ltrim(rtrim(used_attr.gia_tri)) <> n''"));
    }
}
