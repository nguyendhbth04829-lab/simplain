package vn.fpoly.simplain.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ui.ExtendedModelMap;
import vn.fpoly.simplain.entity.DanhMuc;
import vn.fpoly.simplain.service.*;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CuaHangControllerCategoryVisibilityTest {

    @Mock private SanPhamService sanPhamService;
    @Mock private DanhMucService danhMucService;
    @Mock private BoSuuTapService boSuuTapService;
    @Mock private MauSacService mauSacService;
    @Mock private KichThuocService kichThuocService;
    @Mock private KhachHangService khachHangService;
    @Mock private VideoSanPhamService videoSanPhamService;
    @Mock private SanPhamYeuThichService sanPhamYeuThichService;
    @Mock private DanhGiaSanPhamService danhGiaSanPhamService;
    @Mock private LoyaltyHoiVienService loyaltyHoiVienService;
    @Mock private VoucherKhachHangService voucherKhachHangService;
    @Mock private vn.fpoly.simplain.inbound.PhanBoTonKhoService phanBoTonKhoService;

    private CuaHangController controller;

    @BeforeEach
    void setUp() {
        controller = new CuaHangController(
                sanPhamService, danhMucService, boSuuTapService, mauSacService, kichThuocService,
                khachHangService, videoSanPhamService, sanPhamYeuThichService, danhGiaSanPhamService,
                loyaltyHoiVienService, voucherKhachHangService, phanBoTonKhoService);
        when(boSuuTapService.layTatCa()).thenReturn(List.of());
        when(mauSacService.layTatCa()).thenReturn(List.of());
        when(kichThuocService.layTatCa()).thenReturn(List.of());
    }

    @Test
    void directRequestForPausedCategoryReturnsEmptyPageWithoutQueryingProducts() {
        when(danhMucService.layDanhSachHienThiStorefront())
                .thenReturn(List.of(category(1L, null, "Thời trang")));
        DanhMuc pausedCategory = category(2L, 1L, "Nam");
        pausedCategory.setKichHoat(false);
        ExtendedModelMap model = new ExtendedModelMap();

        String view = controller.hienThiCuaHang("", pausedCategory.getId(), null, null, null,
                "", "", "", "noi-bat", 0, 9, mock(HttpServletRequest.class), model);

        assertEquals("khach-hang/cua-hang", view);
        assertEquals(0L, model.get("tongKetQua"));
        assertTrue(((List<?>) model.get("danhSachSanPham")).isEmpty());
        assertEquals("Danh mục này hiện không khả dụng.", model.get("loiLoc"));
        verifyNoInteractions(sanPhamService);
    }

    @Test
    void generalProductListingStillQueriesProductsWithoutACategoryFilter() {
        when(danhMucService.layDanhSachHienThiStorefront())
                .thenReturn(List.of(category(1L, null, "Thời trang")));
        when(sanPhamService.timKiemVaLocStorefront(
                anyString(), isNull(), isNull(), isNull(), isNull(),
                anyString(), isNull(), isNull(), anyString(), anyInt(), anyInt()))
                .thenReturn(org.springframework.data.domain.Page.empty());

        controller.hienThiCuaHang("", null, null, null, null,
                "", "", "", "noi-bat", 0, 9, mock(HttpServletRequest.class), new ExtendedModelMap());

        verify(sanPhamService).timKiemVaLocStorefront(
                eq(""), isNull(), isNull(), isNull(), isNull(), eq(""),
                isNull(), isNull(), eq("noi-bat"), eq(0), eq(9));
    }

    private static DanhMuc category(Long id, Long parentId, String name) {
        return DanhMuc.builder()
                .id(id)
                .maDanhMucCha(parentId)
                .tenDanhMuc(name)
                .duongDanSlug(name.toLowerCase().replace(' ', '-'))
                .thuTuHienThi(0)
                .kichHoat(true)
                .capDo(1)
                .build();
    }
}
