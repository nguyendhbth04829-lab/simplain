package vn.fpoly.simplain.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import vn.fpoly.simplain.entity.BienTheSanPham;

import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;

/**
 * Kho dữ liệu cho thực thể Biến thể sản phẩm (SKU) [bien_the_san_pham] (US09).
 */
@Repository
public interface BienTheSanPhamRepository extends JpaRepository<BienTheSanPham, Long> {

    interface SkuUsageCount {
        Long getValueId();
        Long getSkuCount();
    }

    @Query(value = """
            SELECT value.id AS valueId, COUNT_BIG(DISTINCT sku_attr.ma_bien_the_id) AS skuCount
            FROM thuoc_tinh_bien_the_gia_tri value
            LEFT JOIN bien_the_san_pham_thuoc_tinh sku_attr
                ON sku_attr.thuoc_tinh_bien_the_gia_tri_id = value.id
            WHERE value.id IN (:valueIds)
            GROUP BY value.id
            """, nativeQuery = true)
    List<SkuUsageCount> countSkuUsageByValueIds(@Param("valueIds") List<Long> valueIds);

    /**
     * Filters by each selected catalog value in the database before paging; different values
     * therefore combine with AND and page totals remain accurate.
     */
    @Query(value = """
            SELECT bt FROM BienTheSanPham bt WHERE
              (:tuKhoa IS NULL OR :tuKhoa = '' OR
                LOWER(bt.maSku) LIKE LOWER(CONCAT('%', :tuKhoa, '%')) OR
                (bt.maVachBarcode IS NOT NULL AND LOWER(bt.maVachBarcode) LIKE LOWER(CONCAT('%', :tuKhoa, '%'))))
              AND (:maSanPhamId IS NULL OR bt.maSanPhamId = :maSanPhamId)
              AND (:kichHoat IS NULL OR bt.kichHoat = :kichHoat)
              AND (:soGiaTriThuocTinh = 0 OR (
                SELECT COUNT(DISTINCT skuAttribute.thuocTinhBienTheGiaTri.id)
                FROM BienTheSanPhamThuocTinh skuAttribute
                WHERE skuAttribute.bienThe.id = bt.id
                  AND skuAttribute.thuocTinhBienTheGiaTri.id IN :giaTriThuocTinhOptionIds
              ) = :soGiaTriThuocTinh)
            """,
            countQuery = """
            SELECT COUNT(bt) FROM BienTheSanPham bt WHERE
              (:tuKhoa IS NULL OR :tuKhoa = '' OR
                LOWER(bt.maSku) LIKE LOWER(CONCAT('%', :tuKhoa, '%')) OR
                (bt.maVachBarcode IS NOT NULL AND LOWER(bt.maVachBarcode) LIKE LOWER(CONCAT('%', :tuKhoa, '%'))))
              AND (:maSanPhamId IS NULL OR bt.maSanPhamId = :maSanPhamId)
              AND (:kichHoat IS NULL OR bt.kichHoat = :kichHoat)
              AND (:soGiaTriThuocTinh = 0 OR (
                SELECT COUNT(DISTINCT skuAttribute.thuocTinhBienTheGiaTri.id)
                FROM BienTheSanPhamThuocTinh skuAttribute
                WHERE skuAttribute.bienThe.id = bt.id
                  AND skuAttribute.thuocTinhBienTheGiaTri.id IN :giaTriThuocTinhOptionIds
              ) = :soGiaTriThuocTinh)
            """)
    Page<BienTheSanPham> timKiemPhanTrang(@Param("tuKhoa") String tuKhoa,
                                          @Param("maSanPhamId") Long maSanPhamId,
                                          @Param("giaTriThuocTinhOptionIds") List<Long> giaTriThuocTinhOptionIds,
                                          @Param("soGiaTriThuocTinh") int soGiaTriThuocTinh,
                                          @Param("kichHoat") Boolean kichHoat,
                                          Pageable pageable);

    /**
     * Lấy danh sách tất cả biến thể của một sản phẩm.
     */
    List<BienTheSanPham> findByMaSanPhamIdOrderByIdDesc(Long maSanPhamId);

    /**
     * Tìm biến thể theo mã SKU (không phân biệt hoa thường).
     */
    Optional<BienTheSanPham> findByMaSkuIgnoreCase(String maSku);

    Optional<BienTheSanPham> findBySkuIdentityKey(String skuIdentityKey);

    boolean existsBySkuIdentityKey(String skuIdentityKey);

    boolean existsBySkuIdentityKeyAndIdNot(String skuIdentityKey, Long id);

    /**
     * Khóa biến thể theo SKU trong suốt transaction nhập kho.
     * Khóa bi quan ngăn hai phiếu nhập đồng thời cùng đọc một mức tồn và ghi đè lẫn nhau.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT bt FROM BienTheSanPham bt WHERE LOWER(bt.maSku) = LOWER(:maSku)")
    Optional<BienTheSanPham> findByMaSkuIgnoreCaseForUpdate(@Param("maSku") String maSku);

    /**
     * Tìm biến thể theo mã vạch Barcode.
     */
    Optional<BienTheSanPham> findByMaVachBarcodeIgnoreCase(String maVachBarcode);

    /**
     * Kiểm tra mã SKU đã tồn tại hay chưa.
     */
    boolean existsByMaSkuIgnoreCase(String maSku);

    /**
     * Kiểm tra mã SKU đã tồn tại hay chưa (loại trừ chính ID đang cập nhật).
     */
    boolean existsByMaSkuIgnoreCaseAndIdNot(String maSku, Long id);

    /**
     * Kiểm tra mã vạch Barcode đã tồn tại hay chưa.
     */
    boolean existsByMaVachBarcodeIgnoreCase(String maVachBarcode);

    /**
     * Kiểm tra mã vạch Barcode đã tồn tại hay chưa (loại trừ chính ID đang cập nhật).
     */
    boolean existsByMaVachBarcodeIgnoreCaseAndIdNot(String maVachBarcode, Long id);

    /** Legacy lookup by fixed color/size columns; not used as the SKU identity check. */
    boolean existsByMaSanPhamIdAndMaMauSacIdAndMaKichThuocId(Long maSanPhamId, Long maMauSacId, Long maKichThuocId);

    List<BienTheSanPham> findByMaSanPhamIdAndMaMauSacIdAndMaKichThuocId(
            Long maSanPhamId, Long maMauSacId, Long maKichThuocId);

    /** Legacy fixed-column lookup, excluding one row; not used as the SKU identity check. */
    boolean existsByMaSanPhamIdAndMaMauSacIdAndMaKichThuocIdAndIdNot(
            Long maSanPhamId, Long maMauSacId, Long maKichThuocId, Long id);

    /**
     * Đếm số biến thể sắp hết hàng hoặc hết hàng (tồn kho <= ngưỡng).
     */
    long countBySoLuongLessThanEqual(Integer soLuong);

    /**
     * Trừ số lượng tồn kho nguyên tử (Atomic / Concurrency-safe) (US21 - Tiêu chí 2).
     * Chỉ trừ khi tồn kho hiện tại >= số lượng cần trừ, chống bán quá số lượng (Over-selling).
     *
     * @return 1 nếu trừ thành công, 0 nếu không đủ tồn kho hoặc không tìm thấy biến thể.
     */
    @org.springframework.data.jpa.repository.Modifying(clearAutomatically = true)
     @Query("UPDATE BienTheSanPham bt SET bt.soLuong = bt.soLuong - :soLuongTru, " +
            "bt.kichHoat = CASE WHEN bt.soLuong = :soLuongTru THEN false ELSE bt.kichHoat END " +
            "WHERE bt.id = :id AND bt.soLuong >= :soLuongTru")
    int truTonKhoAtomic(@Param("id") Long id, @Param("soLuongTru") Integer soLuongTru);

    /**
     * Hoàn lại số lượng tồn kho (khi đơn hàng bị hủy) (US21).
     */
    @org.springframework.data.jpa.repository.Modifying(clearAutomatically = true)
    @Query("UPDATE BienTheSanPham bt SET bt.soLuong = bt.soLuong + :soLuongHoan " +
           "WHERE bt.id = :id")
    int hoanTonKhoAtomic(@Param("id") Long id, @Param("soLuongHoan") Integer soLuongHoan);

    /**
     * Tính tổng số lượng tồn kho của toàn bộ các SKU trên hệ thống.
     */
    @Query("SELECT COALESCE(SUM(bt.soLuong), 0) FROM BienTheSanPham bt")
    long tinhTongTonKho();

    /**
     * Tìm kiếm nhanh biến thể sản phẩm cho màn hình bán hàng tại quầy (POS) theo SKU hoặc Barcode.
     */
    @Query("SELECT bt FROM BienTheSanPham bt WHERE " +
           "bt.kichHoat = true AND " +
           "(:tuKhoa IS NULL OR :tuKhoa = '' OR " +
           " LOWER(bt.maSku) LIKE LOWER(CONCAT('%', :tuKhoa, '%')) OR " +
           " (bt.maVachBarcode IS NOT NULL AND LOWER(bt.maVachBarcode) LIKE LOWER(CONCAT('%', :tuKhoa, '%')))) " +
           "ORDER BY bt.id DESC")
    List<BienTheSanPham> timKiemBienTheChoPos(@Param("tuKhoa") String tuKhoa, Pageable pageable);
}
