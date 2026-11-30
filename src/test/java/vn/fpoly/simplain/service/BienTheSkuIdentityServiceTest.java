package vn.fpoly.simplain.service;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import vn.fpoly.simplain.dto.BienTheHangLoatItemRequest;
import vn.fpoly.simplain.dto.ThemNhanhBienTheRequest;
import vn.fpoly.simplain.entity.*;
import vn.fpoly.simplain.inbound.LichSuBaoGiaService;
import vn.fpoly.simplain.repository.*;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class BienTheSkuIdentityServiceTest {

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

    private final ThuocTinhBienThe colorDefinition = definition(10L, "mauSac");
    private final ThuocTinhBienThe sizeDefinition = definition(20L, "kichThuoc");
    private final ThuocTinhBienThe fabricDefinition = definition(30L, "fabric");
    private final ThuocTinhBienTheGiaTri navy = option(101L, colorDefinition, "Navy");
    private final ThuocTinhBienTheGiaTri medium = option(201L, sizeDefinition, "M");
    private final ThuocTinhBienTheGiaTri cotton = option(301L, fabricDefinition, "Cotton");
    private final ThuocTinhBienTheGiaTri linen = option(302L, fabricDefinition, "Linen");
    private final SanPham product = SanPham.builder()
            .id(1L).maSanPham("SP01").tenSanPham("T-shirt").giaCoBan(BigDecimal.TEN).build();
    private final MauSac color = MauSac.builder().id(2L).tenMau("Navy").maMau("#112233").build();
    private final KichThuoc size = KichThuoc.builder().id(3L).maKichThuoc("M").tenKichThuoc("M").build();

    @BeforeEach
    void setUp() {
        when(thuocTinhRepository.findAll(any(Sort.class)))
                .thenReturn(List.of(colorDefinition, sizeDefinition, fabricDefinition));
        Map<Long, ThuocTinhBienTheGiaTri> catalog = Map.of(
                navy.getId(), navy, medium.getId(), medium, cotton.getId(), cotton, linen.getId(), linen);
        when(thuocTinhGiaTriRepository.findByIdIn(anyList())).thenAnswer(invocation ->
                ((List<Long>) invocation.getArgument(0)).stream().map(catalog::get).filter(java.util.Objects::nonNull).toList());
        when(sanPhamRepository.findById(1L)).thenReturn(Optional.of(product));
        when(sanPhamRepository.findAll()).thenReturn(List.of(product));
        when(mauSacRepository.findById(2L)).thenReturn(Optional.of(color));
        when(mauSacRepository.findAll()).thenReturn(List.of(color));
        when(kichThuocRepository.findById(3L)).thenReturn(Optional.of(size));
        when(kichThuocRepository.findAll()).thenReturn(List.of(size));
        when(hinhAnhRepository.findByMaBienTheIdOrderByLaAnhDaiDienDescThuTuAscIdAsc(anyLong())).thenReturn(List.of());
        when(bienTheThuocTinhRepository.findByBienThe_IdIn(anyList())).thenReturn(List.of());
        when(bienTheThuocTinhRepository.findByBienThe_Id(anyLong())).thenReturn(List.of());
    }

    @Test
    void createRejectsAnAlreadyStoredExactCatalogIdentity() {
        String identity = identityKey(301L);
        when(bienTheRepository.existsBySkuIdentityKey(identity)).thenReturn(true);

        assertThrows(IllegalArgumentException.class,
                () -> service.them(input(301L, "MANUAL-COTTON"), null, null));

        verify(bienTheRepository, never()).save(any(BienTheSanPham.class));
    }

    @Test
    void createForcesZeroStockPausedAndKeepsPositiveStockSelection() {
        Map<Long, BienTheSanPham> savedRows = captureCreateRows();
        BienTheSanPham zeroStock = input(301L, "MANUAL-ZERO");
        zeroStock.setSoLuong(0);
        zeroStock.setKichHoat(true);
        BienTheSanPham pausedWithStock = input(302L, "MANUAL-PAUSED");
        pausedWithStock.setKichHoat(false);
        BienTheSanPham defaultActive = input(301L, "MANUAL-DEFAULT");
        defaultActive.setKichHoat(null);

        assertFalse(service.them(zeroStock, null, null).getKichHoat());
        assertFalse(service.them(pausedWithStock, null, null).getKichHoat());
        assertTrue(service.them(defaultActive, null, null).getKichHoat());
        assertEquals(3, savedRows.size());
    }

    @Test
    void sameLegacyColorAndSizeAllowDifferentSelectedCatalogValues() {
        Map<Long, BienTheSanPham> savedRows = new HashMap<>();
        when(bienTheRepository.save(any(BienTheSanPham.class))).thenAnswer(invocation -> {
            BienTheSanPham saved = invocation.getArgument(0);
            if (saved.getId() == null) saved.setId((long) savedRows.size() + 1);
            savedRows.put(saved.getId(), saved);
            return saved;
        });
        when(bienTheRepository.findById(anyLong())).thenAnswer(invocation ->
                Optional.ofNullable(savedRows.get(invocation.getArgument(0))));

        BienTheSanPham cottonSku = service.them(input(301L, "MANUAL-COTTON"), null, null);
        BienTheSanPham linenSku = service.them(input(302L, "MANUAL-LINEN"), null, null);

        assertEquals(2L, cottonSku.getMaMauSacId());
        assertEquals(3L, cottonSku.getMaKichThuocId());
        assertNotEquals(cottonSku.getSkuIdentityKey(), linenSku.getSkuIdentityKey());
        verify(bienTheRepository, times(2)).save(any(BienTheSanPham.class));
        verify(bienTheRepository, never())
                .findByMaSanPhamIdAndMaMauSacIdAndMaKichThuocId(anyLong(), anyLong(), anyLong());
    }

    @Test
    void editExcludesItsOwnIdentityFromDuplicateDetection() {
        BienTheSanPham existing = input(301L, "MANUAL-COTTON");
        existing.setId(50L);
        existing.setSkuIdentityKey(identityKey(301L));
        List<BienTheSanPhamThuocTinh> rows = List.of(
                skuAttribute(existing, colorDefinition, navy),
                skuAttribute(existing, sizeDefinition, medium),
                skuAttribute(existing, fabricDefinition, cotton));
        when(bienTheRepository.findById(50L)).thenReturn(Optional.of(existing));
        when(bienTheRepository.save(any(BienTheSanPham.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(bienTheThuocTinhRepository.findByBienThe_Id(50L)).thenReturn(rows);
        when(bienTheThuocTinhRepository.findByBienThe_IdIn(List.of(50L))).thenReturn(rows);

        BienTheSanPham updated = service.sua(50L, input(301L, "MANUAL-COTTON"), null, null);

        assertEquals(identityKey(301L), updated.getSkuIdentityKey());
        verify(bienTheRepository).existsBySkuIdentityKeyAndIdNot(identityKey(301L), 50L);
    }

    @Test
    void editForcesZeroStockPausedAndPreservesPersistedPauseForPositiveStock() {
        BienTheSanPham existing = input(301L, "MANUAL-EDIT");
        existing.setId(51L);
        existing.setKichHoat(true);
        when(bienTheRepository.findById(51L)).thenReturn(Optional.of(existing));
        when(bienTheRepository.save(any(BienTheSanPham.class))).thenAnswer(invocation -> invocation.getArgument(0));

        BienTheSanPham zeroStock = input(301L, "MANUAL-EDIT");
        zeroStock.setId(51L);
        zeroStock.setSoLuong(0);
        zeroStock.setKichHoat(true);
        assertFalse(service.sua(51L, zeroStock, null, null).getKichHoat());

        existing.setKichHoat(false);
        BienTheSanPham positiveWithoutStatus = input(301L, "MANUAL-EDIT");
        positiveWithoutStatus.setId(51L);
        positiveWithoutStatus.setKichHoat(null);
        assertFalse(service.sua(51L, positiveWithoutStatus, null, null).getKichHoat());
    }

    @Test
    void quickStockUpdatePausesAtZeroAndDoesNotReactivateWhenStockReturns() {
        BienTheSanPham existing = input(301L, "MANUAL-STOCK");
        existing.setId(52L);
        when(bienTheRepository.findById(52L)).thenReturn(Optional.of(existing));
        when(bienTheRepository.save(any(BienTheSanPham.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.capNhatNhanhTonKhoVaGia(52L, 0, BigDecimal.TEN, null);
        assertFalse(existing.getKichHoat());
        service.capNhatNhanhTonKhoVaGia(52L, 3, BigDecimal.TEN, null);
        assertFalse(existing.getKichHoat());
    }

    @Test
    void quickStatusToggleRejectsEnablingAZeroStockSku() {
        BienTheSanPham existing = input(301L, "MANUAL-TOGGLE");
        existing.setId(53L);
        existing.setSoLuong(0);
        existing.setKichHoat(false);
        when(bienTheRepository.findById(53L)).thenReturn(Optional.of(existing));

        assertThrows(IllegalArgumentException.class, () -> service.doiTrangThai(53L));
        verify(bienTheRepository, never()).save(any(BienTheSanPham.class));
    }

    @Test
    void bulkUsesFullIdentityAndRejectsRepeatedSelectionsInOneRequest() {
        AtomicLong nextId = new AtomicLong(100L);
        when(bienTheRepository.findBySkuIdentityKey(anyString())).thenReturn(Optional.empty());
        when(bienTheRepository.saveAndFlush(any(BienTheSanPham.class))).thenAnswer(invocation -> {
            BienTheSanPham saved = invocation.getArgument(0);
            saved.setId(nextId.incrementAndGet());
            return saved;
        });

        List<BienTheSanPham> created = service.themHangLoat(ThemNhanhBienTheRequest.builder()
                .maSanPhamId(1L)
                .danhSachBienThe(List.of(bulkItem(301L, "BULK-COTTON"),
                        bulkItem(302L, "BULK-LINEN")))
                .build());

        assertEquals(2, created.size());
        assertNotEquals(created.get(0).getSkuIdentityKey(), created.get(1).getSkuIdentityKey());
        assertTrue(created.stream().allMatch(sku -> sku.getMaMauSacId().equals(2L)
                && sku.getMaKichThuocId().equals(3L)));

        assertThrows(IllegalArgumentException.class, () -> service.themHangLoat(ThemNhanhBienTheRequest.builder()
                .maSanPhamId(1L)
                .danhSachBienThe(List.of(bulkItem(301L, "BULK-DUPLICATE-1"),
                        bulkItem(301L, "BULK-DUPLICATE-2")))
                .build()));
    }

    @Test
    void serviceSkuPreviewIsStableCompactAndUsesSelectedCatalogIds() {
        Map<String, Long> options = Map.of(
                "mauSac", 101L, "kichThuoc", 201L, "fabric", 301L);

        String first = service.sinhMaSkuTheoThuocTinh(1L, 2L, 3L, options);
        String repeated = service.sinhMaSkuTheoThuocTinh(1L, 2L, 3L, options);

        assertEquals(first, repeated);
        assertTrue(first.matches("^SP01-[A-F0-9]{10}$"));
        assertTrue(first.length() <= 100);
    }

    @Test
    void legacyLookupWithoutCatalogLinkRejectsAnAmbiguousFixedValueFallback() {
        MauSac duplicateColor = MauSac.builder().id(99L).tenMau("Navy").maMau("#112233").build();
        when(mauSacRepository.findAll()).thenReturn(List.of(color, duplicateColor));

        assertThrows(IllegalArgumentException.class,
                () -> service.sinhMaSkuTheoThuocTinh(1L, 2L, 3L, Map.of()));
    }

    private BienTheSanPham input(Long fabricValueId, String sku) {
        Map<String, Long> selections = new LinkedHashMap<>();
        selections.put("mauSac", 101L);
        selections.put("kichThuoc", 201L);
        selections.put("fabric", fabricValueId);
        return BienTheSanPham.builder()
                .maSanPhamId(1L).maMauSacId(2L).maKichThuocId(3L)
                .maSku(sku).maVachBarcode("BC-" + sku)
                .soLuong(1).giaBan(BigDecimal.TEN).giaGoc(BigDecimal.TEN).kichHoat(true)
                .giaTriThuocTinhOptionIds(selections)
                .build();
    }

    private Map<Long, BienTheSanPham> captureCreateRows() {
        Map<Long, BienTheSanPham> savedRows = new HashMap<>();
        AtomicLong nextId = new AtomicLong();
        when(bienTheRepository.save(any(BienTheSanPham.class))).thenAnswer(invocation -> {
            BienTheSanPham saved = invocation.getArgument(0);
            if (saved.getId() == null) saved.setId(nextId.incrementAndGet());
            savedRows.put(saved.getId(), saved);
            return saved;
        });
        when(bienTheRepository.findById(anyLong())).thenAnswer(invocation ->
                Optional.ofNullable(savedRows.get(invocation.getArgument(0))));
        return savedRows;
    }

    private static BienTheHangLoatItemRequest bulkItem(Long fabricValueId, String sku) {
        return vn.fpoly.simplain.dto.BienTheHangLoatItemRequest.builder()
                .maMauSacId(2L).maKichThuocId(3L)
                .maSku(sku).maVachBarcode("BC-" + sku)
                .giaBan(BigDecimal.TEN).giaGoc(BigDecimal.TEN).soLuong(1)
                .giaTriThuocTinhOptionIds(Map.of(
                        "mauSac", 101L, "kichThuoc", 201L, "fabric", fabricValueId))
                .build();
    }

    private String identityKey(Long fabricValueId) {
        return SkuIdentity.sha256(SkuIdentity.canonical(1L, List.of(
                new SkuIdentity.AttributeValue(10L, 101L),
                new SkuIdentity.AttributeValue(20L, 201L),
                new SkuIdentity.AttributeValue(30L, fabricValueId))));
    }

    private static BienTheSanPhamThuocTinh skuAttribute(
            BienTheSanPham sku, ThuocTinhBienThe definition, ThuocTinhBienTheGiaTri value) {
        return BienTheSanPhamThuocTinh.builder()
                .bienThe(sku).thuocTinh(definition).giaTri(value.getGiaTri())
                .thuocTinhBienTheGiaTri(value).build();
    }

    private static ThuocTinhBienThe definition(Long id, String code) {
        return ThuocTinhBienThe.builder().id(id).maThuocTinh(code).tenThuocTinh(code)
                .loaiThuocTinh("GENERAL").kichHoat(true).batBuoc(false).build();
    }

    private static ThuocTinhBienTheGiaTri option(
            Long id, ThuocTinhBienThe definition, String label) {
        return ThuocTinhBienTheGiaTri.builder().id(id).thuocTinhBienThe(definition)
                .giaTri(label).giaTriChuan(label.toLowerCase()).kichHoat(true).build();
    }
}
