package vn.fpoly.simplain.repository;

import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Query;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

class BienTheSanPhamRepositoryTest {

    @Test
    void skuUsageQueryCountsDistinctSkusThroughTheAttributeValueForeignKey() throws Exception {
        Method method = BienTheSanPhamRepository.class.getMethod("countSkuUsageByValueIds", List.class);
        Query query = method.getAnnotation(Query.class);
        String sql = query.value().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");

        assertTrue(query.nativeQuery());
        assertTrue(sql.contains("count_big(distinct sku_attr.ma_bien_the_id)"));
        assertTrue(sql.contains("left join bien_the_san_pham_thuoc_tinh sku_attr"));
        assertTrue(sql.contains("sku_attr.thuoc_tinh_bien_the_gia_tri_id = value.id"));
        assertTrue(sql.contains("where value.id in (:valueids)"));
        assertTrue(sql.contains("group by value.id"));
    }
}
