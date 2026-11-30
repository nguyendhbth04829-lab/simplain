package vn.fpoly.simplain.inbound;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import vn.fpoly.simplain.entity.BienTheSanPham;
import vn.fpoly.simplain.repository.BienTheSanPhamRepository;
import vn.fpoly.simplain.repository.SanPhamRepository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DonMuaHangEmailFlowTest {
    @Mock private DonMuaHangRepository donMuaRepository;
    @Mock private NhaCungCapRepository nhaCungCapRepository;
    @Mock private BienTheSanPhamRepository bienTheRepository;
    @Mock private SanPhamRepository sanPhamRepository;
    @Mock private NhaCungCapSkuRepository nhaCungCapSkuRepository;
    @Mock private LanGiaoHangRepository lanGiaoRepository;
    @Mock private LichSuDonMuaHangRepository lichSuRepository;
    @Mock private ChiTietKiemHangRepository kiemHangRepository;
    @Mock private PhieuNhapKhoRepository phieuNhapRepository;
    @Mock private InboundService inboundService;
    @Mock private LichSuBaoGiaService lichSuBaoGiaService;
    @Mock private NhaCungCapEmailService nhaCungCapEmailService;
    @InjectMocks private DonMuaHangService service;

    private DonMuaHang draft;

    @BeforeEach
    void setUp() {
        NhaCungCap nhaCungCap = NhaCungCap.builder().id(7L).maNcc("NCC-07")
                .tenNcc("Xưởng May").email("supplier@example.com")
                .trangThaiHopTac(TrangThaiNhaCungCap.DANG_HOP_TAC).build();
        BienTheSanPham variant = BienTheSanPham.builder().id(12L).maSku("SKU-12").kichHoat(true).build();
        ChiTietDonMuaHang line = ChiTietDonMuaHang.builder().maSku("SKU-12").bienThe(variant)
                .soLuongDat(3).donGiaChot(BigDecimal.ZERO).thanhTien(BigDecimal.ZERO).build();
        draft = DonMuaHang.builder().id(42L).maDon("DMH-TEST-42").nhaCungCap(nhaCungCap)
                .ngayTao(LocalDateTime.now()).trangThai(TrangThaiDonMuaHang.NHAP)
                .chiTietList(new ArrayList<>(List.of(line))).lanGiaoList(new ArrayList<>()).build();
        when(donMuaRepository.findByIdForUpdate(42L)).thenReturn(Optional.of(draft));
    }

    @Test
    void guiYeuCauThanhCongMoiChuyenDonSangChoNccPhanHoi() {
        when(nhaCungCapSkuRepository.existsByNhaCungCapIdAndBienTheId(7L, 12L)).thenReturn(true);
        when(donMuaRepository.save(any(DonMuaHang.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(lichSuRepository.findByDonMuaHangIdOrderByNgayTaoDesc(42L)).thenReturn(List.of());

        doAnswer(invocation -> {
            assertEquals(TrangThaiDonMuaHang.NHAP, draft.getTrangThai());
            return null;
        }).when(nhaCungCapEmailService).guiYeuCau(draft);

        DonMuaHangResponse response = service.chuyenTrangThai(
                42L, TrangThaiDonMuaHang.CHO_NCC_PHAN_HOI, "", 9L, "Nhân viên");

        assertEquals("CHO_NCC_PHAN_HOI", response.trangThai());
        assertEquals(TrangThaiDonMuaHang.CHO_NCC_PHAN_HOI, draft.getTrangThai());
        verify(nhaCungCapEmailService).guiYeuCau(draft);
        verify(donMuaRepository).save(draft);
        ArgumentCaptor<LichSuDonMuaHang> history = ArgumentCaptor.forClass(LichSuDonMuaHang.class);
        verify(lichSuRepository).save(history.capture());
        assertTrue(history.getValue().getGhiChu().contains("Đã gửi yêu cầu nhà cung cấp qua email"));
    }

    @Test
    void guiThatBaiGiữDonOTrangThaiNhap() {
        when(nhaCungCapSkuRepository.existsByNhaCungCapIdAndBienTheId(7L, 12L)).thenReturn(true);
        doThrow(new IllegalStateException("SMTP unavailable")).when(nhaCungCapEmailService).guiYeuCau(draft);

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> service.chuyenTrangThai(
                42L, TrangThaiDonMuaHang.CHO_NCC_PHAN_HOI, "", 9L, "Nhân viên"));

        assertEquals("SMTP unavailable", error.getMessage());
        assertEquals(TrangThaiDonMuaHang.NHAP, draft.getTrangThai());
        verify(donMuaRepository, never()).save(any());
        verify(lichSuRepository, never()).save(any());
    }

    @Test
    void khongGuiLaiNeuDonDaRoiKhoiTrangThaiNhap() {
        draft.setTrangThai(TrangThaiDonMuaHang.CHO_NCC_PHAN_HOI);

        assertThrows(IllegalStateException.class, () -> service.chuyenTrangThai(
                42L, TrangThaiDonMuaHang.CHO_NCC_PHAN_HOI, "", 9L, "Nhân viên"));

        verifyNoInteractions(nhaCungCapEmailService);
        verify(donMuaRepository, never()).save(any());
    }
}
