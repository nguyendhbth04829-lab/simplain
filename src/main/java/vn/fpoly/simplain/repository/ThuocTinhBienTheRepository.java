package vn.fpoly.simplain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import vn.fpoly.simplain.entity.ThuocTinhBienThe;

import java.util.List;
import java.util.Optional;

public interface ThuocTinhBienTheRepository extends JpaRepository<ThuocTinhBienThe, Long> {
    interface AttributeProductCount {
        Long getAttributeId();
        Long getProductCount();
    }

    List<ThuocTinhBienThe> findByKichHoatTrueOrderByThuTuAscIdAsc();

    Optional<ThuocTinhBienThe> findByMaThuocTinhIgnoreCase(String maThuocTinh);

    boolean existsByMaThuocTinhIgnoreCase(String maThuocTinh);

    boolean existsByMaThuocTinhIgnoreCaseAndIdNot(String maThuocTinh, Long id);

    @Query(value = """
            WITH products_with_multiple_attribute_values AS (
                SELECT sku.ma_san_pham_id
                FROM bien_the_san_pham sku
                JOIN bien_the_san_pham_thuoc_tinh attr
                    ON attr.ma_bien_the_id = sku.id
                WHERE LTRIM(RTRIM(attr.gia_tri)) <> N''
                GROUP BY sku.ma_san_pham_id
                HAVING COUNT(DISTINCT attr.ma_thuoc_tinh_id) >= 2
            )
            SELECT used_attr.ma_thuoc_tinh_id AS attributeId,
                   COUNT_BIG(DISTINCT used_sku.ma_san_pham_id) AS productCount
            FROM products_with_multiple_attribute_values qualifying_product
            JOIN bien_the_san_pham used_sku
                ON used_sku.ma_san_pham_id = qualifying_product.ma_san_pham_id
            JOIN bien_the_san_pham_thuoc_tinh used_attr
                ON used_attr.ma_bien_the_id = used_sku.id
            WHERE LTRIM(RTRIM(used_attr.gia_tri)) <> N''
            GROUP BY used_attr.ma_thuoc_tinh_id
            """, nativeQuery = true)
    List<AttributeProductCount> countDistinctProductsUsingAttributeWithAtLeastTwoDefinitions();
}
