package vn.fpoly.simplain.service;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import vn.fpoly.simplain.dto.BienTheHangLoatItemRequest;
import vn.fpoly.simplain.dto.ThemNhanhBienTheRequest;
import vn.fpoly.simplain.entity.*;
import vn.fpoly.simplain.inbound.LichSuBaoGiaService;
import vn.fpoly.simplain.repository.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BienTheSanPhamServiceTest {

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
    void bulkLegacySkuSaveLinksItsSnapshotRowsToMatchingCatalogOptions() {
        SanPham product = SanPham.builder()
                .id(1L).maSanPham("SP01").tenSanPham("T-shirt").giaCoBan(BigDecimal.TEN).build();
        MauSac color = MauSac.builder().id(2L).maMau("#abc").tenMau("Đỏ đậm").build();
        KichThuoc size = KichThuoc.builder().id(3L).maKichThuoc("M").tenKichThuoc("M").build();
        ThuocTinhBienThe colorDefinition = definition(10L, "mauSac");
        ThuocTinhBienThe sizeDefinition = definition(11L, "kichThuoc");
        ThuocTinhBienTheGiaTri colorOption = option(501L, colorDefinition, "Đỏ đậm", "#ABC");
        ThuocTinhBienTheGiaTri sizeOption = option(502L, sizeDefinition, "M", null);

        when(sanPhamRepository.findById(1L)).thenReturn(Optional.of(product));
        when(mauSacRepository.findById(2L)).thenReturn(Optional.of(color));
        when(mauSacRepository.findAll()).thenReturn(List.of(color));
        when(kichThuocRepository.findById(3L)).thenReturn(Optional.of(size));
        when(kichThuocRepository.findAll()).thenReturn(List.of(size));
        when(bienTheRepository.saveAndFlush(any(BienTheSanPham.class))).thenAnswer(invocation -> {
            BienTheSanPham saved = invocation.getArgument(0);
            saved.setId(100L);
            return saved;
        });
        when(thuocTinhRepository.findAll(any(org.springframework.data.domain.Sort.class)))
                .thenReturn(List.of(colorDefinition, sizeDefinition));
        when(bienTheThuocTinhRepository.findByBienThe_Id(100L)).thenReturn(List.of());
        when(jdbcTemplate.queryForList(anyString(), eq(Long.class), any(), any()))
                .thenReturn(List.of(501L), List.of(502L));
        when(entityManager.getReference(ThuocTinhBienTheGiaTri.class, 501L)).thenReturn(colorOption);
        when(entityManager.getReference(ThuocTinhBienTheGiaTri.class, 502L)).thenReturn(sizeOption);

        ThemNhanhBienTheRequest request = ThemNhanhBienTheRequest.builder()
                .maSanPhamId(1L)
                .danhSachBienThe(List.of(BienTheHangLoatItemRequest.builder()
                        .maMauSacId(2L).maKichThuocId(3L)
                        .giaBan(BigDecimal.TEN).giaGoc(BigDecimal.TEN).soLuong(1).build()))
                .build();

        assertEquals(1, service.themHangLoat(request).size());

        ArgumentCaptor<Iterable<BienTheSanPhamThuocTinh>> rows =
                ArgumentCaptor.forClass(Iterable.class);
        verify(bienTheThuocTinhRepository).saveAll(rows.capture());
        List<BienTheSanPhamThuocTinh> savedRows =
                java.util.stream.StreamSupport.stream(rows.getValue().spliterator(), false).toList();
        assertEquals(2, savedRows.size());
        assertEquals("Đỏ đậm", savedRows.get(0).getGiaTri());
        assertEquals("#ABC", savedRows.get(0).getMaMauHex());
        assertSame(colorOption, savedRows.get(0).getThuocTinhBienTheGiaTri());
        assertEquals("M", savedRows.get(1).getGiaTri());
        assertSame(sizeOption, savedRows.get(1).getThuocTinhBienTheGiaTri());
        verify(jdbcTemplate, times(2)).update(
                contains("UPDLOCK, HOLDLOCK"), any(), any(), any(), any(), any(), any());
    }

    private static ThuocTinhBienThe definition(Long id, String code) {
        return ThuocTinhBienThe.builder()
                .id(id).maThuocTinh(code).tenThuocTinh(code).loaiThuocTinh("GENERAL")
                .kichHoat(true).thuTu(0).build();
    }

    private static ThuocTinhBienTheGiaTri option(
            Long id, ThuocTinhBienThe definition, String display, String hex) {
        return ThuocTinhBienTheGiaTri.builder()
                .id(id).thuocTinhBienThe(definition).giaTri(display)
                .giaTriChuan(ThuocTinhBienTheGiaTriNormalizer.chuanHoa(display))
                .maMauHex(hex).thuTu(0).kichHoat(true).build();
    }
}
