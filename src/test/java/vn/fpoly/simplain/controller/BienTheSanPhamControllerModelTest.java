package vn.fpoly.simplain.controller;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.ui.ExtendedModelMap;
import vn.fpoly.simplain.entity.ThuocTinhBienThe;
import vn.fpoly.simplain.entity.ThuocTinhBienTheGiaTri;
import vn.fpoly.simplain.dto.SkuCatalogOptionView;
import vn.fpoly.simplain.entity.BienTheSanPham;
import vn.fpoly.simplain.entity.SanPham;
import vn.fpoly.simplain.repository.BienTheSanPhamRepository;
import vn.fpoly.simplain.service.BienTheSanPhamService;
import vn.fpoly.simplain.service.KichThuocService;
import vn.fpoly.simplain.service.MauSacService;
import vn.fpoly.simplain.service.SanPhamService;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BienTheSanPhamControllerModelTest {

    @Mock private BienTheSanPhamService bienTheService;
    @Mock private SanPhamService sanPhamService;
    @Mock private MauSacService mauSacService;
    @Mock private KichThuocService kichThuocService;
    @InjectMocks private BienTheSanPhamController controller;

    @Test
    void skuListLoadsActiveCustomDefinitionsAndBatchedCatalogOptionsForFormsAndMatrix() {
        ThuocTinhBienThe material = ThuocTinhBienThe.builder()
                .id(10L).maThuocTinh("material").tenThuocTinh("Chất liệu").kichHoat(true).build();
        ThuocTinhBienTheGiaTri cotton = ThuocTinhBienTheGiaTri.builder()
                .id(20L).thuocTinhBienThe(material).giaTri("Cotton").kichHoat(true).build();
        when(bienTheService.chuanHoaThuocTinhLoc(null)).thenReturn(Map.of());
        BienTheSanPham sku = BienTheSanPham.builder().id(100L).maSanPhamId(7L).build();
        when(bienTheService.layDanhSachPhanTrang(isNull(), eq(7L), eq(List.of()), isNull(),
                eq(PageRequest.of(0, 1, org.springframework.data.domain.Sort.by("id").descending()))))
                .thenReturn(new PageImpl<>(List.of(sku), PageRequest.of(0, 1), 1));
        when(bienTheService.layThuocTinhTuyChonSku()).thenReturn(List.of(material));
        when(bienTheService.layGiaTriTuyChonSku(List.of(material), Map.of()))
                .thenReturn(Map.of(10L, List.of(cotton)));
        when(bienTheService.layThuocTinhTaoSku()).thenReturn(List.of(material));
        when(bienTheService.layGiaTriTaoSku(List.of(material), Map.of()))
                .thenReturn(Map.of(10L, List.of(new SkuCatalogOptionView(cotton, null))));
        SanPham product = SanPham.builder()
                .id(7L).maSanPham("SP-07").tenSanPham("Áo sơ mi").anhDaiDienUrl("/uploads/product.webp")
                .build();
        when(sanPhamService.layTatCaKemAnhDaiDien()).thenReturn(List.of(product));
        when(mauSacService.layTatCa()).thenReturn(List.of());
        when(kichThuocService.layTatCa()).thenReturn(List.of());

        ExtendedModelMap model = new ExtendedModelMap();
        String viewName = controller.hienThi(model, 0, 0, null, 7L, null, null);

        assertEquals("admin/bien-the/hien-thi", viewName);
        BienTheSanPham form = (BienTheSanPham) model.get("bienThe");
        assertEquals(7L, form.getMaSanPhamId());
        assertNull(form.getGiaBan(), "The sale price must remain a manual required entry.");
        assertEquals(java.math.BigDecimal.ZERO, form.getGiaGoc());
        assertEquals(0, form.getSoLuong());
        assertEquals(true, form.getKichHoat(), "New SKU defaults to active while its default stock is positive.");
        assertEquals("/uploads/product.webp", ((List<SanPham>) model.get("listSanPham")).get(0).getAnhDaiDienUrl());
        assertEquals("/uploads/product.webp", sku.getAnhSanPhamUrl(),
                "SKU root thumbnails reuse the existing batched product-image list");
        assertEquals(1, model.get("pageSize"), "Page size is clamped to the supported lower bound.");
        assertEquals(List.of(material), model.get("listThuocTinhTuyChon"));
        assertEquals(List.of(material), model.get("listThuocTinhTaoSku"));
        assertEquals(true, model.get("coNhomThuocTinhTaoSku"));
        assertEquals(List.of(cotton), ((Map<Long, List<ThuocTinhBienTheGiaTri>>)
                model.get("giaTriThuocTinhTuyChon")).get(10L));
    }

    @Test
    void skuListBindsCatalogOptionFiltersWithSkuQueryAndStatus() {
        ThuocTinhBienThe material = ThuocTinhBienThe.builder()
                .id(10L).maThuocTinh("material").tenThuocTinh("Chất liệu").kichHoat(true).build();
        ThuocTinhBienTheGiaTri cotton = ThuocTinhBienTheGiaTri.builder()
                .id(20L).thuocTinhBienThe(material).giaTri("Cotton").kichHoat(true).build();
        Map<String, Long> selected = Map.of("material", 20L);
        when(bienTheService.chuanHoaThuocTinhLoc(List.of(20L))).thenReturn(selected);
        when(bienTheService.layDanhSachPhanTrang("BC-20", 7L, List.of(20L), true, PageRequest.of(1, 10,
                org.springframework.data.domain.Sort.by("id").descending())))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(1, 10), 0));
        when(bienTheService.layThuocTinhTuyChonSku()).thenReturn(List.of());
        when(bienTheService.layGiaTriTuyChonSku(List.of(), Map.of())).thenReturn(Map.of());
        when(bienTheService.layThuocTinhTaoSku()).thenReturn(List.of(material));
        when(bienTheService.layGiaTriTaoSku(List.of(material), selected))
                .thenReturn(Map.of(10L, List.of(new SkuCatalogOptionView(cotton, null))));
        when(sanPhamService.layTatCaKemAnhDaiDien()).thenReturn(List.of());
        when(mauSacService.layTatCa()).thenReturn(List.of());
        when(kichThuocService.layTatCa()).thenReturn(List.of());

        ExtendedModelMap model = new ExtendedModelMap();
        controller.hienThi(model, 1, 20, "BC-20", 7L, List.of(20L), true);

        verify(bienTheService).layDanhSachPhanTrang(eq("BC-20"), eq(7L), eq(List.of(20L)), eq(true), any());
        assertEquals(List.of(20L), model.get("thuocTinhOptionLoc"));
        assertEquals(true, model.get("kichHoatLoc"));
        assertEquals("/admin/bien-the/hien-thi?page=0&size=10&tuKhoa=BC-20&maSanPhamId=7&thuocTinhOptionLoc=20&kichHoat=true",
                model.get("previousPageUrl"));
    }

    @Test
    void statusToggleReturnsJsonAndCallsTheExistingServiceMutation() {
        BienTheSanPham sku = BienTheSanPham.builder()
                .id(12L).maSku("SP-12-BLK-M").kichHoat(true).build();
        when(bienTheService.doiTrangThai(12L)).thenReturn(sku);

        var response = controller.doiTrangThai(12L);

        verify(bienTheService).doiTrangThai(12L);
        assertEquals(200, response.getStatusCode().value());
        assertEquals(Map.of("kichHoat", true, "maSku", "SP-12-BLK-M"), response.getBody());
    }

    @Test
    void catalogOptionFiltersAreAppliedInBothPagedQueryAndCountQuery() throws Exception {
        Query query = BienTheSanPhamRepository.class.getMethod("timKiemPhanTrang",
                String.class, Long.class, List.class, int.class, Boolean.class, Pageable.class)
                .getAnnotation(Query.class);

        assertTrue(query.value().contains("skuAttribute.thuocTinhBienTheGiaTri.id IN :giaTriThuocTinhOptionIds"));
        assertTrue(query.value().contains("= :soGiaTriThuocTinh"));
        assertTrue(query.countQuery().contains("skuAttribute.thuocTinhBienTheGiaTri.id IN :giaTriThuocTinhOptionIds"));
        assertTrue(query.countQuery().contains("= :soGiaTriThuocTinh"));
        assertFalse(query.value().contains("maMauSacId"));
        assertFalse(query.value().contains("maKichThuocId"));
    }

    @Test
    void skuListValidatesAndPropagatesProductReturnUrlAcrossPagination() {
        when(bienTheService.chuanHoaThuocTinhLoc(null)).thenReturn(Map.of());
        when(bienTheService.layDanhSachPhanTrang(isNull(), eq(7L), eq(List.of()), isNull(), any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(1, 6), 0));
        when(bienTheService.layThuocTinhTuyChonSku()).thenReturn(List.of());
        when(bienTheService.layGiaTriTuyChonSku(List.of(), Map.of())).thenReturn(Map.of());
        when(bienTheService.layThuocTinhTaoSku()).thenReturn(List.of());
        when(bienTheService.layGiaTriTaoSku(List.of(), Map.of())).thenReturn(Map.of());
        when(sanPhamService.layTatCaKemAnhDaiDien()).thenReturn(List.of());
        when(mauSacService.layTatCa()).thenReturn(List.of());
        when(kichThuocService.layTatCa()).thenReturn(List.of());

        String validReturn = "/admin/san-pham/hien-thi?page=1&size=10&maDanhMucId=5";
        ExtendedModelMap validModel = new ExtendedModelMap();
        controller.hienThi(validModel, 1, 6, null, 7L, null, null, validReturn);
        assertEquals(validReturn, validModel.get("sanPhamReturnUrl"));
        assertEquals(7L, validModel.get("sanPhamOriginId"));
        assertTrue(String.valueOf(validModel.get("previousPageUrl")).contains("returnUrl="));
        assertTrue(String.valueOf(validModel.get("previousPageUrl")).contains("originSanPhamId=7"));
        assertTrue(String.valueOf(validModel.get("currentSkuListUrl")).contains("originSanPhamId=7"));

        for (String badUrl : List.of("https://evil.test/admin/san-pham/hien-thi", "//evil.test/admin/san-pham/hien-thi", "/admin/don-hang")) {
            assertNull(BienTheSanPhamController.chuanHoaReturnUrlSanPham(badUrl));
            ExtendedModelMap badModel = new ExtendedModelMap();
            controller.hienThi(badModel, 1, 6, null, 7L, null, null, badUrl);
            assertNull(badModel.get("sanPhamReturnUrl"));
        }
    }

    @Test
    void skuBackButtonDropsWhenProductFilterChangesOrClearsAndPreservesAcrossSameProductAddAndDetailView() {
        when(bienTheService.chuanHoaThuocTinhLoc(null)).thenReturn(Map.of());
        when(bienTheService.layDanhSachPhanTrang(any(), any(), eq(List.of()), any(), any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 6), 0));
        when(bienTheService.layThuocTinhTuyChonSku()).thenReturn(List.of());
        when(bienTheService.layGiaTriTuyChonSku(List.of(), Map.of())).thenReturn(Map.of());
        when(bienTheService.layThuocTinhTaoSku()).thenReturn(List.of());
        when(bienTheService.layGiaTriTaoSku(List.of(), Map.of())).thenReturn(Map.of());
        when(sanPhamService.layTatCaKemAnhDaiDien()).thenReturn(List.of());
        when(mauSacService.layTatCa()).thenReturn(List.of());
        when(kichThuocService.layTatCa()).thenReturn(List.of());

        String validReturn = "/admin/san-pham/hien-thi?page=1&size=10&noiBat=true";

        ExtendedModelMap changedProductModel = new ExtendedModelMap();
        controller.hienThi(changedProductModel, 0, 6, "SKU", 8L, null, null, validReturn, 7L);
        assertNull(changedProductModel.get("sanPhamReturnUrl"));
        assertNull(changedProductModel.get("sanPhamOriginId"));

        ExtendedModelMap clearedProductModel = new ExtendedModelMap();
        controller.hienThi(clearedProductModel, 0, 6, null, null, null, null, validReturn, 7L);
        assertNull(clearedProductModel.get("sanPhamReturnUrl"));
        assertNull(clearedProductModel.get("sanPhamOriginId"));

        var bindingResult = org.mockito.Mockito.mock(org.springframework.validation.BindingResult.class);
        var redirectAttributes = new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap();
        when(bindingResult.hasErrors()).thenReturn(false);

        BienTheSanPham sameProductSku = BienTheSanPham.builder()
                .maSanPhamId(7L).maSku("SP07-BLK-M").tenMauSac("Đen").maKichThuoc("M")
                .danhSachHinhAnh(List.of()).build();
        when(bienTheService.them(any(), any(), any())).thenReturn(sameProductSku);
        String sameProductRedirect = controller.add(sameProductSku, bindingResult, null, null,
                new ExtendedModelMap(), redirectAttributes, 0, 6, 3, 7L, validReturn, 7L);
        assertTrue(sameProductRedirect.startsWith("redirect:/admin/bien-the/hien-thi?"));
        assertTrue(sameProductRedirect.contains("maSanPhamId=7"));
        assertTrue(sameProductRedirect.contains("originSanPhamId=7"));
        assertTrue(sameProductRedirect.contains("returnUrl="));

        BienTheSanPham otherProductSku = BienTheSanPham.builder()
                .maSanPhamId(9L).maSku("SP09-WHT-L").tenMauSac("Trắng").maKichThuoc("L")
                .danhSachHinhAnh(List.of()).build();
        when(bienTheService.them(any(), any(), any())).thenReturn(otherProductSku);
        String otherProductRedirect = controller.add(otherProductSku, bindingResult, null, null,
                new ExtendedModelMap(), redirectAttributes, 0, 6, 3, 7L, validReturn, 7L);
        assertEquals("redirect:/admin/bien-the/hien-thi?maSanPhamId=9", otherProductRedirect);

        String validSkuBack = "/admin/bien-the/hien-thi?page=0&size=6&maSanPhamId=7&returnUrl=%2Fadmin%2Fsan-pham%2Fhien-thi&originSanPhamId=7";
        BienTheSanPham sku = BienTheSanPham.builder().id(55L).maSku("SP07-BLK-M").giaTriThuocTinhOptionIds(Map.of()).build();
        when(bienTheService.layTheoId(55L)).thenReturn(sku);
        ExtendedModelMap viewModel = new ExtendedModelMap();
        assertEquals("admin/bien-the/view", controller.view(viewModel, 55L, validSkuBack, redirectAttributes));
        assertEquals(validSkuBack, viewModel.get("skuBackUrl"));

        assertNull(BienTheSanPhamController.chuanHoaReturnUrlBienThe("https://evil.test/admin/bien-the/hien-thi"));
        assertNull(BienTheSanPhamController.chuanHoaReturnUrlBienThe("/admin/san-pham/hien-thi"));
        when(bienTheService.sua(eq(55L), any(), any(), any())).thenReturn(sku);
        assertEquals("redirect:" + validSkuBack, controller.update(sku, bindingResult, null, null,
                validSkuBack, new ExtendedModelMap(), redirectAttributes));
    }
}
