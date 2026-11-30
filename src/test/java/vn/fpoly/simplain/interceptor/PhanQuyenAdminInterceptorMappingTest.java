package vn.fpoly.simplain.interceptor;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PhanQuyenAdminInterceptorMappingTest {

    @Test
    void attributeCatalogRequiresProductPermission() {
        assertEquals("SAN_PHAM", PhanQuyenAdminInterceptor.xacDinhQuyenYeuCau("/admin/thuoc-tinh-bien-the"));
        assertEquals("SAN_PHAM", PhanQuyenAdminInterceptor.xacDinhQuyenYeuCau(
                "/admin/thuoc-tinh-bien-the/1/kich-hoat"));
        assertEquals("SAN_PHAM", PhanQuyenAdminInterceptor.xacDinhQuyenYeuCau(
                "/admin/thuoc-tinh-bien-the/gia-tri/1/ngung"));
    }
}
