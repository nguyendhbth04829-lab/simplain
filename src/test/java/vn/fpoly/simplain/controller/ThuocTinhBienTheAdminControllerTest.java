package vn.fpoly.simplain.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import vn.fpoly.simplain.dto.ThuocTinhBienTheAdminView;
import vn.fpoly.simplain.dto.ThuocTinhBienTheGiaTriForm;
import vn.fpoly.simplain.entity.ThuocTinhBienThe;
import vn.fpoly.simplain.entity.ThuocTinhBienTheGiaTri;
import vn.fpoly.simplain.service.ThuocTinhBienTheGiaTriService;
import vn.fpoly.simplain.service.ThuocTinhBienTheService;

import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@ExtendWith(MockitoExtension.class)
class ThuocTinhBienTheAdminControllerTest {

    @Mock
    private ThuocTinhBienTheService service;

    @Mock
    private ThuocTinhBienTheGiaTriService valueService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(
                new ThuocTinhBienTheAdminController(service, valueService)).build();
    }

    @Test
    void pageListsCatalogAndUsesAdminCenterTemplate() throws Exception {
        ThuocTinhBienThe first = definition(1L, "colorLabel", "Color label", 10);
        ThuocTinhBienTheAdminView view = new ThuocTinhBienTheAdminView(first, 2);
        when(service.layDanhSachAdmin()).thenReturn(List.of(view));

        mockMvc.perform(get("/admin/thuoc-tinh-bien-the"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/thuoc-tinh-bien-the/index"))
                .andExpect(model().attribute("danhSachThuocTinh", List.of(view)))
                .andExpect(model().attribute("dangSua", false))
                .andExpect(model().attribute("formMo", false))
                .andExpect(model().attribute("activeTab", "definitions"));
    }

    @Test
    void valuesTabKeepsSelectedParentAndFiltersAcrossPageState() throws Exception {
        ThuocTinhBienThe item = definition(7L, "material", "Material", 30);
        when(service.layDanhSachAdmin()).thenReturn(List.of(new ThuocTinhBienTheAdminView(item, 0)));
        PageRequest pageable = PageRequest.of(2, 10);
        when(valueService.layDanhSachPhanTrang(7L, "inactive", "cotton", pageable))
                .thenReturn(new PageImpl<>(List.of(), pageable, 25));
        when(valueService.demSoSkuSuDung(List.of())).thenReturn(Map.of());

        mockMvc.perform(get("/admin/thuoc-tinh-bien-the")
                        .param("tab", "values")
                        .param("thuocTinhId", "7")
                        .param("valueStatus", "inactive")
                        .param("q", "cotton")
                        .param("page", "2"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/thuoc-tinh-bien-the/index"))
                .andExpect(model().attribute("activeTab", "values"))
                .andExpect(model().attribute("selectedAttribute", item))
                .andExpect(model().attribute("valueStatus", "inactive"))
                .andExpect(model().attribute("valueQuery", "cotton"))
                .andExpect(model().attribute("valuePage", 2))
                .andExpect(model().attribute("valueTotalPages", 3))
                .andExpect(model().attribute("valueTotalCount", 25L));

        verify(valueService).layDanhSachPhanTrang(7L, "inactive", "cotton", pageable);
    }

    @Test
    void valuesTabDefaultsToFirstActiveParentAndShowsItsValues() throws Exception {
        ThuocTinhBienThe item = definition(7L, "material", "Material", 30);
        ThuocTinhBienTheGiaTri value = value(8L, item, "Cotton", true);
        when(service.layDanhSachAdmin()).thenReturn(List.of(new ThuocTinhBienTheAdminView(item, 0)));
        PageRequest pageable = PageRequest.of(0, 10);
        when(valueService.layDanhSachPhanTrang(7L, "all", "", pageable))
                .thenReturn(new PageImpl<>(List.of(value), pageable, 1));
        when(valueService.demSoSkuSuDung(List.of(value))).thenReturn(Map.of());

        mockMvc.perform(get("/admin/thuoc-tinh-bien-the").param("tab", "values"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("selectedAttributeId", 7L))
                .andExpect(model().attribute("danhSachGiaTri", List.of(value)))
                .andExpect(model().attribute("valueSkuUsage", Map.of(8L, 0L)));
    }

    @Test
    void creatingValueRedirectsBackToTheSelectedParentAndCurrentFilters() throws Exception {
        ThuocTinhBienThe item = definition(7L, "material", "Material", 30);
        when(valueService.them(eq(7L), any(ThuocTinhBienTheGiaTriForm.class)))
                .thenAnswer(invocation -> value(8L, item,
                        invocation.<ThuocTinhBienTheGiaTriForm>getArgument(1).getGiaTri(), true));

        mockMvc.perform(post("/admin/thuoc-tinh-bien-the/gia-tri/tao")
                        .param("thuocTinhId", "7")
                        .param("valueStatus", "inactive")
                        .param("q", "cotton")
                        .param("page", "2")
                        .param("giaTri", "Cotton")
                        .param("thuTu", "5")
                        .param("kichHoat", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", containsString("tab=values")))
                .andExpect(header().string("Location", containsString("thuocTinhId=7")))
                .andExpect(header().string("Location", containsString("valueStatus=inactive")))
                .andExpect(header().string("Location", containsString("q=cotton")))
                .andExpect(header().string("Location", containsString("page=2")));
    }

    @Test
    void togglingValueStatusRedirectsWithTheCurrentPageAndFilters() throws Exception {
        when(valueService.ngungSuDung(7L, 8L)).thenReturn(
                value(8L, definition(7L, "material", "Material", 30), "Cotton", false));

        mockMvc.perform(post("/admin/thuoc-tinh-bien-the/gia-tri/8/ngung")
                        .param("thuocTinhId", "7")
                        .param("valueStatus", "active")
                        .param("q", "cotton")
                        .param("page", "2"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", containsString("thuocTinhId=7")))
                .andExpect(header().string("Location", containsString("valueStatus=active")))
                .andExpect(header().string("Location", containsString("q=cotton")))
                .andExpect(header().string("Location", containsString("page=2")));

        verify(valueService).ngungSuDung(7L, 8L);
    }

    @Test
    void editingValueCannotSwitchItsParentAndKeepsEditModalOpenOnError() throws Exception {
        when(valueService.sua(eq(7L), eq(8L), any(ThuocTinhBienTheGiaTriForm.class)))
                .thenThrow(new IllegalArgumentException("Giá trị không thuộc thuộc tính đã chọn."));
        when(service.layDanhSachAdmin())
                .thenReturn(List.of(new ThuocTinhBienTheAdminView(definition(7L, "material", "Material", 30), 0)));
        PageRequest pageable = PageRequest.of(0, 10);
        when(valueService.layDanhSachPhanTrang(7L, "all", "", pageable))
                .thenReturn(new PageImpl<>(List.of(), pageable, 0));
        when(valueService.demSoSkuSuDung(List.of())).thenReturn(Map.of());

        mockMvc.perform(post("/admin/thuoc-tinh-bien-the/gia-tri/sua/8")
                        .param("thuocTinhId", "7")
                        .param("giaTri", "Cotton")
                        .param("thuTu", "0")
                        .param("kichHoat", "true"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/thuoc-tinh-bien-the/index"))
                .andExpect(model().attribute("activeTab", "values"))
                .andExpect(model().attribute("valueDangSua", true))
                .andExpect(model().attribute("editValueId", 8L))
                .andExpect(model().attribute("thongBaoLoi", "Giá trị không thuộc thuộc tính đã chọn."));
    }

    @Test
    void editPageOpensThePrefilledFormDialog() throws Exception {
        ThuocTinhBienThe item = definition(7L, "material", "Material", 30);
        when(service.layDanhSachAdmin()).thenReturn(List.of(new ThuocTinhBienTheAdminView(item, 0)));

        mockMvc.perform(get("/admin/thuoc-tinh-bien-the").param("editId", "7"))
                .andExpect(status().isOk())
                .andExpect(model().attribute("form", item))
                .andExpect(model().attribute("dangSua", true))
                .andExpect(model().attribute("formMo", true));
    }

    @Test
    void validCreateRedirectsWithSuccessMessage() throws Exception {
        ThuocTinhBienThe saved = definition(7L, "material", "Material", 30);
        when(service.them(any(ThuocTinhBienThe.class))).thenReturn(saved);

        mockMvc.perform(post("/admin/thuoc-tinh-bien-the/tao")
                        .param("maThuocTinh", "material")
                        .param("tenThuocTinh", "Material"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/thuoc-tinh-bien-the"))
                .andExpect(flash().attribute("thongBaoThanhCong", containsString("Material")));

        verify(service).them(any(ThuocTinhBienThe.class));
    }

    @Test
    void createAcceptsAnOmittedCodeForServerSideGeneration() throws Exception {
        when(service.them(any(ThuocTinhBienThe.class))).thenAnswer(invocation -> {
            ThuocTinhBienThe form = invocation.getArgument(0);
            form.setMaThuocTinh("chat_lieu");
            return form;
        });

        mockMvc.perform(post("/admin/thuoc-tinh-bien-the/tao")
                        .param("maThuocTinh", "")
                        .param("tenThuocTinh", "Chất liệu"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/thuoc-tinh-bien-the"));

        verify(service).them(argThat(form -> "chat_lieu".equals(form.getMaThuocTinh())));
    }

    @Test
    void invalidCreateShowsFieldValidationErrors() throws Exception {
        when(service.layDanhSachAdmin()).thenReturn(List.of());

        mockMvc.perform(post("/admin/thuoc-tinh-bien-the/tao")
                        .param("maThuocTinh", "not valid")
                        .param("tenThuocTinh", ""))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/thuoc-tinh-bien-the/index"))
                .andExpect(model().attributeHasFieldErrors("form", "maThuocTinh", "tenThuocTinh"))
                .andExpect(model().attribute("formMo", true));

        verify(service, never()).them(any());
    }

    @Test
    void omittedCodeDoesNotMakeBlankNameValid() throws Exception {
        when(service.layDanhSachAdmin()).thenReturn(List.of());

        mockMvc.perform(post("/admin/thuoc-tinh-bien-the/tao")
                        .param("tenThuocTinh", "   "))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/thuoc-tinh-bien-the/index"))
                .andExpect(model().attributeHasFieldErrors("form", "tenThuocTinh"))
                .andExpect(model().attribute("formMo", true));

        verify(service, never()).them(any());
    }

    @Test
    void duplicateCodeShowsServiceErrorAndKeepsForm() throws Exception {
        when(service.them(any(ThuocTinhBienThe.class))).thenThrow(new IllegalArgumentException("Mã thuộc tính đã tồn tại."));
        when(service.layDanhSachAdmin()).thenReturn(List.of());

        mockMvc.perform(post("/admin/thuoc-tinh-bien-the/tao")
                        .param("maThuocTinh", "material")
                        .param("tenThuocTinh", "Material"))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasErrors("form"))
                .andExpect(model().attribute("thongBaoLoi", "Mã thuộc tính đã tồn tại."));
    }

    @Test
    void validEditRedirectsAfterSavingTheExistingDefinition() throws Exception {
        ThuocTinhBienThe saved = definition(7L, "material", "Cotton", 35);
        when(service.sua(eq(7L), any(ThuocTinhBienThe.class))).thenReturn(saved);

        mockMvc.perform(post("/admin/thuoc-tinh-bien-the/sua/7")
                        .param("maThuocTinh", "material")
                        .param("tenThuocTinh", "Cotton")
                        .param("kichHoat", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/thuoc-tinh-bien-the"))
                .andExpect(flash().attribute("thongBaoThanhCong", containsString("Cotton")));

        verify(service).sua(eq(7L), any(ThuocTinhBienThe.class));
    }

    @Test
    void editRejectsBlankCodeThroughTheService() throws Exception {
        when(service.sua(eq(7L), any(ThuocTinhBienThe.class)))
                .thenThrow(new IllegalArgumentException("Mã thuộc tính không được để trống khi cập nhật."));
        when(service.layDanhSachAdmin()).thenReturn(List.of());

        mockMvc.perform(post("/admin/thuoc-tinh-bien-the/sua/7")
                        .param("maThuocTinh", "")
                        .param("tenThuocTinh", "Cotton")
                        .param("kichHoat", "true"))
                .andExpect(status().isOk())
                .andExpect(model().attributeHasErrors("form"))
                .andExpect(model().attribute("thongBaoLoi",
                        "Mã thuộc tính không được để trống khi cập nhật."));

        verify(service).sua(eq(7L), any(ThuocTinhBienThe.class));
    }

    @Test
    void disableAndRestoreArePostActions() throws Exception {
        when(service.ngungSuDung(3L)).thenReturn(definition(3L, "material", "Material", 0));
        when(service.kichHoatLai(3L)).thenReturn(definition(3L, "material", "Material", 0));

        mockMvc.perform(post("/admin/thuoc-tinh-bien-the/3/ngung"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("thongBaoThanhCong"));
        mockMvc.perform(post("/admin/thuoc-tinh-bien-the/3/kich-hoat"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("thongBaoThanhCong"));

        verify(service).ngungSuDung(3L);
        verify(service).kichHoatLai(3L);
    }

    @Test
    void reorderPostDelegatesTheDisplayedOrderAndRedirectsWithSuccess() throws Exception {
        mockMvc.perform(post("/admin/thuoc-tinh-bien-the/sap-xep")
                        .param("ids", "3", "1", "2"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/thuoc-tinh-bien-the"))
                .andExpect(flash().attributeExists("thongBaoThanhCong"));

        verify(service).sapXep(List.of(3L, 1L, 2L));
    }

    @Test
    void invalidReorderRedirectsWithAnError() throws Exception {
        doThrow(new IllegalArgumentException("Danh sách thuộc tính đã thay đổi."))
                .when(service).sapXep(List.of(1L, 2L));

        mockMvc.perform(post("/admin/thuoc-tinh-bien-the/sap-xep")
                        .param("ids", "1", "2"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin/thuoc-tinh-bien-the"))
                .andExpect(flash().attribute("thongBaoLoi", "Danh sách thuộc tính đã thay đổi."));
    }

    @Test
    void missingReorderIdsRedirectWithValidationError() throws Exception {
        doThrow(new IllegalArgumentException("Danh sách thứ tự không hợp lệ."))
                .when(service).sapXep(null);

        mockMvc.perform(post("/admin/thuoc-tinh-bien-the/sap-xep"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attribute("thongBaoLoi", "Danh sách thứ tự không hợp lệ."));
    }

    private static ThuocTinhBienThe definition(Long id, String code, String name, int order) {
        return ThuocTinhBienThe.builder()
                .id(id)
                .maThuocTinh(code)
                .tenThuocTinh(name)
                .loaiThuocTinh("GENERAL")
                .kichHoat(true)
                .batBuoc(false)
                .anhHuongHinhAnh(false)
                .thuTu(order)
                .build();
    }

    private static ThuocTinhBienTheGiaTri value(Long id, ThuocTinhBienThe definition, String name, boolean active) {
        return ThuocTinhBienTheGiaTri.builder()
                .id(id)
                .thuocTinhBienThe(definition)
                .giaTri(name)
                .giaTriChuan(name.toLowerCase())
                .thuTu(0)
                .kichHoat(active)
                .build();
    }
}
