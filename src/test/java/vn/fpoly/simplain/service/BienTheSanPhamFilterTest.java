package vn.fpoly.simplain.service;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.data.domain.Sort;
import vn.fpoly.simplain.entity.*;
import vn.fpoly.simplain.entity.ThuocTinhBienThe;
import vn.fpoly.simplain.entity.ThuocTinhBienTheGiaTri;
import vn.fpoly.simplain.inbound.LichSuBaoGiaService;
import vn.fpoly.simplain.repository.*;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BienTheSanPhamFilterTest {
    @Mock private BienTheSanPhamRepository skuRepository;
    @Mock private HinhAnhRepository imageRepository;
    @Mock private SanPhamRepository productRepository;
    @Mock private MauSacRepository colorRepository;
    @Mock private KichThuocRepository sizeRepository;
    @Mock private ThuocTinhBienTheRepository attributeRepository;
    @Mock private ThuocTinhBienTheGiaTriRepository optionRepository;
    @Mock private BienTheSanPhamThuocTinhRepository skuAttributeRepository;
    @Mock private JdbcTemplate jdbcTemplate;
    @Mock private EntityManager entityManager;
    @Mock private LichSuBaoGiaService priceHistoryService;
    @InjectMocks private BienTheSanPhamService service;

    @Test
    void optionIdsNormalizeToOneValidValuePerActiveAttribute() {
        ThuocTinhBienThe material = ThuocTinhBienThe.builder()
                .id(10L).maThuocTinh("material").kichHoat(true).build();
        ThuocTinhBienThe pattern = ThuocTinhBienThe.builder()
                .id(11L).maThuocTinh("pattern").kichHoat(true).build();
        ThuocTinhBienThe inactiveAttribute = ThuocTinhBienThe.builder()
                .id(12L).maThuocTinh("legacy").kichHoat(false).build();
        ThuocTinhBienTheGiaTri cotton = option(20L, material);
        ThuocTinhBienTheGiaTri linen = option(21L, material);
        ThuocTinhBienTheGiaTri striped = option(30L, pattern);
        ThuocTinhBienTheGiaTri legacy = option(40L, inactiveAttribute);
        when(attributeRepository.findByKichHoatTrueOrderByThuTuAscIdAsc())
                .thenReturn(List.of(material, pattern));
        when(optionRepository.findByIdIn(List.of(21L, 20L, 30L, 40L, 99L)))
                .thenReturn(List.of(linen, cotton, striped, legacy));

        Map<String, Long> filters = service.chuanHoaThuocTinhLoc(List.of(21L, 20L, 30L, 40L, 99L, 21L));

        assertEquals(Map.of("material", 21L, "pattern", 30L), filters);
    }

    @Test
    void trimmedSkuQueryAndDistinctDynamicValuesReachThePagedRepository() {
        PageRequest pageable = PageRequest.of(0, 6);
        when(skuRepository.timKiemPhanTrang("BC-20", 7L, List.of(20L), 1, true, pageable))
                .thenReturn(new PageImpl<>(List.of(), pageable, 0));

        service.layDanhSachPhanTrang(" BC-20 ", 7L, List.of(20L, 20L), true, pageable);

        verify(skuRepository).timKiemPhanTrang("BC-20", 7L, List.of(20L), 1, true, pageable);
    }

    @Test
    void listDisplayAttributesUseEveryNonblankSnapshotValueInCatalogOrder() {
        PageRequest pageable = PageRequest.of(0, 6);
        BienTheSanPham sku = BienTheSanPham.builder()
                .id(100L).maSanPhamId(7L).maMauSacId(2L).maKichThuocId(3L).build();
        SanPham product = SanPham.builder().id(7L).tenSanPham("Áo sơ mi").build();
        MauSac color = MauSac.builder().id(2L).tenMau("Đen").maMau("#111111").build();
        KichThuoc size = KichThuoc.builder().id(3L).tenKichThuoc("M").maKichThuoc("M").build();
        ThuocTinhBienThe colorAttribute = attribute(10L, "mauSac", "Màu sắc");
        ThuocTinhBienThe sizeAttribute = attribute(11L, "kichThuoc", "Kích thước");
        ThuocTinhBienThe materialAttribute = attribute(12L, "material", "Chất liệu");
        when(skuRepository.timKiemPhanTrang(null, null, List.of(-1L), 0, null, pageable))
                .thenReturn(new PageImpl<>(List.of(sku), pageable, 1));
        when(productRepository.findAll()).thenReturn(List.of(product));
        when(colorRepository.findAll()).thenReturn(List.of(color));
        when(sizeRepository.findAll()).thenReturn(List.of(size));
        when(attributeRepository.findAll(Sort.by("thuTu").ascending().and(Sort.by("id").ascending())))
                .thenReturn(List.of(colorAttribute, sizeAttribute, materialAttribute));
        when(skuAttributeRepository.findByBienThe_IdIn(List.of(100L))).thenReturn(List.of(
                snapshot(sku, colorAttribute, "Than chì", "#222222"),
                snapshot(sku, sizeAttribute, "M", null),
                snapshot(sku, materialAttribute, "Cotton hữu cơ", null)));
        when(imageRepository.findByMaBienTheIdOrderByLaAnhDaiDienDescThuTuAscIdAsc(100L))
                .thenReturn(List.of());

        var page = service.layDanhSachPhanTrang(null, null, List.of(), null, pageable);

        assertEquals(List.of("Màu sắc: Than chì", "Kích thước: M", "Chất liệu: Cotton hữu cơ"),
                page.getContent().get(0).getThuocTinhHienThi().stream()
                        .map(attribute -> attribute.name() + ": " + attribute.value()).toList());
        assertEquals("Màu sắc: Than chì · Kích thước: M · Chất liệu: Cotton hữu cơ",
                page.getContent().get(0).getThuocTinhTomTat());
    }

    private static ThuocTinhBienTheGiaTri option(Long id, ThuocTinhBienThe attribute) {
        return ThuocTinhBienTheGiaTri.builder()
                .id(id).thuocTinhBienThe(attribute).giaTri(id.toString()).kichHoat(true).build();
    }

    private static ThuocTinhBienThe attribute(Long id, String code, String name) {
        return ThuocTinhBienThe.builder().id(id).maThuocTinh(code).tenThuocTinh(name).kichHoat(true).build();
    }

    private static BienTheSanPhamThuocTinh snapshot(
            BienTheSanPham sku, ThuocTinhBienThe attribute, String value, String hex) {
        return BienTheSanPhamThuocTinh.builder().bienThe(sku).thuocTinh(attribute)
                .giaTri(value).maMauHex(hex).build();
    }
}
