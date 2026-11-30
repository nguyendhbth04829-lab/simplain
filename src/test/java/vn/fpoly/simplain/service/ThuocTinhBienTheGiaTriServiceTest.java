package vn.fpoly.simplain.service;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import vn.fpoly.simplain.dto.ThuocTinhBienTheGiaTriForm;
import vn.fpoly.simplain.entity.ThuocTinhBienThe;
import vn.fpoly.simplain.entity.ThuocTinhBienTheGiaTri;
import vn.fpoly.simplain.repository.ThuocTinhBienTheGiaTriRepository;
import vn.fpoly.simplain.repository.ThuocTinhBienTheRepository;
import vn.fpoly.simplain.repository.BienTheSanPhamRepository;
import vn.fpoly.simplain.repository.BienTheSanPhamRepository.SkuUsageCount;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ThuocTinhBienTheGiaTriServiceTest {

    @Mock private ThuocTinhBienTheGiaTriRepository valueRepository;
    @Mock private ThuocTinhBienTheRepository definitionRepository;
    @Mock private BienTheSanPhamRepository skuRepository;
    @InjectMocks private ThuocTinhBienTheGiaTriService service;

    @Test
    void createLinksValueToSelectedDefinitionAndNormalizesValueAndHex() {
        ThuocTinhBienThe definition = definition(10L);
        when(definitionRepository.findById(10L)).thenReturn(Optional.of(definition));
        when(valueRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        ThuocTinhBienTheGiaTriForm form = form("  Đỏ   đậm  ", "#a1B2cC");

        ThuocTinhBienTheGiaTri saved = service.them(10L, form);

        assertSame(definition, saved.getThuocTinhBienThe());
        assertEquals("Đỏ đậm", saved.getGiaTri());
        assertEquals("do dam", saved.getGiaTriChuan());
        assertEquals("#A1B2CC", saved.getMaMauHex());
        verify(valueRepository).saveAndFlush(saved);
        verifyNoMoreInteractions(definitionRepository);
    }

    @Test
    void duplicateNormalizedValueIsRejectedWithinTheSameParent() {
        when(definitionRepository.findById(10L)).thenReturn(Optional.of(definition(10L)));
        when(valueRepository.existsByThuocTinhBienThe_IdAndGiaTriChuan(10L, "do dam")).thenReturn(true);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.them(10L, form("Do  dam", null)));

        assertEquals("Giá trị này đã tồn tại trong thuộc tính đã chọn.", exception.getMessage());
        verify(valueRepository, never()).saveAndFlush(any());
    }

    @Test
    void databaseUniqueConstraintRaceUsesTheSameDuplicateValidationMessage() {
        when(definitionRepository.findById(10L)).thenReturn(Optional.of(definition(10L)));
        when(valueRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException(
                "duplicate", new ConstraintViolationException("duplicate", null,
                "UQ_thuoc_tinh_bien_the_gia_tri_chuan")));

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> service.them(10L, form("Blue", null)));

        assertEquals("Giá trị này đã tồn tại trong thuộc tính đã chọn.", exception.getMessage());
    }

    @Test
    void sameNormalizedValueCanBelongToAnotherDefinition() {
        when(definitionRepository.findById(11L)).thenReturn(Optional.of(definition(11L)));
        when(valueRepository.existsByThuocTinhBienThe_IdAndGiaTriChuan(11L, "do dam")).thenReturn(false);
        when(valueRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        ThuocTinhBienTheGiaTri saved = service.them(11L, form("Đỏ đậm", null));

        assertEquals(11L, saved.getThuocTinhBienThe().getId());
        verify(valueRepository).existsByThuocTinhBienThe_IdAndGiaTriChuan(11L, "do dam");
    }

    @Test
    void invalidHexColorIsRejectedAndAcceptedHexFormsAreCanonicalized() {
        when(definitionRepository.findById(10L)).thenReturn(Optional.of(definition(10L)));
        assertThrows(IllegalArgumentException.class, () -> service.them(10L, form("Đỏ", "red")));
        verify(valueRepository, never()).saveAndFlush(any());

        when(valueRepository.existsByThuocTinhBienThe_IdAndGiaTriChuan(10L, "do")).thenReturn(false);
        when(valueRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        ThuocTinhBienTheGiaTri saved = service.them(10L, form("Đỏ", "#aBc"));
        assertEquals("#ABC", saved.getMaMauHex());
    }

    @Test
    void blankOptionalHexIsAcceptedWithoutPersistingPickerDefaults() {
        when(definitionRepository.findById(10L)).thenReturn(Optional.of(definition(10L)));
        when(valueRepository.existsByThuocTinhBienThe_IdAndGiaTriChuan(10L, "do")).thenReturn(false);
        when(valueRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        ThuocTinhBienTheGiaTri saved = service.them(10L, form("Đỏ", "  "));

        assertNull(saved.getMaMauHex());
        verify(valueRepository).saveAndFlush(argThat(value -> value.getMaMauHex() == null));
    }

    @Test
    void valueListingFiltersActiveStateAndSearchesWithoutAccentOrCaseSensitivity() {
        ThuocTinhBienTheGiaTri active = value(1L, 10L, "Đỏ");
        PageRequest pageable = PageRequest.of(0, 10);
        when(valueRepository.timKiemPhanTrang(10L, true, "do", pageable))
                .thenReturn(new PageImpl<>(List.of(active), pageable, 1));

        assertEquals(List.of(active), service.layDanhSachPhanTrang(10L, "active", "ĐÓ", pageable).getContent());

        verify(valueRepository).timKiemPhanTrang(10L, true, "do", pageable);
    }

    @Test
    void skuUsageCountsAreAttributeAgnosticAndIncludeZeroCountValues() {
        ThuocTinhBienThe color = definition(10L);
        color.setMaThuocTinh("mauSac");
        ThuocTinhBienThe size = definition(12L);
        size.setMaThuocTinh("kichThuoc");
        ThuocTinhBienTheGiaTri colorValue = value(1L, 10L, "Đen");
        colorValue.setThuocTinhBienThe(color);
        ThuocTinhBienTheGiaTri sizeValue = value(3L, 12L, "M");
        sizeValue.setThuocTinhBienThe(size);
        ThuocTinhBienTheGiaTri customValue = value(2L, 11L, "Cotton");
        when(skuRepository.countSkuUsageByValueIds(List.of(1L, 3L, 2L)))
                .thenReturn(List.of(skuUsageCount(1L, 4L), skuUsageCount(3L, 7L), skuUsageCount(2L, 0L)));

        var counts = service.demSoSkuSuDung(List.of(colorValue, sizeValue, customValue));

        assertEquals(4L, counts.get(1L));
        assertEquals(7L, counts.get(3L));
        assertEquals(0L, counts.get(2L));
        verify(skuRepository).countSkuUsageByValueIds(List.of(1L, 3L, 2L));
    }

    @Test
    void disableAndRestoreAreSoftStateChangesAndNeverDeleteTheValue() {
        ThuocTinhBienTheGiaTri value = value(4L, 10L, "Small");
        when(valueRepository.findByIdAndThuocTinhBienThe_Id(4L, 10L)).thenReturn(Optional.of(value));
        when(valueRepository.save(value)).thenReturn(value);

        assertFalse(service.ngungSuDung(10L, 4L).getKichHoat());
        assertTrue(service.kichHoatLai(10L, 4L).getKichHoat());

        verify(valueRepository, times(2)).save(value);
        verify(valueRepository, never()).delete(any(ThuocTinhBienTheGiaTri.class));
    }

    @Test
    void editAndStatusChangesRejectValuesOwnedByAnotherAttribute() {
        when(valueRepository.findByIdAndThuocTinhBienThe_Id(4L, 10L)).thenReturn(Optional.empty());

        assertThrows(IllegalArgumentException.class, () -> service.sua(10L, 4L, form("Small", null)));
        assertThrows(IllegalArgumentException.class, () -> service.ngungSuDung(10L, 4L));

        verify(valueRepository, never()).save(any());
        verify(valueRepository, never()).saveAndFlush(any());
    }

    @Test
    void missingParentIsRejectedBeforeLookingUpOrSavingValues() {
        assertThrows(IllegalArgumentException.class, () -> service.them(null, form("Blue", null)));

        verifyNoInteractions(definitionRepository, valueRepository);
    }

    private static ThuocTinhBienThe definition(Long id) {
        return ThuocTinhBienThe.builder()
                .id(id)
                .maThuocTinh("material")
                .tenThuocTinh("Chất liệu")
                .loaiThuocTinh("GENERAL")
                .kichHoat(true)
                .thuTu(0)
                .build();
    }

    private static SkuUsageCount skuUsageCount(Long valueId, Long skuCount) {
        return new SkuUsageCount() {
            @Override public Long getValueId() { return valueId; }
            @Override public Long getSkuCount() { return skuCount; }
        };
    }

    private static ThuocTinhBienTheGiaTri value(Long id, Long definitionId, String name) {
        return ThuocTinhBienTheGiaTri.builder()
                .id(id)
                .thuocTinhBienThe(definition(definitionId))
                .giaTri(name)
                .giaTriChuan(name.toLowerCase())
                .maMauHex(null)
                .thuTu(0)
                .kichHoat(true)
                .build();
    }

    private static ThuocTinhBienTheGiaTriForm form(String value, String hex) {
        ThuocTinhBienTheGiaTriForm form = new ThuocTinhBienTheGiaTriForm();
        form.setGiaTri(value);
        form.setMaMauHex(hex);
        form.setThuTu(0);
        form.setKichHoat(true);
        return form;
    }
}
