package vn.fpoly.simplain.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import vn.fpoly.simplain.dto.ThuocTinhBienTheAdminView;
import vn.fpoly.simplain.entity.ThuocTinhBienThe;
import vn.fpoly.simplain.repository.ThuocTinhBienTheRepository;
import vn.fpoly.simplain.repository.ThuocTinhBienTheRepository.AttributeProductCount;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ThuocTinhBienTheServiceTest {
    @Mock private ThuocTinhBienTheRepository definitionRepository;
    @InjectMocks private ThuocTinhBienTheService service;

    @Test
    void creatingRequiredAttributeDoesNotRequireExistingSkusToHaveValues() {
        ThuocTinhBienThe request = definition(null, true, true);
        ThuocTinhBienThe saved = definition(2L, true, true);
        when(definitionRepository.save(request)).thenReturn(saved);

        assertSame(saved, service.them(request));
        verify(definitionRepository).save(request);
    }

    @Test
    void editingNonLegacyAttributePreservesRequiredMetadataNotShownInTheForm() {
        ThuocTinhBienThe current = definition(1L, false, false);
        current.setLoaiThuocTinh("CUSTOM_KIND");
        current.setThuTu(70);
        when(definitionRepository.findById(1L)).thenReturn(Optional.of(current));
        when(definitionRepository.save(current)).thenReturn(current);

        ThuocTinhBienThe result = service.sua(1L, definition(null, true, true));

        assertFalse(result.getBatBuoc());
        assertTrue(result.getKichHoat());
        assertEquals("CUSTOM_KIND", result.getLoaiThuocTinh());
        assertEquals(70, result.getThuTu());
        verify(definitionRepository).save(current);
    }

    @Test
    void createGeneratesVietnameseSnakeCaseCodeWhenOmitted() {
        ThuocTinhBienThe request = definition(null, "", false, true);
        request.setTenThuocTinh("Chất liệu đồ uống");
        when(definitionRepository.save(request)).thenReturn(request);

        ThuocTinhBienThe result = service.them(request);

        assertEquals("chat_lieu_do_uong", result.getMaThuocTinh());
        assertEquals("GENERAL", result.getLoaiThuocTinh());
        assertEquals(0, result.getThuTu());
        verify(definitionRepository).existsByMaThuocTinhIgnoreCase("chat_lieu_do_uong");
    }

    @Test
    void generatedCodeAddsUniqueSuffixAndStaysWithinTheCodeLimit() {
        ThuocTinhBienThe request = definition(null, "", false, true);
        request.setTenThuocTinh("1 " + "Chất liệu ".repeat(12));
        when(definitionRepository.existsByMaThuocTinhIgnoreCase(anyString())).thenReturn(true, false);
        when(definitionRepository.save(request)).thenReturn(request);

        ThuocTinhBienThe result = service.them(request);

        assertTrue(result.getMaThuocTinh().matches("[A-Za-z][A-Za-z0-9_-]{0,79}"));
        assertTrue(result.getMaThuocTinh().length() <= 80);
        assertTrue(result.getMaThuocTinh().startsWith("attribute_1_chat_lieu"));
        assertTrue(result.getMaThuocTinh().endsWith("_2"));
    }

    @Test
    void generatedCodeFallsBackWhenTheNameHasNoAsciiLettersOrDigits() {
        ThuocTinhBienThe request = definition(null, "", false, true);
        request.setTenThuocTinh("!!!");
        when(definitionRepository.save(request)).thenReturn(request);

        assertEquals("attribute", service.them(request).getMaThuocTinh());
    }

    @Test
    void createRejectsBlankNameInsteadOfUsingAFallbackCode() {
        ThuocTinhBienThe request = definition(null, " ", false, true);
        request.setTenThuocTinh(" \t ");

        IllegalArgumentException exception =
                assertThrows(IllegalArgumentException.class, () -> service.them(request));

        assertEquals("Tên thuộc tính không được để trống.", exception.getMessage());
        verifyNoInteractions(definitionRepository);
    }

    @Test
    void createRejectsInvalidManualCodesWithoutRequestValidation() {
        for (String code : List.of("not valid", " material ", "a".repeat(81))) {
            ThuocTinhBienThe request = definition(null, code, false, true);

            assertThrows(IllegalArgumentException.class, () -> service.them(request), code);
        }

        verifyNoInteractions(definitionRepository);
    }

    @Test
    void manuallyEnteredDuplicateCodeIsStillRejected() {
        ThuocTinhBienThe request = definition(null, "material", false, true);
        when(definitionRepository.existsByMaThuocTinhIgnoreCase("material")).thenReturn(true);

        assertThrows(IllegalArgumentException.class, () -> service.them(request));

        verify(definitionRepository, never()).save(any());
    }

    @Test
    void editRejectsBlankCodeInsteadOfGeneratingOrChangingIt() {
        ThuocTinhBienThe current = definition(1L, "material", false, true);
        when(definitionRepository.findById(1L)).thenReturn(Optional.of(current));

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> service.sua(1L, definition(null, "   ", false, true)));

        assertEquals("Mã thuộc tính không được để trống khi cập nhật.", exception.getMessage());
        verify(definitionRepository, never()).save(any());
        verify(definitionRepository, never()).existsByMaThuocTinhIgnoreCase(anyString());
    }

    @Test
    void editRejectsChangedCodeAndKeepsThePersistedCode() {
        ThuocTinhBienThe current = definition(1L, "material", false, true);
        when(definitionRepository.findById(1L)).thenReturn(Optional.of(current));

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> service.sua(1L, definition(null, "cotton", false, true)));

        assertEquals("Mã thuộc tính là khóa ổn định và không thể thay đổi.", exception.getMessage());
        assertEquals("material", current.getMaThuocTinh());
        verify(definitionRepository, never()).save(any());
    }

    @Test
    void editingLegacyAttributeWithoutRequiredFieldKeepsItMandatoryAndActive() {
        ThuocTinhBienThe current = definition(1L, "mauSac", true, true);
        when(definitionRepository.findById(1L)).thenReturn(Optional.of(current));
        when(definitionRepository.save(current)).thenReturn(current);

        ThuocTinhBienThe request = definition(null, "mauSac", false, false);
        ThuocTinhBienThe result = service.sua(1L, request);

        assertTrue(result.getBatBuoc());
        assertTrue(result.getKichHoat());
        verify(definitionRepository).save(current);
    }

    @Test
    void addingLegacyAttributeEnforcesItsProtectedMetadata() {
        ThuocTinhBienThe request = definition(null, "kichThuoc", false, false);
        when(definitionRepository.existsByMaThuocTinhIgnoreCase("kichThuoc")).thenReturn(false);
        when(definitionRepository.save(request)).thenReturn(request);

        ThuocTinhBienThe result = service.them(request);

        assertTrue(result.getBatBuoc());
        assertTrue(result.getKichHoat());
        verify(definitionRepository).save(request);
    }

    @Test
    void catalogListUsesPriorityThenIdSort() {
        when(definitionRepository.findAll(any(Sort.class))).thenReturn(List.of());

        service.layTatCa();

        Sort sort = Sort.by("thuTu").ascending().and(Sort.by("id").ascending());
        verify(definitionRepository).findAll(sort);
    }

    @Test
    void adminProductCountsOnlyIncludeDistinctProductsWithTwoAttributeDefinitions() {
        ThuocTinhBienThe color = definition(1L, "mauSac", false, true);
        ThuocTinhBienThe size = definition(2L, "kichThuoc", false, true);
        AttributeProductCount count = mock(AttributeProductCount.class);
        when(count.getAttributeId()).thenReturn(1L);
        when(count.getProductCount()).thenReturn(3L);
        when(definitionRepository.countDistinctProductsUsingAttributeWithAtLeastTwoDefinitions())
                .thenReturn(List.of(count));
        when(definitionRepository.findAll(any(Sort.class))).thenReturn(List.of(color, size));

        List<ThuocTinhBienTheAdminView> result = service.layDanhSachAdmin();

        assertEquals(3L, result.get(0).soSanPham());
        assertEquals(0L, result.get(1).soSanPham(), "Definitions without links must display zero.");
        verify(definitionRepository).countDistinctProductsUsingAttributeWithAtLeastTwoDefinitions();
    }

    @Test
    void reorderPersistsTheSubmittedOrderForActiveAndInactiveDefinitions() {
        ThuocTinhBienThe first = definition(1L, false, true);
        ThuocTinhBienThe second = definition(2L, false, false);
        ThuocTinhBienThe third = definition(3L, false, true);
        when(definitionRepository.findAll(any(Sort.class))).thenReturn(List.of(first, second, third));

        service.sapXep(List.of(3L, 1L, 2L));

        assertEquals(10, third.getThuTu());
        assertEquals(20, first.getThuTu());
        assertEquals(30, second.getThuTu());
        assertFalse(second.getKichHoat());
        verify(definitionRepository).findAll(
                Sort.by("thuTu").ascending().and(Sort.by("id").ascending()));
    }

    @Test
    void reorderRejectsNullAndDuplicateIds() {
        assertThrows(IllegalArgumentException.class, () -> service.sapXep(null));
        assertThrows(IllegalArgumentException.class, () -> service.sapXep(java.util.Arrays.asList(1L, null)));
        assertThrows(IllegalArgumentException.class, () -> service.sapXep(List.of(1L, 1L)));

        verifyNoInteractions(definitionRepository);
    }

    @Test
    void reorderRejectsOmittedAndForeignIdsWithoutChangingDefinitions() {
        ThuocTinhBienThe first = definition(1L, false, true);
        ThuocTinhBienThe second = definition(2L, false, true);
        when(definitionRepository.findAll(any(Sort.class))).thenReturn(List.of(first, second));

        assertThrows(IllegalArgumentException.class, () -> service.sapXep(List.of(1L)));
        assertThrows(IllegalArgumentException.class, () -> service.sapXep(List.of(1L, 99L)));

        assertEquals(0, first.getThuTu());
        assertEquals(0, second.getThuTu());
    }

    @Test
    void disabledDefinitionCanBeRestored() {
        ThuocTinhBienThe current = definition(1L, false, false);
        when(definitionRepository.findById(1L)).thenReturn(Optional.of(current));
        when(definitionRepository.save(current)).thenReturn(current);

        assertTrue(service.kichHoatLai(1L).getKichHoat());
    }

    @Test
    void legacySkuDefinitionsCannotBeDisabled() {
        ThuocTinhBienThe current = definition(1L, "mauSac", false, true);
        when(definitionRepository.findById(1L)).thenReturn(Optional.of(current));

        assertThrows(IllegalArgumentException.class, () -> service.ngungSuDung(1L));

        assertTrue(current.getKichHoat());
        verify(definitionRepository, never()).save(any());
    }

    private static ThuocTinhBienThe definition(Long id, boolean required, boolean active) {
        return definition(id, "material", required, active);
    }

    private static ThuocTinhBienThe definition(Long id, String code, boolean required, boolean active) {
        return ThuocTinhBienThe.builder()
                .id(id)
                .maThuocTinh(code)
                .tenThuocTinh("Material")
                .loaiThuocTinh("GENERAL")
                .batBuoc(required)
                .kichHoat(active)
                .anhHuongHinhAnh(false)
                .thuTu(0)
                .build();
    }
}
