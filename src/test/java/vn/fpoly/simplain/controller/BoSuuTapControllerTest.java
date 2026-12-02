package vn.fpoly.simplain.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import vn.fpoly.simplain.entity.BoSuuTap;
import vn.fpoly.simplain.service.BoSuuTapService;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class BoSuuTapControllerTest {

    @Mock
    private BoSuuTapService boSuuTapService;

    private BoSuuTapController controller;
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        controller = new BoSuuTapController(boSuuTapService);
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(controller)
                .setValidator(validator)
                .build();
    }

    @Test
    void hienThiClampsPageSizeBetweenOneAndTen() {
        when(boSuuTapService.layDanhSachPhanTrang(any(), nullable(Boolean.class), nullable(Boolean.class), nullable(Boolean.class), any(Pageable.class)))
                .thenAnswer(inv -> Page.empty(inv.getArgument(4)));
        when(boSuuTapService.demThongKe()).thenReturn(Map.of());

        ExtendedModelMap smallModel = new ExtendedModelMap();
        controller.hienThi(smallModel, 0, 0, "bst", true);
        ArgumentCaptor<Pageable> smallPage = ArgumentCaptor.forClass(Pageable.class);
        verify(boSuuTapService).layDanhSachPhanTrang(eq("bst"), eq(true), isNull(), isNull(), smallPage.capture());
        assertEquals(1, smallPage.getValue().getPageSize());
        assertEquals(1, smallModel.get("pageSize"));

        ExtendedModelMap largeModel = new ExtendedModelMap();
        controller.hienThi(largeModel, 0, 50, null, null);
        ArgumentCaptor<Pageable> largePage = ArgumentCaptor.forClass(Pageable.class);
        verify(boSuuTapService).layDanhSachPhanTrang(isNull(), isNull(), isNull(), isNull(), largePage.capture());
        assertEquals(10, largePage.getValue().getPageSize());
        assertEquals(10, largeModel.get("pageSize"));
    }

    @Test
    void hienThiForwardsBannerAndProductFiltersAndSetsDangLoc() {
        when(boSuuTapService.layDanhSachPhanTrang(isNull(), isNull(), eq(false), eq(true), any(Pageable.class)))
                .thenAnswer(inv -> Page.empty(inv.getArgument(4)));
        when(boSuuTapService.demThongKe()).thenReturn(Map.of());

        ExtendedModelMap model = new ExtendedModelMap();
        controller.hienThi(model, 0, 10, null, null, false, true);

        verify(boSuuTapService).layDanhSachPhanTrang(isNull(), isNull(), eq(false), eq(true), any(Pageable.class));
        assertEquals(false, model.get("coBannerLoc"));
        assertEquals(true, model.get("coSanPhamLoc"));
        assertEquals(true, model.get("dangLoc"));
    }

    @Test
    void statusToggleApiReturnsUpdatedJsonAndRejectsMissingOrUnknownId() throws Exception {
        when(boSuuTapService.doiTrangThai(7L)).thenReturn(BoSuuTap.builder()
                .id(7L)
                .tenBoSuuTap("BST Thu Đông")
                .duongDanSlug("bst-thu-dong")
                .kichHoat(false)
                .build());

        mockMvc.perform(post("/admin/bo-suu-tap/api/trang-thai")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":7}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(7))
                .andExpect(jsonPath("$.kichHoat").value(false))
                .andExpect(jsonPath("$.tenBoSuuTap").value("BST Thu Đông"));

        mockMvc.perform(post("/admin/bo-suu-tap/api/trang-thai")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").exists());

        when(boSuuTapService.doiTrangThai(99L)).thenThrow(new IllegalArgumentException("Không tìm thấy bộ sưu tập"));
        mockMvc.perform(post("/admin/bo-suu-tap/api/trang-thai")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":99}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Không tìm thấy bộ sưu tập"));
    }

    @Test
    void updateForwardsXoaBannerFlagAndRemoveProductSupportsPost() throws Exception {
        MockMultipartFile emptyFile = new MockMultipartFile("fileBanner", "", "application/octet-stream", new byte[0]);
        when(boSuuTapService.sua(eq(7L), any(BoSuuTap.class), any(), eq(true)))
                .thenReturn(BoSuuTap.builder().id(7L).tenBoSuuTap("BST Updated").duongDanSlug("bst-updated").build());

        mockMvc.perform(multipart("/admin/bo-suu-tap/update")
                        .file(emptyFile)
                        .param("id", "7")
                        .param("tenBoSuuTap", "BST Updated")
                        .param("duongDanSlug", "bst-updated")
                        .param("xoaBanner", "true")
                        .param("kichHoat", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/bo-suu-tap/hien-thi"));

        verify(boSuuTapService).sua(eq(7L), any(BoSuuTap.class), any(), eq(true));

        mockMvc.perform(post("/admin/bo-suu-tap/xoa-san-pham")
                        .param("boSuuTapId", "7")
                        .param("sanPhamId", "15"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/bo-suu-tap/view?id=7"));

        verify(boSuuTapService).xoaSanPhamKhoiBoSuuTap(7L, 15L);
    }

    @Test
    void getAddRedirectsToCollectionListInsteadOfThrowing405() throws Exception {
        mockMvc.perform(get("/admin/bo-suu-tap/add"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/bo-suu-tap/hien-thi"));
    }

    @Test
    void ajaxAddReturnsJsonErrorsWithoutRedirectWhenNameDuplicatesAndRedirectsJsonOnSuccess() throws Exception {
        MockMultipartFile banner = new MockMultipartFile("fileBanner", "banner.png", "image/png", new byte[]{1, 2, 3});
        when(boSuuTapService.them(any(BoSuuTap.class), any()))
                .thenThrow(new IllegalArgumentException("Tên bộ sưu tập [BST Thu Đông] đã tồn tại trên hệ thống!"));

        mockMvc.perform(multipart("/admin/bo-suu-tap/add")
                        .file(banner)
                        .header("X-Requested-With", "XMLHttpRequest")
                        .param("tenBoSuuTap", "BST Thu Đông")
                        .param("duongDanSlug", "bst-thu-dong")
                        .param("kichHoat", "true"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.ok").value(false))
                .andExpect(jsonPath("$.message").value("Tên bộ sưu tập [BST Thu Đông] đã tồn tại trên hệ thống!"));

        reset(boSuuTapService);
        when(boSuuTapService.them(any(BoSuuTap.class), any()))
                .thenReturn(BoSuuTap.builder().id(11L).tenBoSuuTap("BST Mới").duongDanSlug("bst-moi").build());

        mockMvc.perform(multipart("/admin/bo-suu-tap/add")
                        .file(banner)
                        .header("X-Requested-With", "XMLHttpRequest")
                        .param("tenBoSuuTap", "BST Mới")
                        .param("duongDanSlug", "bst-moi")
                        .param("kichHoat", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ok").value(true))
                .andExpect(jsonPath("$.redirectUrl").value("/admin/bo-suu-tap/hien-thi"))
                .andExpect(jsonPath("$.message").value("Thêm mới bộ sưu tập [BST Mới] thành công!"));
    }
}
