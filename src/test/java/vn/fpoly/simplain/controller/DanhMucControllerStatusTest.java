package vn.fpoly.simplain.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import vn.fpoly.simplain.entity.DanhMuc;
import vn.fpoly.simplain.service.DanhMucService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class DanhMucControllerStatusTest {

    @Mock
    private DanhMucService danhMucService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        LocalValidatorFactoryBean validator = new LocalValidatorFactoryBean();
        validator.afterPropertiesSet();
        mockMvc = MockMvcBuilders.standaloneSetup(new DanhMucController(danhMucService))
                .setValidator(validator)
                .build();
    }

    @Test
    void statusToggleAcceptsJsonAndReturnsTheUpdatedCategoryState() throws Exception {
        when(danhMucService.doiTrangThai(27L)).thenReturn(DanhMuc.builder()
                .id(27L)
                .tenDanhMuc("Áo Polo")
                .kichHoat(false)
                .build());

        mockMvc.perform(post("/admin/danh-muc/api/trang-thai")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":27}
                                """))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.id").value(27))
                .andExpect(jsonPath("$.kichHoat").value(false))
                .andExpect(jsonPath("$.tenDanhMuc").value("Áo Polo"));

        verify(danhMucService).doiTrangThai(27L);
    }

    @Test
    void addDefaultsPriorityToZeroWhenTheModalDoesNotSubmitIt() throws Exception {
        when(danhMucService.them(any(DanhMuc.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        mockMvc.perform(post("/admin/danh-muc/add")
                        .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                        .param("tenDanhMuc", "Danh mục mới")
                        .param("duongDanSlug", "danh-muc-moi"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/danh-muc/hien-thi"));

        ArgumentCaptor<DanhMuc> category = ArgumentCaptor.forClass(DanhMuc.class);
        verify(danhMucService).them(category.capture());
        assertEquals(0, category.getValue().getThuTuHienThi());
    }

    @Test
    void statusToggleReturnsJsonErrorWhenTheServiceRejectsTheChange() throws Exception {
        when(danhMucService.doiTrangThai(27L))
                .thenThrow(new IllegalArgumentException("Không tìm thấy danh mục."));

        mockMvc.perform(post("/admin/danh-muc/api/trang-thai")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"id":27}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Không tìm thấy danh mục."));
    }

    @Test
    void updateJsonAcceptsParentAndReturnsUpdatedDescendantPaths() throws Exception {
        DanhMuc updated = DanhMuc.builder()
                .id(27L).maDanhMucCha(6L).tenDanhMuc("Tên mới").duongDanSlug("ten-moi")
                .thuTuHienThi(3).kichHoat(false).build();
        DanhMuc updatedTree = DanhMuc.builder()
                .id(27L).maDanhMucCha(6L).tenDanhMuc("Tên mới").duongDanSlug("ten-moi")
                .thuTuHienThi(3).kichHoat(false).tenDanhMucCha("Cha mới")
                .capDo(2).duongDanPhanCap("Gốc mới › Tên mới").duongDanSlugPhanCap("goc-moi › ten-moi")
                .danhMucConList(java.util.List.of(DanhMuc.builder()
                         .id(28L).maDanhMucCha(27L).tenDanhMuc("Cháu").duongDanSlug("chau")
                         .thuTuHienThi(0).kichHoat(true).capDo(3)
                         .duongDanPhanCap("Gốc mới › Tên mới › Cháu")
                         .duongDanSlugPhanCap("goc-moi › ten-moi › chau").build()))
                .build();
        when(danhMucService.layTheoId(27L)).thenReturn(updatedTree);
        when(danhMucService.sua(eq(27L), any(DanhMuc.class))).thenReturn(updated);

        mockMvc.perform(post("/admin/danh-muc/api/update")
                        .contentType(MediaType.APPLICATION_JSON)
                        .accept(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "id": 27,
                                  "maDanhMucCha": 6,
                                  "tenDanhMuc": "Tên mới",
                                  "duongDanSlug": "ten-moi",
                                  "thuTuHienThi": 3,
                                  "kichHoat": false
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(27))
                .andExpect(jsonPath("$.tenDanhMuc").value("Tên mới"))
                .andExpect(jsonPath("$.duongDanSlug").value("ten-moi"))
                .andExpect(jsonPath("$.thuTuHienThi").value(3))
                .andExpect(jsonPath("$.kichHoat").value(false))
                .andExpect(jsonPath("$.maDanhMucCha").value(6))
                .andExpect(jsonPath("$.tenDanhMucCha").value("Cha mới"))
                .andExpect(jsonPath("$.parentName").value("Cha mới"))
                .andExpect(jsonPath("$.capDo").value(2))
                .andExpect(jsonPath("$.duongDanPhanCap").value("Gốc mới › Tên mới"))
                .andExpect(jsonPath("$.duongDanSlugPhanCap").value("goc-moi › ten-moi"))
                .andExpect(jsonPath("$.descendantPaths[0].id").value(28))
                .andExpect(jsonPath("$.descendantPaths[0].path").value("Gốc mới › Tên mới › Cháu"))
                .andExpect(jsonPath("$.descendantPaths[0].slugPath").value("goc-moi › ten-moi › chau"))
                .andExpect(jsonPath("$.descendantPaths[0].parentName").value("Tên mới"))
                .andExpect(jsonPath("$.descendantPaths[0].capDo").value(3));

        ArgumentCaptor<DanhMuc> submitted = ArgumentCaptor.forClass(DanhMuc.class);
        verify(danhMucService).sua(eq(27L), submitted.capture());
        assertEquals(6L, submitted.getValue().getMaDanhMucCha());
    }

    @Test
    void updateJsonReturnsHierarchyValidationErrorFromService() throws Exception {
        when(danhMucService.sua(eq(27L), any(DanhMuc.class)))
                .thenThrow(new IllegalArgumentException("Không thể chọn danh mục con làm cha."));

        mockMvc.perform(post("/admin/danh-muc/api/update")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "id": 27,
                                  "maDanhMucCha": 28,
                                  "tenDanhMuc": "Tên mới",
                                  "duongDanSlug": "ten-moi",
                                  "thuTuHienThi": 3,
                                  "kichHoat": true
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Không thể chọn danh mục con làm cha."));
    }

    @Test
    void updateJsonReturnsBeanValidationErrorsWithoutCallingTheService() throws Exception {
        mockMvc.perform(post("/admin/danh-muc/api/update")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "id": 27,
                                  "tenDanhMuc": " ",
                                  "duongDanSlug": "BAD slug",
                                  "thuTuHienThi": -1,
                                  "kichHoat": true
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.tenDanhMuc").exists())
                .andExpect(jsonPath("$.fieldErrors.duongDanSlug").exists())
                .andExpect(jsonPath("$.fieldErrors.thuTuHienThi").exists());

        verifyNoInteractions(danhMucService);
    }
}
