package vn.fpoly.simplain.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import vn.fpoly.simplain.entity.DanhMuc;
import vn.fpoly.simplain.repository.DanhMucRepository;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DanhMucHierarchyTest {

    @Mock private DanhMucRepository repository;
    @Mock private JdbcTemplate jdbcTemplate;
    @InjectMocks private DanhMucService service;

    @Test
    void allowsThirdLevelCreationAndRejectsFourthLevel() {
        List<DanhMuc> firstTwoLevels = List.of(
                category(1L, null, "Thời trang", "thoi-trang"),
                category(2L, 1L, "Nam", "nam"));
        List<DanhMuc> threeLevels = List.of(
                firstTwoLevels.get(0),
                firstTwoLevels.get(1),
                category(3L, 2L, "Áo polo", "ao-polo"));

        when(repository.existsByTenDanhMucIgnoreCase(anyString())).thenReturn(false);
        when(repository.existsByDuongDanSlugIgnoreCase(anyString())).thenReturn(false);
        when(repository.findAll()).thenReturn(firstTwoLevels, threeLevels);
        when(repository.save(any(DanhMuc.class))).thenAnswer(invocation -> invocation.getArgument(0));

        DanhMuc levelThree = service.them(category(null, 2L, "Áo polo", "ao-polo"));
        assertEquals(2L, levelThree.getMaDanhMucCha());
        verify(repository).save(levelThree);

        assertThrows(IllegalArgumentException.class,
                () -> service.them(category(null, 3L, "Áo polo basic", "ao-polo-basic")));
        verify(repository, times(1)).save(any(DanhMuc.class));
    }

    @Test
    void createParentOptionsIncludeRootsAndLevelTwoButExcludeLevelThree() {
        when(repository.findAll(any(Sort.class))).thenReturn(List.of(
                category(1L, null, "Thời trang", "thoi-trang"),
                category(2L, 1L, "Nam", "nam"),
                category(3L, 2L, "Áo polo", "ao-polo")));

        List<DanhMuc> parents = service.layDanhSachChaCoTheThem();

        assertEquals(List.of(1L, 2L), parents.stream().map(DanhMuc::getId).toList());
        assertEquals(List.of(1, 2), parents.stream().map(DanhMuc::getCapDo).toList());
    }

    @Test
    void categoryTreeRendersThirdLevelWithFullPath() {
        when(repository.findAll(any(Sort.class))).thenReturn(List.of(
                category(1L, null, "Thời trang", "thoi-trang"),
                category(2L, 1L, "Nam", "nam"),
                category(3L, 2L, "Áo polo", "ao-polo")));

        List<DanhMuc> roots = service.layCayDanhMuc(null, null);

        assertEquals(1, roots.size());
        DanhMuc levelOne = roots.get(0);
        DanhMuc levelTwo = levelOne.getDanhMucConList().get(0);
        DanhMuc levelThree = levelTwo.getDanhMucConList().get(0);
        assertEquals(List.of(1, 2, 3), List.of(levelOne.getCapDo(), levelTwo.getCapDo(), levelThree.getCapDo()));
        assertEquals("Thời trang › Nam › Áo polo", levelThree.getDuongDanPhanCap());
    }

    @Test
    void tableLevelFilterMatchesExactDepthBeforePagination() {
        List<DanhMuc> categories = List.of(
                category(1L, null, "Thời trang", "thoi-trang"),
                category(2L, 1L, "Nam", "nam"),
                category(3L, 2L, "Áo polo", "ao-polo"),
                category(4L, null, "Phụ kiện", "phu-kien"),
                category(5L, 4L, "Thắt lưng", "that-lung"),
                category(6L, 5L, "Dây lưng da", "day-lung-da"));
        when(repository.findAll(any(Sort.class))).thenReturn(categories);

        var page = service.layDanhSachPhanTrang(null, null, true, 2,
                PageRequest.of(1, 1, Sort.by("thuTuHienThi").ascending().and(Sort.by("id").descending())));

        assertEquals(2, page.getTotalElements());
        assertEquals(List.of(5L), page.getContent().stream().map(DanhMuc::getId).toList());
        assertEquals(List.of(2), page.getContent().stream().map(DanhMuc::getCapDo).toList());
        verify(repository, never()).timKiemPhanTrang(any(), any(), any(), any());
    }

    @Test
    void storefrontVisibilityRequiresEveryAncestorToBeActive() {
        DanhMuc activeRoot = category(1L, null, "Thời trang", "thoi-trang");
        DanhMuc activeChild = category(2L, 1L, "Nam", "nam");
        DanhMuc activeGrandchild = category(3L, 2L, "Áo polo", "ao-polo");
        DanhMuc pausedRoot = category(4L, null, "Phụ kiện", "phu-kien");
        DanhMuc childUnderPausedRoot = category(5L, 4L, "Thắt lưng", "that-lung");
        DanhMuc anotherRoot = category(6L, null, "Giày", "giay");
        DanhMuc pausedChild = category(7L, 6L, "Giày chạy bộ", "giay-chay-bo");
        DanhMuc grandchildUnderPausedChild = category(8L, 7L, "Giày trail", "giay-trail");
        pausedRoot.setKichHoat(false);
        pausedChild.setKichHoat(false);
        when(repository.findAll(any(Sort.class))).thenReturn(List.of(
                activeRoot, activeChild, activeGrandchild, pausedRoot, childUnderPausedRoot,
                anotherRoot, pausedChild, grandchildUnderPausedChild));

        List<DanhMuc> visible = service.layDanhSachHienThiStorefront();

        assertEquals(List.of(1L, 2L, 3L, 6L), visible.stream().map(DanhMuc::getId).toList());
        assertTrue(childUnderPausedRoot.getKichHoat(), "the child's persisted active state is preserved");
        assertTrue(grandchildUnderPausedChild.getKichHoat(), "the grandchild's persisted active state is preserved");
    }

    @Test
    void pausedParentWarningIsTrueOnlyWhenAParentHasAChildAndUsesOneRepositoryRead() {
        DanhMuc activeRoot = category(1L, null, "Thời trang", "thoi-trang");
        DanhMuc pausedParent = category(2L, 1L, "Nam", "nam");
        DanhMuc activeChild = category(3L, 2L, "Áo polo", "ao-polo");
        DanhMuc pausedLeaf = category(4L, null, "Hết hàng", "het-hang");
        pausedParent.setKichHoat(false);
        pausedLeaf.setKichHoat(false);
        when(repository.findAll()).thenReturn(List.of(activeRoot, pausedParent, activeChild, pausedLeaf));

        assertTrue(service.coDanhMucTamNgungCoHauDue());
        verify(repository, times(1)).findAll();
    }

    @Test
    void pausedCategoryWithoutDescendantsDoesNotTriggerTheWarning() {
        DanhMuc pausedCategory = category(1L, null, "Hết hàng", "het-hang");
        pausedCategory.setKichHoat(false);
        when(repository.findAll()).thenReturn(List.of(pausedCategory));

        assertFalse(service.coDanhMucTamNgungCoHauDue());
    }

    @Test
    void movingBranchCannotMakeDescendantExceedThirdLevel() {
        DanhMuc root = category(1L, null, "Thời trang", "thoi-trang");
        DanhMuc child = category(2L, 1L, "Nam", "nam");
        DanhMuc grandchild = category(3L, 2L, "Áo polo", "ao-polo");
        DanhMuc otherRoot = category(4L, null, "Phụ kiện", "phu-kien");
        List<DanhMuc> categories = List.of(root, child, grandchild, otherRoot);
        when(repository.findAll(any(Sort.class))).thenReturn(categories);
        when(repository.findAll()).thenReturn(categories);
        when(repository.existsByTenDanhMucIgnoreCaseAndIdNot(anyString(), eq(1L))).thenReturn(false);
        when(repository.existsByDuongDanSlugIgnoreCaseAndIdNot(anyString(), eq(1L))).thenReturn(false);
        DanhMuc moveRootUnderOtherRoot = category(1L, 4L, "Thời trang", "thoi-trang");
        assertThrows(IllegalArgumentException.class, () -> service.sua(1L, moveRootUnderOtherRoot));
        verify(repository, never()).save(any(DanhMuc.class));
    }

    @Test
    void buildsSlugHierarchyPathAlongsideDisplayNamePath() {
        DanhMuc root = category(1L, null, "têm t", "tem-t");
        DanhMuc child = category(2L, 1L, "7h", "7h");
        DanhMuc grandchild = category(3L, 2L, "Áo polo", "ao-polo");
        when(repository.findAll(any(Sort.class))).thenReturn(List.of(root, child, grandchild));

        List<DanhMuc> all = service.layTatCa();
        assertEquals("tem-t", all.get(0).getDuongDanSlugPhanCap());
        assertEquals("tem-t › 7h", all.get(1).getDuongDanSlugPhanCap());
        assertEquals("tem-t › 7h › ao-polo", all.get(2).getDuongDanSlugPhanCap());

        when(repository.findAll(any(Sort.class))).thenReturn(List.of(root, child, grandchild));
        var page = service.layDanhSachPhanTrang(null, null, null, 2, PageRequest.of(0, 10, Sort.by("id")));
        assertEquals(1, page.getContent().size());
        assertEquals("tem-t › 7h", page.getContent().get(0).getDuongDanSlugPhanCap());
    }

    @Test
    void layTatCaReturnsStrictDfsPreOrderAndPopulatesChildCounts() {
        DanhMuc root1 = category(1L, null, "Áo", "ao");
        DanhMuc root2 = category(2L, null, "Quần", "quan");
        DanhMuc child1 = category(3L, 1L, "Áo Polo", "ao-polo");
        DanhMuc grandchild1 = category(4L, 3L, "Polo Trơn", "polo-tron");
        DanhMuc child2 = category(5L, 2L, "Quần Short", "quan-short");

        // Intentionally shuffled DB order (all roots first, children interleaved later)
        when(repository.findAll(any(Sort.class)))
                .thenReturn(List.of(root1, root2, child2, child1, grandchild1));

        List<DanhMuc> ordered = service.layTatCa();

        assertEquals(List.of(1L, 3L, 4L, 2L, 5L), ordered.stream().map(DanhMuc::getId).toList());
        assertEquals(1, root1.getSoDanhMucCon());
        assertEquals(1, child1.getSoDanhMucCon());
        assertEquals(0, grandchild1.getSoDanhMucCon());
        assertEquals(1, root2.getSoDanhMucCon());
    }

    private static DanhMuc category(Long id, Long parentId, String name, String slug) {
        return DanhMuc.builder()
                .id(id)
                .maDanhMucCha(parentId)
                .tenDanhMuc(name)
                .duongDanSlug(slug)
                .thuTuHienThi(0)
                .kichHoat(true)
                .build();
    }
}
