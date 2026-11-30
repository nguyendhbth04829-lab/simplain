package vn.fpoly.simplain.repository;

import org.junit.jupiter.api.Test;
import org.springframework.data.repository.query.parser.PartTree;
import vn.fpoly.simplain.entity.ThuocTinhBienTheGiaTri;

import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

class ThuocTinhBienTheGiaTriRepositoryTest {

    @Test
    void derivedQueriesResolveThroughTheDefinitionParentAndStatus() throws Exception {
        List<String> queryNames = List.of(
                "findByThuocTinhBienThe_IdOrderByThuTuAscIdAsc",
                "findByThuocTinhBienThe_IdAndKichHoatOrderByThuTuAscIdAsc",
                "findByIdAndThuocTinhBienThe_Id",
                "existsByThuocTinhBienThe_IdAndGiaTriChuan",
                "existsByThuocTinhBienThe_IdAndGiaTriChuanAndIdNot");

        for (String queryName : queryNames) {
            Method method = java.util.Arrays.stream(ThuocTinhBienTheGiaTriRepository.class.getMethods())
                    .filter(candidate -> candidate.getName().equals(queryName))
                    .findFirst().orElseThrow();
            assertDoesNotThrow(() -> new PartTree(method.getName(), ThuocTinhBienTheGiaTri.class), queryName);
        }
    }
}
