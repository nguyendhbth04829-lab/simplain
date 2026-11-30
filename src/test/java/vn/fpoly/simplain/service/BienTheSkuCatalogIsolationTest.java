package vn.fpoly.simplain.service;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import vn.fpoly.simplain.dto.BienTheHangLoatItemRequest;
import vn.fpoly.simplain.dto.ThemNhanhBienTheRequest;
import vn.fpoly.simplain.entity.*;
import vn.fpoly.simplain.inbound.LichSuBaoGiaService;
import vn.fpoly.simplain.repository.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BienTheSkuCatalogIsolationTest {

    @Mock private BienTheSanPhamRepository bienTheRepository;
    @Mock private HinhAnhRepository hinhAnhRepository;
    @Mock private SanPhamRepository sanPhamRepository;
    @Mock private MauSacRepository mauSacRepository;
    @Mock private KichThuocRepository kichThuocRepository;
    @Mock private ThuocTinhBienTheRepository thuocTinhRepository;
    @Mock private ThuocTinhBienTheGiaTriRepository thuocTinhGiaTriRepository;
    @Mock private BienTheSanPhamThuocTinhRepository bienTheThuocTinhRepository;
    @Mock private JdbcTemplate jdbcTemplate;
    @Mock private EntityManager entityManager;
    @Mock private LichSuBaoGiaService lichSuBaoGiaService;
    @InjectMocks private BienTheSanPhamService service;

    @Test
    void legacyTextMapsAreIgnoredAndExistingCustomRowsSurviveUnrelatedEdit() {
        ThuocTinhBienThe required = requiredDefinition();
        ThuocTinhBienThe colorAttribute = legacyColorDefinition();
        ThuocTinhBienThe sizeAttribute = legacySizeDefinition();
        ThuocTinhBienTheGiaTri colorOption = legacyColorOption(colorAttribute);
        ThuocTinhBienTheGiaTri sizeOption = legacySizeOption(sizeAttribute);
        SanPham product = product();
        MauSac color = color();
        KichThuoc size = size();
        BienTheSanPham saved = skuInput();
        saved.setId(41L);
        BienTheSanPhamThuocTinh existingCustomValue = BienTheSanPhamThuocTinh.builder()
                .id(91L)
                .bienThe(saved)
                .thuocTinh(required)
                .giaTri("Existing cotton value")
                .thuocTinhBienTheGiaTri(ThuocTinhBienTheGiaTri.builder()
                        .id(190L).thuocTinhBienThe(required).giaTri("Existing cotton value")
                        .giaTriChuan("existing cotton value").kichHoat(true).build())
                .build();

        when(sanPhamRepository.findById(1L)).thenReturn(Optional.of(product));
        when(sanPhamRepository.findAll()).thenReturn(List.of(product));
        when(mauSacRepository.findById(2L)).thenReturn(Optional.of(color));
        when(mauSacRepository.findAll()).thenReturn(List.of(color));
        when(kichThuocRepository.findById(3L)).thenReturn(Optional.of(size));
        when(kichThuocRepository.findAll()).thenReturn(List.of(size));
        when(thuocTinhRepository.findAll(any(Sort.class)))
                .thenReturn(List.of(required, colorAttribute, sizeAttribute));
        when(bienTheRepository.existsByMaSkuIgnoreCase(anyString())).thenReturn(false);
        when(bienTheRepository.existsByMaVachBarcodeIgnoreCase(anyString())).thenReturn(false);
        when(bienTheRepository.existsByMaSkuIgnoreCaseAndIdNot(anyString(), anyLong())).thenReturn(false);
        when(bienTheRepository.existsByMaVachBarcodeIgnoreCaseAndIdNot(anyString(), anyLong())).thenReturn(false);
        when(bienTheRepository.save(any(BienTheSanPham.class))).thenAnswer(invocation -> {
            BienTheSanPham value = invocation.getArgument(0);
            if (value.getId() == null) value.setId(41L);
            return value;
        });
        when(bienTheRepository.findById(41L)).thenReturn(Optional.of(saved));
        when(hinhAnhRepository.findByMaBienTheIdOrderByLaAnhDaiDienDescThuTuAscIdAsc(41L)).thenReturn(List.of());
        when(bienTheThuocTinhRepository.findByBienThe_IdIn(List.of(41L))).thenReturn(List.of(existingCustomValue));
        when(bienTheThuocTinhRepository.findByBienThe_Id(41L))
                .thenReturn(List.of(), List.of(existingCustomValue));
        configureLegacyCatalog(color, size, colorOption, sizeOption);

        BienTheSanPham created = service.them(skuInput(), null, null);
        assertEquals("Existing cotton value", created.getGiaTriThuocTinh().get("requiredMaterial"));

        BienTheSanPham updated = service.sua(41L, skuInput(), null, null);
        assertEquals("Existing cotton value", updated.getGiaTriThuocTinh().get("requiredMaterial"));
        assertEquals("Existing cotton value", existingCustomValue.getGiaTri());
        org.mockito.ArgumentCaptor<Iterable<BienTheSanPhamThuocTinh>> savedRows =
                org.mockito.ArgumentCaptor.forClass(Iterable.class);
        verify(bienTheThuocTinhRepository, atLeastOnce()).saveAll(savedRows.capture());
        assertTrue(savedRows.getAllValues().stream()
                .flatMap(rowsToSave -> java.util.stream.StreamSupport.stream(rowsToSave.spliterator(), false))
                .noneMatch(row -> "requiredMaterial".equals(row.getThuocTinh().getMaThuocTinh())));
        verify(bienTheThuocTinhRepository, never()).deleteByBienThe_Id(41L);
    }

    @Test
    void bulkCreateDoesNotInferCatalogOptionsFromLegacyTextMaps() {
        ThuocTinhBienThe required = requiredDefinition();
        SanPham product = product();
        MauSac color = color();
        KichThuoc size = size();
        ThuocTinhBienThe colorAttribute = legacyColorDefinition();
        ThuocTinhBienThe sizeAttribute = legacySizeDefinition();
        ThuocTinhBienTheGiaTri colorOption = legacyColorOption(colorAttribute);
        ThuocTinhBienTheGiaTri sizeOption = legacySizeOption(sizeAttribute);
        when(sanPhamRepository.findById(1L)).thenReturn(Optional.of(product));
        when(mauSacRepository.findById(2L)).thenReturn(Optional.of(color));
        when(kichThuocRepository.findById(3L)).thenReturn(Optional.of(size));
        when(thuocTinhRepository.findAll(any(Sort.class)))
                .thenReturn(List.of(required, colorAttribute, sizeAttribute));
        when(bienTheRepository.existsByMaSkuIgnoreCase(anyString())).thenReturn(false);
        when(bienTheRepository.existsByMaVachBarcodeIgnoreCase(anyString())).thenReturn(false);
        when(bienTheRepository.saveAndFlush(any(BienTheSanPham.class))).thenAnswer(invocation -> {
            BienTheSanPham value = invocation.getArgument(0);
            value.setId(51L);
            return value;
        });
        when(bienTheThuocTinhRepository.findByBienThe_Id(51L)).thenReturn(List.of());
        configureLegacyCatalog(color, size, colorOption, sizeOption);

        BienTheHangLoatItemRequest item = BienTheHangLoatItemRequest.builder()
                .maMauSacId(2L)
                .maKichThuocId(3L)
                .maSku("SP-TEST-BLACK-M")
                .maVachBarcode("BC-SP-TEST-BLACK-M")
                .giaBan(new BigDecimal("100000"))
                .giaGoc(new BigDecimal("80000"))
                .soLuong(4)
                .giaTriThuocTinh(Map.of("requiredMaterial", "Cotton"))
                .build();

        List<BienTheSanPham> saved = service.themHangLoat(ThemNhanhBienTheRequest.builder()
                .maSanPhamId(1L)
                .danhSachBienThe(List.of(item))
                .build());

        assertEquals(1, saved.size());
        org.mockito.ArgumentCaptor<Iterable<BienTheSanPhamThuocTinh>> savedRows =
                org.mockito.ArgumentCaptor.forClass(Iterable.class);
        verify(bienTheThuocTinhRepository).saveAll(savedRows.capture());
        assertTrue(java.util.stream.StreamSupport.stream(
                        savedRows.getValue().spliterator(), false)
                .allMatch(row -> "mauSac".equals(row.getThuocTinh().getMaThuocTinh())
                        || "kichThuoc".equals(row.getThuocTinh().getMaThuocTinh())));
        verify(bienTheThuocTinhRepository).findByBienThe_Id(51L);
        verify(bienTheThuocTinhRepository, never()).delete(any());
    }

    private void configureLegacyCatalog(MauSac color,
                                        KichThuoc size,
                                        ThuocTinhBienTheGiaTri colorOption,
                                        ThuocTinhBienTheGiaTri sizeOption) {
        when(jdbcTemplate.queryForList(anyString(), eq(Long.class), any(), any()))
                .thenAnswer(invocation -> List.of(
                        java.util.Objects.equals(invocation.getArgument(2), 80L)
                                ? colorOption.getId() : sizeOption.getId()));
        lenient().when(entityManager.getReference(ThuocTinhBienTheGiaTri.class, colorOption.getId())).thenReturn(colorOption);
        lenient().when(entityManager.getReference(ThuocTinhBienTheGiaTri.class, sizeOption.getId())).thenReturn(sizeOption);
        lenient().when(mauSacRepository.findAll()).thenReturn(List.of(color));
        lenient().when(kichThuocRepository.findAll()).thenReturn(List.of(size));
    }

    private static ThuocTinhBienThe legacyColorDefinition() {
        return ThuocTinhBienThe.builder().id(80L).maThuocTinh("mauSac").tenThuocTinh("Màu")
                .loaiThuocTinh("COLOR").kichHoat(true).build();
    }

    private static ThuocTinhBienThe legacySizeDefinition() {
        return ThuocTinhBienThe.builder().id(81L).maThuocTinh("kichThuoc").tenThuocTinh("Kích thước")
                .loaiThuocTinh("SIZE").kichHoat(true).build();
    }

    private static ThuocTinhBienTheGiaTri legacyColorOption(ThuocTinhBienThe definition) {
        return ThuocTinhBienTheGiaTri.builder().id(180L).thuocTinhBienThe(definition)
                .giaTri("Đen").giaTriChuan("đen").maMauHex("#111111").kichHoat(true).build();
    }

    private static ThuocTinhBienTheGiaTri legacySizeOption(ThuocTinhBienThe definition) {
        return ThuocTinhBienTheGiaTri.builder().id(181L).thuocTinhBienThe(definition)
                .giaTri("Size M").giaTriChuan("size m").kichHoat(true).build();
    }

    private static ThuocTinhBienThe requiredDefinition() {
        return ThuocTinhBienThe.builder()
                .id(90L)
                .maThuocTinh("requiredMaterial")
                .tenThuocTinh("Chất liệu")
                .loaiThuocTinh("GENERAL")
                .kichHoat(true)
                .batBuoc(true)
                .anhHuongHinhAnh(true)
                .thuTu(0)
                .build();
    }

    private static SanPham product() {
        return SanPham.builder()
                .id(1L)
                .maSanPham("SP-TEST")
                .tenSanPham("Sản phẩm test")
                .giaCoBan(new BigDecimal("100000"))
                .build();
    }

    private static MauSac color() {
        return MauSac.builder().id(2L).maMau("#111111").tenMau("Đen").build();
    }

    private static KichThuoc size() {
        return KichThuoc.builder().id(3L).maKichThuoc("M").tenKichThuoc("Size M").build();
    }

    private static BienTheSanPham skuInput() {
        return BienTheSanPham.builder()
                .maSanPhamId(1L)
                .maMauSacId(2L)
                .maKichThuocId(3L)
                .maSku("SP-TEST-BLACK-M")
                .maVachBarcode("BC-SP-TEST-BLACK-M")
                .soLuong(4)
                .giaBan(new BigDecimal("100000"))
                .giaGoc(new BigDecimal("80000"))
                .kichHoat(true)
                .giaTriThuocTinh(Map.of("requiredMaterial", "Cotton"))
                .maMauGiaTriThuocTinh(Map.of("requiredMaterial", "#AABBCC"))
                .build();
    }
}
