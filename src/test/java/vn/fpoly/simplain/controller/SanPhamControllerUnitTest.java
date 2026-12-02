package vn.fpoly.simplain.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import vn.fpoly.simplain.entity.SanPham;
import vn.fpoly.simplain.repository.BoSuuTapRepository;
import vn.fpoly.simplain.repository.ChatLieuRepository;
import vn.fpoly.simplain.repository.FormDangRepository;
import vn.fpoly.simplain.service.DanhMucService;
import vn.fpoly.simplain.service.SanPhamService;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class SanPhamControllerUnitTest {

    @Mock
    private SanPhamService sanPhamService;
    @Mock
    private DanhMucService danhMucService;
    @Mock
    private BoSuuTapRepository boSuuTapRepository;
    @Mock
    private ChatLieuRepository chatLieuRepository;
    @Mock
    private FormDangRepository formDangRepository;

    private SanPhamController controller;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        controller = new SanPhamController(
                sanPhamService,
                danhMucService,
                boSuuTapRepository,
                chatLieuRepository,
                formDangRepository
        );
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setValidator(validator)
                .build();
    }

    @Test
    void hienThiClampsPageSizeBetweenOneAndTenAndTracksDangLoc() {
        when(sanPhamService.layDanhSachPhanTrang(any(), any(), any(), any(), nullable(Boolean.class), nullable(Boolean.class), any(Pageable.class)))
                .thenAnswer(inv -> Page.empty(inv.getArgument(6)));
        when(danhMucService.layTatCa()).thenReturn(List.of());
        when(boSuuTapRepository.findAll(any(Sort.class))).thenReturn(List.of());

        ExtendedModelMap filteredModel = new ExtendedModelMap();
        controller.hienThi(filteredModel, 0, 0, "polo", 3L, null, null, true, true);
        ArgumentCaptor<Pageable> smallPage = ArgumentCaptor.forClass(Pageable.class);
        verify(sanPhamService).layDanhSachPhanTrang(eq("polo"), eq(3L), isNull(), isNull(), eq(true), eq(true), smallPage.capture());
        assertEquals(1, smallPage.getValue().getPageSize());
        assertEquals(1, filteredModel.get("pageSize"));
        assertEquals(true, filteredModel.get("noiBatLoc"));
        assertEquals(true, filteredModel.get("dangLoc"));
        assertEquals("/admin/san-pham/hien-thi?size=1&tuKhoa=polo&maDanhMucId=3&kichHoat=true&noiBat=true",
                filteredModel.get("currentProductListUrl"));

        ExtendedModelMap featuredOnlyModel = new ExtendedModelMap();
        controller.hienThi(featuredOnlyModel, 0, 10, "", null, null, "", null, false);
        assertEquals(false, featuredOnlyModel.get("noiBatLoc"));
        assertEquals(true, featuredOnlyModel.get("dangLoc"));
        assertEquals("/admin/san-pham/hien-thi?size=10&noiBat=false", featuredOnlyModel.get("currentProductListUrl"));

        ExtendedModelMap defaultModel = new ExtendedModelMap();
        controller.hienThi(defaultModel, 0, 40, "   ", null, null, "", null);
        ArgumentCaptor<Pageable> largePage = ArgumentCaptor.forClass(Pageable.class);
        verify(sanPhamService).layDanhSachPhanTrang(eq("   "), isNull(), isNull(), eq(""), isNull(), isNull(), largePage.capture());
        assertEquals(10, largePage.getValue().getPageSize());
        assertEquals(10, defaultModel.get("pageSize"));
        assertEquals(false, defaultModel.get("dangLoc"));
        assertEquals("/admin/san-pham/hien-thi?size=10", defaultModel.get("currentProductListUrl"));
    }

    @Test
    void statusToggleApiReturnsUpdatedJsonAndRejectsMissingOrUnknownId() throws Exception {
        when(sanPhamService.doiTrangThai(5L)).thenReturn(SanPham.builder()
                .id(5L)
                .tenSanPham("Áo Polo Excool")
                .kichHoat(false)
                .build());

        mockMvc.perform(post("/admin/san-pham/api/trang-thai")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":5}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(5))
                .andExpect(jsonPath("$.kichHoat").value(false))
                .andExpect(jsonPath("$.tenSanPham").value("Áo Polo Excool"))
                .andExpect(jsonPath("$.statusLabel").value("Ngưng bán"));

        mockMvc.perform(post("/admin/san-pham/api/trang-thai")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").exists());

        when(sanPhamService.doiTrangThai(999L)).thenThrow(new IllegalArgumentException("Không tìm thấy sản phẩm"));
        mockMvc.perform(post("/admin/san-pham/api/trang-thai")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":999}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Không tìm thấy sản phẩm"));
    }

    @Test
    void getAddRedirectsToProductListInsteadOf405() throws Exception {
        mockMvc.perform(get("/admin/san-pham/add"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/san-pham/hien-thi"));
    }

    @Test
    void ajaxAddReturnsFieldErrorsDuplicateMessageAndSuccessWithImages() throws Exception {
        mockMvc.perform(multipart("/admin/san-pham/add")
                        .header("X-Requested-With", "XMLHttpRequest")
                        .param("maSanPham", "SP-AJAX-01")
                        .param("tenSanPham", "")
                        .param("duongDanSlug", "sp-ajax-01")
                        .param("giaCoBan", "299000")
                        .param("maDanhMucId", "1")
                        .param("moTaChiTiet", "Mô tả đầy đủ trên 10 ký tự"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.ok").value(false))
                .andExpect(jsonPath("$.fieldErrors.tenSanPham").exists());

        when(sanPhamService.them(any(SanPham.class)))
                .thenThrow(new IllegalArgumentException("Mã sản phẩm [SP-AJAX-01] đã tồn tại!"));

        mockMvc.perform(multipart("/admin/san-pham/add")
                        .header("X-Requested-With", "XMLHttpRequest")
                        .param("maSanPham", "SP-AJAX-01")
                        .param("tenSanPham", "Áo Polo Ajax")
                        .param("duongDanSlug", "ao-polo-ajax")
                        .param("giaCoBan", "299000")
                        .param("maDanhMucId", "1")
                        .param("moTaChiTiet", "Mô tả đầy đủ trên 10 ký tự"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.ok").value(false))
                .andExpect(jsonPath("$.message").value("Mã sản phẩm [SP-AJAX-01] đã tồn tại!"));

        reset(sanPhamService);
        MockMultipartFile firstFile = new MockMultipartFile("filesAnh", "cover.png", "image/png", new byte[]{1, 2, 3});
        MockMultipartFile secondFile = new MockMultipartFile("filesAnh", "detail.png", "image/png", new byte[]{4, 5, 6});
        when(sanPhamService.them(any(SanPham.class))).thenReturn(SanPham.builder()
                .id(42L)
                .maSanPham("SP-AJAX-02")
                .tenSanPham("Áo Polo Ajax Mới")
                .build());

        mockMvc.perform(multipart("/admin/san-pham/add")
                        .file(firstFile)
                        .file(secondFile)
                        .header("X-Requested-With", "XMLHttpRequest")
                        .param("maSanPham", "SP-AJAX-02")
                        .param("tenSanPham", "Áo Polo Ajax Mới")
                        .param("duongDanSlug", "ao-polo-ajax-moi")
                        .param("maDanhMucId", "1")
                        .param("moTaChiTiet", "Mô tả đầy đủ trên 10 ký tự")
                        .param("duongDanAnhUrl", "https://cdn.example.com/p2.jpg"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true))
                .andExpect(jsonPath("$.redirectUrl").value("/admin/san-pham/hien-thi"));

        verify(sanPhamService).luuDanhSachHinhAnhSanPham(eq(42L), any(), eq("https://cdn.example.com/p2.jpg"));
    }

    @Test
    void stepTwoDuplicateCheckApiReturnsOkOrFieldErrors() throws Exception {
        when(sanPhamService.kiemTraTrungThongTin("SP-NEW", "Áo Mới", "ao-moi")).thenReturn(java.util.Map.of());
        mockMvc.perform(post("/admin/san-pham/api/kiem-tra-buoc-2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"maSanPham":"SP-NEW","tenSanPham":"Áo Mới","duongDanSlug":"ao-moi"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true));

        when(sanPhamService.kiemTraTrungThongTin("SP-01", "Áo Cũ", "ao-cu"))
                .thenReturn(java.util.Map.of("maSanPham", "Mã sản phẩm [SP-01] đã tồn tại trên hệ thống!"));
        mockMvc.perform(post("/admin/san-pham/api/kiem-tra-buoc-2")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"maSanPham":"SP-01","tenSanPham":"Áo Cũ","duongDanSlug":"ao-cu"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.ok").value(false))
                .andExpect(jsonPath("$.fieldErrors.maSanPham").value("Mã sản phẩm [SP-01] đã tồn tại trên hệ thống!"));
    }

    @Test
    void updateReloadsProductImagesAndMetadataWhenValidationOrServiceFails() throws Exception {
        var persisted = SanPham.builder()
                .id(7L)
                .maSanPham("SP-07")
                .tenSanPham("Áo Thun 07")
                .duongDanSlug("ao-thun-07")
                .maDanhMucId(1L)
                .giaCoBan(new java.math.BigDecimal("199000"))
                .soBienThe(3L)
                .moTaChiTiet("Mô tả đầy đủ trên 10 ký tự")
                .build();
        var cover = vn.fpoly.simplain.entity.HinhAnh.builder().id(11L).duongDanAnh("/img/cover.jpg").laAnhDaiDien(true).build();
        var extra = vn.fpoly.simplain.entity.HinhAnh.builder().id(12L).duongDanAnh("/img/extra.jpg").laAnhDaiDien(false).build();

        when(sanPhamService.layAnhDaiDienSanPham(7L)).thenReturn(cover);
        when(sanPhamService.layDanhSachAnhPhuSanPham(7L)).thenReturn(List.of(extra));
        when(sanPhamService.layDanhSachHinhAnhSanPham(7L)).thenReturn(List.of(cover, extra));
        when(sanPhamService.layTheoId(7L)).thenReturn(persisted);
        when(danhMucService.layTatCa()).thenReturn(List.of());
        when(boSuuTapRepository.findAll(any(Sort.class))).thenReturn(List.of());

        mockMvc.perform(post("/admin/san-pham/update")
                        .param("id", "7")
                        .param("maSanPham", "S")
                        .param("tenSanPham", "Áo Thun 07")
                        .param("duongDanSlug", "ao-thun-07")
                        .param("maDanhMucId", "1")
                        .param("moTaChiTiet", "Mô tả đầy đủ trên 10 ký tự"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/san-pham/view"))
                .andExpect(model().attribute("anhDaiDien", cover))
                .andExpect(model().attribute("danhSachAnhPhu", List.of(extra)))
                .andExpect(model().attribute("danhSachHinhAnh", List.of(cover, extra)));

        when(sanPhamService.sua(eq(7L), any(SanPham.class)))
                .thenThrow(new IllegalArgumentException("Tên sản phẩm đã tồn tại!"));
        mockMvc.perform(post("/admin/san-pham/update")
                        .param("id", "7")
                        .param("maSanPham", "SP-07")
                        .param("tenSanPham", "Áo Thun Trùng")
                        .param("duongDanSlug", "ao-thun-07")
                        .param("maDanhMucId", "1")
                        .param("moTaChiTiet", "Mô tả đầy đủ trên 10 ký tự"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/san-pham/view"))
                .andExpect(model().attribute("thongBaoLoi", "Tên sản phẩm đã tồn tại!"))
                .andExpect(model().attribute("danhSachHinhAnh", List.of(cover, extra)));
    }

    @Test
    void featuredToggleApiReturnsUpdatedJsonAndRejectsMissingOrUnknownId() throws Exception {
        when(sanPhamService.doiNoiBat(9L)).thenReturn(SanPham.builder()
                .id(9L)
                .tenSanPham("Áo Thun Nổi Bật")
                .noiBat(true)
                .build());
        when(sanPhamService.demSanPhamNoiBat()).thenReturn(14L);

        mockMvc.perform(post("/admin/san-pham/api/noi-bat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":9}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(9))
                .andExpect(jsonPath("$.tenSanPham").value("Áo Thun Nổi Bật"))
                .andExpect(jsonPath("$.noiBat").value(true))
                .andExpect(jsonPath("$.sanPhamNoiBat").value(14));

        mockMvc.perform(post("/admin/san-pham/api/noi-bat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").exists());

        when(sanPhamService.doiNoiBat(404L)).thenThrow(new IllegalArgumentException("Không tìm thấy sản phẩm"));
        mockMvc.perform(post("/admin/san-pham/api/noi-bat")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":404}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Không tìm thấy sản phẩm"));
    }

    @Test
    void updateSavesNewUploadedFilesAndUrlsAlongWithProductFields() throws Exception {
        MockMultipartFile file = new MockMultipartFile("filesAnh", "new-img.png", "image/png", new byte[]{1, 2, 3});
        when(sanPhamService.sua(eq(15L), any(SanPham.class))).thenReturn(SanPham.builder()
                .id(15L)
                .maSanPham("SP-15")
                .tenSanPham("Áo Sơ Mi Mới")
                .build());

        mockMvc.perform(multipart("/admin/san-pham/update")
                        .file(file)
                        .param("id", "15")
                        .param("maSanPham", "SP-15")
                        .param("tenSanPham", "Áo Sơ Mi Mới")
                        .param("duongDanSlug", "ao-so-mi-moi")
                        .param("maDanhMucId", "2")
                        .param("moTaChiTiet", "Mô tả chi tiết trên 10 ký tự")
                        .param("duongDanAnhUrl", "https://cdn.example.com/extra.jpg"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/san-pham/hien-thi"));

        verify(sanPhamService).sua(eq(15L), any(SanPham.class));
        verify(sanPhamService).luuDanhSachHinhAnhSanPham(eq(15L), any(), eq("https://cdn.example.com/extra.jpg"));
    }

    @Test
    void viewAndUpdatePreserveSafeReturnUrlAndRejectExternalRedirects() throws Exception {
        var product = SanPham.builder()
                .id(7L)
                .maSanPham("SP-07")
                .tenSanPham("Áo Thun 07")
                .duongDanSlug("ao-thun-07")
                .maDanhMucId(1L)
                .moTaChiTiet("Mô tả đầy đủ trên 10 ký tự")
                .build();
        when(sanPhamService.layTheoId(7L)).thenReturn(product);
        when(danhMucService.layTatCa()).thenReturn(List.of());
        when(boSuuTapRepository.findAll(any(Sort.class))).thenReturn(List.of());
        when(sanPhamService.layDanhSachHinhAnhSanPham(7L)).thenReturn(List.of());

        String safeReturn = "/admin/san-pham/hien-thi?page=1&size=8&tuKhoa=polo";
        mockMvc.perform(get("/admin/san-pham/view")
                        .param("id", "7")
                        .param("returnUrl", safeReturn))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/san-pham/view"))
                .andExpect(model().attribute("sanPhamReturnUrl", safeReturn))
                .andExpect(model().attribute("currentProductViewUrl",
                        "/admin/san-pham/view?id=7&returnUrl=%2Fadmin%2Fsan-pham%2Fhien-thi%3Fpage%3D1%26size%3D8%26tuKhoa%3Dpolo"));

        mockMvc.perform(get("/admin/san-pham/view")
                        .param("id", "7")
                        .param("returnUrl", "https://evil.test/admin/san-pham/hien-thi"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("sanPhamReturnUrl", org.hamcrest.Matchers.nullValue()))
                .andExpect(model().attribute("currentProductViewUrl", "/admin/san-pham/view?id=7"));

        when(sanPhamService.sua(eq(7L), any(SanPham.class))).thenReturn(product);
        mockMvc.perform(post("/admin/san-pham/update")
                        .param("id", "7")
                        .param("maSanPham", "SP-07")
                        .param("tenSanPham", "Áo Thun 07")
                        .param("duongDanSlug", "ao-thun-07")
                        .param("maDanhMucId", "1")
                        .param("moTaChiTiet", "Mô tả đầy đủ trên 10 ký tự")
                        .param("returnUrl", safeReturn))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(safeReturn));

        mockMvc.perform(post("/admin/san-pham/update")
                        .param("id", "7")
                        .param("maSanPham", "SP-07")
                        .param("tenSanPham", "Áo Thun 07")
                        .param("duongDanSlug", "ao-thun-07")
                        .param("maDanhMucId", "1")
                        .param("moTaChiTiet", "Mô tả đầy đủ trên 10 ký tự")
                        .param("returnUrl", "//evil.test/admin/san-pham/hien-thi"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/san-pham/hien-thi"));
    }

    @Test
    void bulkActionPreservesSafeReturnUrlAndAddErrorMarksReopenFlag() throws Exception {
        when(sanPhamService.layTheoId(5L)).thenReturn(SanPham.builder().id(5L).kichHoat(false).build());
        String safeReturn = "/admin/san-pham/hien-thi?size=8&noiBat=true";

        mockMvc.perform(post("/admin/san-pham/thao-tac-hang-loat")
                        .param("ids", "5")
                        .param("hanhDong", "KICH_HOAT")
                        .param("returnUrl", safeReturn))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl(safeReturn));

        mockMvc.perform(post("/admin/san-pham/thao-tac-hang-loat")
                        .param("hanhDong", "")
                        .param("returnUrl", "https://evil.test/admin/san-pham/hien-thi"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/san-pham/hien-thi"));

        when(sanPhamService.layDanhSachPhanTrang(any(), any(), any(), any(), nullable(Boolean.class), nullable(Boolean.class), any(Pageable.class)))
                .thenReturn(Page.empty());
        when(danhMucService.layTatCa()).thenReturn(List.of());
        when(boSuuTapRepository.findAll(any(Sort.class))).thenReturn(List.of());

        mockMvc.perform(post("/admin/san-pham/add")
                        .param("maSanPham", "S")
                        .param("tenSanPham", ""))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/san-pham/hien-thi"))
                .andExpect(model().attribute("moModalThemSanPham", true));
    }
}
