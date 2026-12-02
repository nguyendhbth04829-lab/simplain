package vn.fpoly.simplain.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import vn.fpoly.simplain.entity.BoSuuTap;
import vn.fpoly.simplain.entity.SanPham;
import vn.fpoly.simplain.repository.BoSuuTapRepository;
import vn.fpoly.simplain.repository.SanPhamRepository;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BoSuuTapServiceTest {

    @Mock
    private BoSuuTapRepository boSuuTapRepository;

    @Mock
    private JdbcTemplate jdbcTemplate;

    @Mock
    private SanPhamRepository sanPhamRepository;

    @Mock
    private SanPhamService sanPhamService;

    @InjectMocks
    private BoSuuTapService boSuuTapService;

    @Test
    void rejectsSvgBannerUploadsForXssSafety() {
        MockMultipartFile svgFile = new MockMultipartFile(
                "fileBanner",
                "malicious.svg",
                "image/svg+xml",
                "<svg onload=\"alert(1)\"></svg>".getBytes(StandardCharsets.UTF_8)
        );

        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> boSuuTapService.luuVaValidateFileBanner(svgFile));
        assertTrue(ex.getMessage().contains("JPG, PNG, WEBP, GIF"));
    }

    @Test
    void demThongKeReadsRepositoryOnce() {
        when(boSuuTapRepository.findAll()).thenReturn(List.of(
                BoSuuTap.builder().id(1L).tenBoSuuTap("A").duongDanSlug("a").hinhBannerUrl("/uploads/a.jpg").kichHoat(true).build(),
                BoSuuTap.builder().id(2L).tenBoSuuTap("B").duongDanSlug("b").hinhBannerUrl("").kichHoat(false).build()
        ));
        when(jdbcTemplate.queryForObject(anyString(), eq(Long.class))).thenReturn(7L);

        Map<String, Long> stats = boSuuTapService.demThongKe();

        assertEquals(2L, stats.get("tongSo"));
        assertEquals(1L, stats.get("soDangHoatDong"));
        assertEquals(1L, stats.get("soCoBanner"));
        assertEquals(7L, stats.get("tongSanPhamTrongBST"));
        verify(boSuuTapRepository, times(1)).findAll();
        verify(boSuuTapRepository, never()).count();
    }

    @Test
    void suaClearsBannerWhenXoaBannerIsTrueAndPreservesWhenUnchanged() {
        BoSuuTap existing = BoSuuTap.builder()
                .id(5L)
                .tenBoSuuTap("BST Cũ")
                .duongDanSlug("bst-cu")
                .hinhBannerUrl("/uploads/old.jpg")
                .kichHoat(true)
                .build();
        when(boSuuTapRepository.findById(5L)).thenReturn(Optional.of(existing));
        when(boSuuTapRepository.existsByTenBoSuuTapIgnoreCaseAndIdNot(anyString(), eq(5L))).thenReturn(false);
        when(boSuuTapRepository.existsByDuongDanSlugIgnoreCaseAndIdNot(anyString(), eq(5L))).thenReturn(false);
        when(boSuuTapRepository.save(any(BoSuuTap.class))).thenAnswer(inv -> inv.getArgument(0));

        BoSuuTap keepInput = BoSuuTap.builder()
                .tenBoSuuTap("BST Mới")
                .duongDanSlug("bst-moi")
                .kichHoat(true)
                .build();
        BoSuuTap kept = boSuuTapService.sua(5L, keepInput, null, false);
        assertEquals("/uploads/old.jpg", kept.getHinhBannerUrl());

        BoSuuTap removeInput = BoSuuTap.builder()
                .tenBoSuuTap("BST Mới")
                .duongDanSlug("bst-moi")
                .hinhBannerUrl("/uploads/old.jpg")
                .kichHoat(true)
                .build();
        BoSuuTap removed = boSuuTapService.sua(5L, removeInput, null, true);
        assertNull(removed.getHinhBannerUrl());
    }

    @Test
    void layDanhSachSanPhamKhaDungFiltersBeforeEnrichingDisplayInfo() {
        ReflectionTestUtils.setField(boSuuTapService, "sanPhamRepository", sanPhamRepository);
        ReflectionTestUtils.setField(boSuuTapService, "sanPhamService", sanPhamService);

        SanPham activeCandidate = SanPham.builder()
                .id(10L).maSanPham("SP10").tenSanPham("Áo Polo").maDanhMucId(3L).maBoSuuTapId(null).kichHoat(true).build();
        SanPham sameCollection = SanPham.builder()
                .id(11L).maSanPham("SP11").tenSanPham("Áo Thun").maDanhMucId(3L).maBoSuuTapId(5L).kichHoat(true).build();
        SanPham inactiveProduct = SanPham.builder()
                .id(12L).maSanPham("SP12").tenSanPham("Áo Khoác").maDanhMucId(3L).maBoSuuTapId(null).kichHoat(false).build();
        when(sanPhamRepository.findAll(any(Sort.class))).thenReturn(List.of(activeCandidate, sameCollection, inactiveProduct));

        List<SanPham> result = boSuuTapService.layDanhSachSanPhamKhaDung(5L, "polo", 3L);

        assertEquals(List.of(10L), result.stream().map(SanPham::getId).toList());
        verify(sanPhamService, times(1)).lamGiauThongTinHienThi(argThat(list -> list.size() == 1 && list.get(0).getId().equals(10L)));
    }
}
