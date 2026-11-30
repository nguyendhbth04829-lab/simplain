package vn.fpoly.simplain.service;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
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
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BienTheSkuCatalogSelectionTest {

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

    private final ThuocTinhBienThe material = definition(10L, "material");
    private final ThuocTinhBienThe fit = definition(11L, "fit");
    private final ThuocTinhBienThe legacyColor = definition(90L, "mauSac");
    private final ThuocTinhBienThe legacySize = definition(91L, "kichThuoc");
    private final ThuocTinhBienTheGiaTri cotton = option(201L, material, "Organic Cotton", "#aabbcc", true);
    private final ThuocTinhBienTheGiaTri wool = option(202L, fit, "Wool", null, true);
    private final ThuocTinhBienTheGiaTri retiredCotton = option(203L, material, "Old Cotton", "#123456", false);
    private final ThuocTinhBienTheGiaTri legacyNavy = option(901L, legacyColor, "Navy", "#112233", true);
    private final ThuocTinhBienTheGiaTri legacyMedium = option(902L, legacySize, "M", null, true);
    private final SanPham product = SanPham.builder()
            .id(1L).maSanPham("SP01").tenSanPham("T-shirt").giaCoBan(BigDecimal.TEN).build();
    private final MauSac color = MauSac.builder().id(2L).maMau("#112233").tenMau("Navy").build();
    private final KichThuoc size = KichThuoc.builder().id(3L).maKichThuoc("M").tenKichThuoc("Size M").build();

    @BeforeEach
    void setupCatalogAndLegacyReferences() {
        lenient().when(thuocTinhRepository.findAll(any(Sort.class)))
                .thenReturn(List.of(material, fit, legacyColor, legacySize));
        lenient().when(sanPhamRepository.findById(1L)).thenReturn(Optional.of(product));
        lenient().when(mauSacRepository.findById(2L)).thenReturn(Optional.of(color));
        lenient().when(kichThuocRepository.findById(3L)).thenReturn(Optional.of(size));
        lenient().when(mauSacRepository.findAll()).thenReturn(List.of(color));
        lenient().when(kichThuocRepository.findAll()).thenReturn(List.of(size));
        Map<Long, ThuocTinhBienTheGiaTri> catalog = Map.of(
                201L, cotton, 202L, wool, 203L, retiredCotton, 901L, legacyNavy, 902L, legacyMedium);
        lenient().when(thuocTinhGiaTriRepository.findByIdIn(anyList())).thenAnswer(invocation ->
                ((List<Long>) invocation.getArgument(0)).stream().map(catalog::get)
                        .filter(Objects::nonNull).toList());
        lenient().when(jdbcTemplate.queryForList(anyString(), eq(Long.class), any(), any()))
                .thenAnswer(invocation -> List.of(Objects.equals(invocation.getArgument(2), 90L) ? 901L : 902L));
        lenient().when(entityManager.getReference(eq(ThuocTinhBienTheGiaTri.class), eq(901L))).thenReturn(legacyNavy);
        lenient().when(entityManager.getReference(eq(ThuocTinhBienTheGiaTri.class), eq(902L))).thenReturn(legacyMedium);
    }

    @Test
    void singleCreatePersistsSelectedCatalogSnapshotAndLeavesBlankOptionalValueOmitted() {
        AtomicReference<BienTheSanPham> savedSku = new AtomicReference<>();
        mockSingleCreate(savedSku);
        when(thuocTinhGiaTriRepository.findByIdIn(List.of(201L))).thenReturn(List.of(cotton));

        ArgumentCaptor<Iterable<BienTheSanPhamThuocTinh>> rows = ArgumentCaptor.forClass(Iterable.class);
        when(bienTheThuocTinhRepository.saveAll(rows.capture())).thenReturn(List.of());

        service.them(sku(Map.of("material", 201L)), null, null);

        List<BienTheSanPhamThuocTinh> persisted =
                java.util.stream.StreamSupport.stream(rows.getValue().spliterator(), false).toList();
        BienTheSanPhamThuocTinh row = persisted.stream()
                .filter(value -> "material".equals(value.getThuocTinh().getMaThuocTinh()))
                .findFirst().orElseThrow();
        assertEquals(3, persisted.size(), "Only the two required legacy snapshots and the selected optional value are persisted.");
        assertSame(material, row.getThuocTinh());
        assertSame(cotton, row.getThuocTinhBienTheGiaTri());
        assertEquals("Organic Cotton", row.getGiaTri());
        assertEquals("#aabbcc", row.getMaMauHex());
    }

    @Test
    void legacyTextLabelsAreNotResolvedIntoCustomCatalogOptions() {
        AtomicReference<BienTheSanPham> savedSku = new AtomicReference<>();
        mockSingleCreate(savedSku);

        BienTheSanPham input = sku(null);
        input.setGiaTriThuocTinh(Map.of("material", "Organic Cotton"));
        service.them(input, null, null);

        ArgumentCaptor<Iterable<BienTheSanPhamThuocTinh>> rows = ArgumentCaptor.forClass(Iterable.class);
        verify(bienTheThuocTinhRepository).saveAll(rows.capture());
        assertTrue(java.util.stream.StreamSupport.stream(rows.getValue().spliterator(), false)
                .allMatch(row -> laLegacy(row.getThuocTinh().getMaThuocTinh())));
        verify(thuocTinhGiaTriRepository, never()).findByIdIn(anyList());
    }

    @Test
    void rejectsWrongAttributeAndInactiveOptionsBeforeSavingSku() {
        when(thuocTinhGiaTriRepository.findByIdIn(List.of(202L))).thenReturn(List.of(wool));
        when(thuocTinhGiaTriRepository.findByIdIn(List.of(203L))).thenReturn(List.of(retiredCotton));

        assertThrows(IllegalArgumentException.class,
                () -> service.them(sku(Map.of("material", 202L)), null, null));
        assertThrows(IllegalArgumentException.class,
                () -> service.them(sku(Map.of("material", 203L)), null, null));

        verify(bienTheRepository, never()).save(any(BienTheSanPham.class));
    }

    @Test
    void singleCreateMapsLegacyCatalogChoicesToLookupIdsAndPersistsCatalogSnapshots() {
        ThuocTinhBienThe colorDefinition = definition(12L, "mauSac");
        ThuocTinhBienThe sizeDefinition = definition(13L, "kichThuoc");
        ThuocTinhBienTheGiaTri navyOption = option(301L, colorDefinition, "Navy", "#112233", true);
        ThuocTinhBienTheGiaTri mediumOption = option(302L, sizeDefinition, "M", null, true);
        when(thuocTinhRepository.findAll(any(Sort.class)))
                .thenReturn(List.of(material, fit, colorDefinition, sizeDefinition));
        when(thuocTinhGiaTriRepository.findByIdIn(anyList()))
                .thenReturn(List.of(navyOption, mediumOption));
        when(mauSacRepository.findAll()).thenReturn(List.of(color));
        when(kichThuocRepository.findAll()).thenReturn(List.of(size));
        AtomicReference<BienTheSanPham> savedSku = new AtomicReference<>();
        mockSingleCreate(savedSku);

        ArgumentCaptor<Iterable<BienTheSanPhamThuocTinh>> rows = ArgumentCaptor.forClass(Iterable.class);
        when(bienTheThuocTinhRepository.saveAll(rows.capture())).thenReturn(List.of());
        BienTheSanPham input = sku(Map.of("mauSac", 301L, "kichThuoc", 302L));
        input.setMaMauSacId(999L);
        input.setMaKichThuocId(998L);
        input.setMaSku("CUSTOM-NAVY-M");

        service.them(input, null, null);

        assertEquals(2L, savedSku.get().getMaMauSacId());
        assertEquals(3L, savedSku.get().getMaKichThuocId());
        List<BienTheSanPhamThuocTinh> persisted =
                java.util.stream.StreamSupport.stream(rows.getValue().spliterator(), false).toList();
        assertEquals(2, persisted.stream().filter(row -> laLegacy(row.getThuocTinh().getMaThuocTinh())).count());
        assertTrue(persisted.stream().anyMatch(row -> row.getThuocTinhBienTheGiaTri() == navyOption
                && "Navy".equals(row.getGiaTri()) && "#112233".equals(row.getMaMauHex())));
        assertTrue(persisted.stream().anyMatch(row -> row.getThuocTinhBienTheGiaTri() == mediumOption
                && "M".equals(row.getGiaTri())));
    }

    @Test
    void createOptionProjectionCarriesLegacyLookupIdsAndCatalogHex() {
        ThuocTinhBienThe colorDefinition = definition(12L, "mauSac");
        ThuocTinhBienThe sizeDefinition = definition(13L, "kichThuoc");
        ThuocTinhBienTheGiaTri navyOption = option(301L, colorDefinition, "Navy", "#112233", true);
        ThuocTinhBienTheGiaTri mediumOption = option(302L, sizeDefinition, "M", null, true);
        when(thuocTinhGiaTriRepository.findActiveByAttributeIds(List.of(12L, 13L)))
                .thenReturn(List.of(navyOption, mediumOption));
        when(mauSacRepository.findAll()).thenReturn(List.of(color));
        when(kichThuocRepository.findAll()).thenReturn(List.of(size));

        var options = service.layGiaTriTaoSku(List.of(colorDefinition, sizeDefinition), Map.of());

        assertEquals(2L, options.get(12L).get(0).getLegacyLookupId());
        assertEquals("#112233", options.get(12L).get(0).getOption().getMaMauHex());
        assertEquals(3L, options.get(13L).get(0).getLegacyLookupId());
    }

    @Test
    void createActivationIsDerivedFromStockRatherThanSubmittedCheckbox() {
        AtomicReference<BienTheSanPham> savedSku = new AtomicReference<>();
        mockSingleCreate(savedSku);
        BienTheSanPham outOfStock = sku(null);
        outOfStock.setSoLuong(0);
        outOfStock.setKichHoat(true);

        service.them(outOfStock, null, null);

        assertFalse(savedSku.get().getKichHoat());
    }

    @Test
    void positiveCreateStockForcesSkuActive() {
        AtomicReference<BienTheSanPham> savedSku = new AtomicReference<>();
        mockSingleCreate(savedSku);
        BienTheSanPham inStock = sku(null);
        inStock.setKichHoat(false);

        service.them(inStock, null, null);

        assertTrue(savedSku.get().getKichHoat());
    }

    @Test
    void unrelatedEditPreservesExistingCustomLinkAndSnapshot() {
        BienTheSanPham existingSku = sku(null);
        existingSku.setId(101L);
        BienTheSanPhamThuocTinh existingRow = BienTheSanPhamThuocTinh.builder()
                .id(501L).bienThe(existingSku).thuocTinh(material)
                .giaTri("Old Cotton").maMauHex("#123456")
                .thuocTinhBienTheGiaTri(retiredCotton).build();
        when(bienTheRepository.findById(101L)).thenReturn(Optional.of(existingSku));
        when(bienTheRepository.existsByMaSkuIgnoreCaseAndIdNot(anyString(), eq(101L))).thenReturn(false);
        when(bienTheRepository.existsByMaVachBarcodeIgnoreCaseAndIdNot(anyString(), eq(101L))).thenReturn(false);
        when(bienTheRepository.save(any(BienTheSanPham.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(bienTheThuocTinhRepository.findByBienThe_Id(101L)).thenReturn(List.of(existingRow));
        when(bienTheThuocTinhRepository.findByBienThe_IdIn(List.of(101L))).thenReturn(List.of(existingRow));
        when(thuocTinhGiaTriRepository.findByIdIn(List.of(203L))).thenReturn(List.of(retiredCotton));
        when(sanPhamRepository.findAll()).thenReturn(List.of(product));
        when(mauSacRepository.findAll()).thenReturn(List.of(color));
        when(kichThuocRepository.findAll()).thenReturn(List.of(size));
        when(hinhAnhRepository.findByMaBienTheIdOrderByLaAnhDaiDienDescThuTuAscIdAsc(101L)).thenReturn(List.of());

        service.sua(101L, sku(Map.of("material", 203L)), null, null);

        assertSame(retiredCotton, existingRow.getThuocTinhBienTheGiaTri());
        assertEquals("Old Cotton", existingRow.getGiaTri());
        assertEquals("#123456", existingRow.getMaMauHex());
        verify(bienTheThuocTinhRepository, never()).delete(any());
        verify(bienTheThuocTinhRepository).saveAll(anyList());
    }

    @Test
    void onlyExplicitClearControlDeletesAnExistingCustomValue() {
        BienTheSanPham existingSku = sku(null);
        existingSku.setId(101L);
        BienTheSanPhamThuocTinh existingRow = BienTheSanPhamThuocTinh.builder()
                .id(501L).bienThe(existingSku).thuocTinh(material)
                .giaTri("Organic Cotton").maMauHex("#aabbcc")
                .thuocTinhBienTheGiaTri(cotton).build();
        when(bienTheRepository.findById(101L)).thenReturn(Optional.of(existingSku));
        when(bienTheRepository.existsByMaSkuIgnoreCaseAndIdNot(anyString(), eq(101L))).thenReturn(false);
        when(bienTheRepository.existsByMaVachBarcodeIgnoreCaseAndIdNot(anyString(), eq(101L))).thenReturn(false);
        when(bienTheRepository.save(any(BienTheSanPham.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(bienTheThuocTinhRepository.findByBienThe_Id(101L)).thenReturn(List.of(existingRow));
        when(bienTheThuocTinhRepository.findByBienThe_IdIn(List.of(101L))).thenReturn(List.of(existingRow));
        when(sanPhamRepository.findAll()).thenReturn(List.of(product));
        when(mauSacRepository.findAll()).thenReturn(List.of(color));
        when(kichThuocRepository.findAll()).thenReturn(List.of(size));
        when(hinhAnhRepository.findByMaBienTheIdOrderByLaAnhDaiDienDescThuTuAscIdAsc(101L)).thenReturn(List.of());
        BienTheSanPham update = sku(null);
        update.setXoaGiaTriThuocTinh(Set.of("material"));

        service.sua(101L, update, null, null);

        verify(bienTheThuocTinhRepository).delete(existingRow);
        ArgumentCaptor<Iterable<BienTheSanPhamThuocTinh>> rows = ArgumentCaptor.forClass(Iterable.class);
        verify(bienTheThuocTinhRepository).saveAll(rows.capture());
        assertTrue(java.util.stream.StreamSupport.stream(rows.getValue().spliterator(), false)
                .allMatch(row -> laLegacy(row.getThuocTinh().getMaThuocTinh())));
    }

    @Test
    void bulkCreatePersistsSelectedCatalogOptionForEachSku() {
        when(bienTheRepository.existsByMaSkuIgnoreCase("SP01-NAVY-M")).thenReturn(false);
        when(bienTheRepository.existsByMaVachBarcodeIgnoreCase("BC-SP01-NAVY-M")).thenReturn(false);
        when(bienTheRepository.saveAndFlush(any(BienTheSanPham.class))).thenAnswer(invocation -> {
            BienTheSanPham saved = invocation.getArgument(0);
            saved.setId(101L);
            return saved;
        });
        when(bienTheThuocTinhRepository.findByBienThe_Id(101L)).thenReturn(List.of());
        when(thuocTinhGiaTriRepository.findByIdIn(List.of(201L))).thenReturn(List.of(cotton));

        ArgumentCaptor<Iterable<BienTheSanPhamThuocTinh>> rows = ArgumentCaptor.forClass(Iterable.class);
        when(bienTheThuocTinhRepository.saveAll(rows.capture())).thenReturn(List.of());
        BienTheHangLoatItemRequest item = BienTheHangLoatItemRequest.builder()
                .maMauSacId(2L).maKichThuocId(3L)
                .maSku("SP01-NAVY-M").maVachBarcode("BC-SP01-NAVY-M")
                .giaBan(BigDecimal.TEN).giaGoc(BigDecimal.TEN).soLuong(1)
                .giaTriThuocTinhOptionIds(Map.of("material", 201L))
                .build();

        service.themHangLoat(ThemNhanhBienTheRequest.builder()
                .maSanPhamId(1L).danhSachBienThe(List.of(item)).build());

        BienTheSanPhamThuocTinh row = java.util.stream.StreamSupport
                .stream(rows.getValue().spliterator(), false)
                .filter(value -> "material".equals(value.getThuocTinh().getMaThuocTinh()))
                .findFirst().orElseThrow();
        assertSame(cotton, row.getThuocTinhBienTheGiaTri());
        assertEquals("Organic Cotton", row.getGiaTri());
        assertEquals("#aabbcc", row.getMaMauHex());
    }

    private void mockSingleCreate(AtomicReference<BienTheSanPham> savedSku) {
        when(bienTheRepository.existsByMaSkuIgnoreCase(anyString())).thenReturn(false);
        when(bienTheRepository.existsByMaVachBarcodeIgnoreCase(anyString())).thenReturn(false);
        when(bienTheRepository.save(any(BienTheSanPham.class))).thenAnswer(invocation -> {
            BienTheSanPham saved = invocation.getArgument(0);
            saved.setId(101L);
            savedSku.set(saved);
            return saved;
        });
        when(bienTheRepository.findById(101L)).thenAnswer(invocation -> Optional.of(savedSku.get()));
        when(bienTheThuocTinhRepository.findByBienThe_Id(101L)).thenReturn(List.of());
        when(sanPhamRepository.findAll()).thenReturn(List.of(product));
        when(mauSacRepository.findAll()).thenReturn(List.of(color));
        when(kichThuocRepository.findAll()).thenReturn(List.of(size));
        when(hinhAnhRepository.findByMaBienTheIdOrderByLaAnhDaiDienDescThuTuAscIdAsc(101L)).thenReturn(List.of());
    }

    private BienTheSanPham sku(Map<String, Long> optionIds) {
        return BienTheSanPham.builder()
                .maSanPhamId(1L).maMauSacId(2L).maKichThuocId(3L)
                .maSku("SP01-NAVY-M").maVachBarcode("BC-SP01-NAVY-M")
                .soLuong(1).giaBan(BigDecimal.TEN).giaGoc(BigDecimal.TEN).kichHoat(true)
                .giaTriThuocTinhOptionIds(optionIds)
                .build();
    }

    private static ThuocTinhBienThe definition(Long id, String code) {
        return ThuocTinhBienThe.builder()
                .id(id).maThuocTinh(code).tenThuocTinh(code).loaiThuocTinh("GENERAL")
                .kichHoat(true).build();
    }

    private static ThuocTinhBienTheGiaTri option(
            Long id, ThuocTinhBienThe definition, String display, String hex, boolean active) {
        return ThuocTinhBienTheGiaTri.builder()
                .id(id).thuocTinhBienThe(definition).giaTri(display).giaTriChuan(display.toLowerCase())
                .maMauHex(hex).kichHoat(active).build();
    }

    private static boolean laLegacy(String code) {
        return "mauSac".equalsIgnoreCase(code) || "kichThuoc".equalsIgnoreCase(code);
    }
}
