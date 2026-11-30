package vn.fpoly.simplain.entity;

import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BienTheSanPhamThuocTinhTest {

    @Test
    void catalogAssociationIsOptionalLazyAndExcludedFromEqualityAndToString() throws Exception {
        var association = BienTheSanPhamThuocTinh.class.getDeclaredField("thuocTinhBienTheGiaTri");
        ManyToOne manyToOne = association.getAnnotation(ManyToOne.class);
        JoinColumn joinColumn = association.getAnnotation(JoinColumn.class);

        assertNotNull(manyToOne);
        assertEquals(FetchType.LAZY, manyToOne.fetch());
        assertTrue(manyToOne.optional());
        assertEquals("thuoc_tinh_bien_the_gia_tri_id", joinColumn.name());
        assertTrue(joinColumn.nullable());

        BienTheSanPhamThuocTinh legacy = BienTheSanPhamThuocTinh.builder()
                .id(12L).giaTri("Đỏ").maMauHex("#FF0000").build();
        BienTheSanPhamThuocTinh linked = BienTheSanPhamThuocTinh.builder()
                .id(12L).giaTri("Đỏ").maMauHex("#FF0000")
                .thuocTinhBienTheGiaTri(ThuocTinhBienTheGiaTri.builder().id(99L).build())
                .build();

        assertEquals(legacy, linked);
        assertFalse(linked.toString().contains("thuocTinhBienTheGiaTri"));
    }
}
