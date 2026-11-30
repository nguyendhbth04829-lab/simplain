package vn.fpoly.simplain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import vn.fpoly.simplain.entity.ThuocTinhBienTheGiaTri;

import java.util.List;
import java.util.Optional;

public interface ThuocTinhBienTheGiaTriRepository extends JpaRepository<ThuocTinhBienTheGiaTri, Long> {

    @Query(value = """
            SELECT v FROM ThuocTinhBienTheGiaTri v
            WHERE v.thuocTinhBienThe.id = :attributeId
              AND (:active IS NULL OR v.kichHoat = :active)
              AND (:query = '' OR v.giaTriChuan LIKE CONCAT('%', :query, '%'))
            ORDER BY v.thuTu ASC, v.id ASC
            """,
            countQuery = """
            SELECT COUNT(v) FROM ThuocTinhBienTheGiaTri v
            WHERE v.thuocTinhBienThe.id = :attributeId
              AND (:active IS NULL OR v.kichHoat = :active)
              AND (:query = '' OR v.giaTriChuan LIKE CONCAT('%', :query, '%'))
            """)
    Page<ThuocTinhBienTheGiaTri> timKiemPhanTrang(@Param("attributeId") Long attributeId,
                                                  @Param("active") Boolean active,
                                                  @Param("query") String query,
                                                  Pageable pageable);

    List<ThuocTinhBienTheGiaTri> findByThuocTinhBienThe_IdOrderByThuTuAscIdAsc(Long thuocTinhBienTheId);

    List<ThuocTinhBienTheGiaTri> findByThuocTinhBienThe_IdAndKichHoatOrderByThuTuAscIdAsc(
            Long thuocTinhBienTheId, Boolean kichHoat);

    @EntityGraph(attributePaths = "thuocTinhBienThe")
    @Query("""
            SELECT v FROM ThuocTinhBienTheGiaTri v
            WHERE v.thuocTinhBienThe.id IN :attributeIds AND v.kichHoat = true
            ORDER BY v.thuocTinhBienThe.thuTu, v.thuocTinhBienThe.id, v.thuTu, v.id
            """)
    List<ThuocTinhBienTheGiaTri> findActiveByAttributeIds(@Param("attributeIds") List<Long> attributeIds);

    @EntityGraph(attributePaths = "thuocTinhBienThe")
    List<ThuocTinhBienTheGiaTri> findByIdIn(List<Long> ids);

    Optional<ThuocTinhBienTheGiaTri> findByIdAndThuocTinhBienThe_Id(Long id, Long thuocTinhBienTheId);

    boolean existsByThuocTinhBienThe_IdAndGiaTriChuan(Long thuocTinhBienTheId, String giaTriChuan);

    boolean existsByThuocTinhBienThe_IdAndGiaTriChuanAndIdNot(
            Long thuocTinhBienTheId, String giaTriChuan, Long id);
}
