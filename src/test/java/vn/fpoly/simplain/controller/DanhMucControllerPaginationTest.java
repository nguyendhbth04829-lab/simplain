package vn.fpoly.simplain.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.ui.ExtendedModelMap;
import vn.fpoly.simplain.entity.DanhMuc;
import vn.fpoly.simplain.service.DanhMucService;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DanhMucControllerPaginationTest {

    @Mock
    private DanhMucService danhMucService;

    private DanhMucController controller;

    @BeforeEach
    void setUp() {
        controller = new DanhMucController(danhMucService);
        when(danhMucService.layDanhSachPhanTrang(any(), nullable(Long.class), nullable(Boolean.class),
                nullable(Integer.class), any(Pageable.class)))
                .thenAnswer(invocation -> Page.empty(invocation.getArgument(4)));
        when(danhMucService.layTatCa()).thenReturn(List.of());
        when(danhMucService.layDanhSachChaCoTheThem()).thenReturn(List.of());
        when(danhMucService.layCayDanhMuc(nullable(String.class), nullable(Boolean.class))).thenReturn(List.of());
        when(danhMucService.demThongKePhanCap()).thenReturn(Map.of());
        when(danhMucService.coDanhMucTamNgungCoHauDue()).thenReturn(false);
    }

    @Test
    void clampsRequestedPageSizeAndPassesCategoryFiltersToServerPagination() {
        ExtendedModelMap smallPageModel = new ExtendedModelMap();
        controller.hienThi(smallPageModel, 0, 0, "áo", 41L, false, "bang", "2", false, null);

        ArgumentCaptor<Pageable> smallPage = ArgumentCaptor.forClass(Pageable.class);
        verify(danhMucService).layDanhSachPhanTrang(eq("áo"), eq(41L), eq(false), eq(2), smallPage.capture());
        assertEquals(1, smallPage.getValue().getPageSize());
        assertEquals(1, smallPageModel.get("pageSize"));
        assertEquals("bang", smallPageModel.get("cheDoXem"));
        assertEquals("áo", smallPageModel.get("ten"));
        assertEquals(41L, smallPageModel.get("maDanhMucChaLoc"));
        assertEquals(false, smallPageModel.get("kichHoatLoc"));
        assertEquals(2, smallPageModel.get("capDoLoc"));
        assertEquals(false, smallPageModel.get("showOthers"));

        ExtendedModelMap largePageModel = new ExtendedModelMap();
        controller.hienThi(largePageModel, 0, 25, "polo", null, true, "bang", null, false, null);

        ArgumentCaptor<Pageable> largePage = ArgumentCaptor.forClass(Pageable.class);
        verify(danhMucService).layDanhSachPhanTrang(eq("polo"), isNull(), eq(true), isNull(), largePage.capture());
        assertEquals(10, largePage.getValue().getPageSize());
        assertEquals(10, largePageModel.get("pageSize"));
    }

    @Test
    void treeFilterKeepsOnlyMatchesAndAncestorsUnlessShowOthersIsChecked() {
        when(danhMucService.layTatCa()).thenReturn(flatCategories());
        when(danhMucService.layCayDanhMuc(null, null)).thenAnswer(invocation -> categoryTree());

        ExtendedModelMap fullTreeModel = new ExtendedModelMap();
        controller.hienThi(fullTreeModel, 0, 10, "polo", 2L, true, "cay", "3", true, null);

        assertEquals(Set.of(3L), fullTreeModel.get("danhMucKhopBoLoc"));
        assertEquals(true, fullTreeModel.get("coBoLocDanhMuc"));
        assertEquals(true, fullTreeModel.get("showOthers"));
        assertEquals(Set.of(1L, 2L, 3L, 4L, 5L), flatten((List<DanhMuc>) fullTreeModel.get("cayDanhMuc")));

        ExtendedModelMap focusedTreeModel = new ExtendedModelMap();
        controller.hienThi(focusedTreeModel, 0, 10, "polo", 2L, true, "cay", "3", false, null);

        List<DanhMuc> focusedTree = (List<DanhMuc>) focusedTreeModel.get("cayDanhMuc");
        assertEquals(Set.of(1L, 2L, 3L), flatten(focusedTree));
        assertEquals(Set.of(3L), focusedTreeModel.get("danhMucKhopBoLoc"));
        assertEquals(1, focusedTree.get(0).getDanhMucConList().size());
        assertEquals("Nam", focusedTree.get(0).getDanhMucConList().get(0).getTenDanhMuc());
    }

    private static List<DanhMuc> flatCategories() {
        return List.of(
                category(1L, null, "Thời trang", 1),
                category(2L, 1L, "Nam", 2),
                category(3L, 2L, "Áo polo", 3),
                category(4L, 1L, "Nữ", 2),
                category(5L, null, "Phụ kiện", 1));
    }

    private static List<DanhMuc> categoryTree() {
        DanhMuc root = category(1L, null, "Thời trang", 1);
        DanhMuc child = category(2L, 1L, "Nam", 2);
        DanhMuc match = category(3L, 2L, "Áo polo", 3);
        DanhMuc sibling = category(4L, 1L, "Nữ", 2);
        root.setDanhMucConList(new java.util.ArrayList<>(List.of(child, sibling)));
        child.setDanhMucConList(new java.util.ArrayList<>(List.of(match)));
        return List.of(root, category(5L, null, "Phụ kiện", 1));
    }

    private static Set<Long> flatten(List<DanhMuc> categories) {
        Set<Long> ids = new java.util.HashSet<>();
        for (DanhMuc category : categories) {
            if (category.getId() != null && category.getId() > 0) ids.add(category.getId());
            ids.addAll(flatten(category.getDanhMucConList()));
        }
        return ids;
    }

    private static DanhMuc category(Long id, Long parentId, String name, int level) {
        return DanhMuc.builder()
                .id(id)
                .maDanhMucCha(parentId)
                .tenDanhMuc(name)
                .duongDanSlug(name.toLowerCase().replace(" ", "-"))
                .capDo(level)
                .kichHoat(true)
                .danhMucConList(new java.util.ArrayList<>())
                .build();
    }
}
