package vn.fpoly.simplain.interceptor;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import vn.fpoly.simplain.controller.NhanVienController;
import vn.fpoly.simplain.dto.XacThucNhanVienResponse;
import vn.fpoly.simplain.enums.ChucNangHeThong;
import vn.fpoly.simplain.service.NhanVienService;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

/**
 * Interceptor bảo vệ khu vực quản trị và kiểm tra phân quyền động (Dynamic RBAC).
 * Cho phép các vai trò hiện có (ADMIN, CSKH, BAN_HANG) cũng như các vai trò tương lai
 * được kiểm soát quyền truy cập chặt chẽ theo danh mục chức năng.
 */
@Component
public class PhanQuyenAdminInterceptor implements HandlerInterceptor {

    private final NhanVienService nhanVienService;

    @Autowired
    public PhanQuyenAdminInterceptor(NhanVienService nhanVienService) {
        this.nhanVienService = nhanVienService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
            uri = uri.substring(contextPath.length());
        }

        // Màn hình đăng nhập, đăng xuất và API được công khai chủ động.
        if (uri.equals("/admin/dang-nhap") || uri.equals("/admin/dang-xuat")
                || uri.equals("/admin/api/public") || uri.startsWith("/admin/api/public/")) {
            return true;
        }

        // 1. Xác định quyền yêu cầu cho URI hiện tại.
        String quyenYeuCau = xacDinhQuyenYeuCau(uri);
        if (quyenYeuCau == null) {
            return true;
        }

        // 2. Lấy thông tin nhân viên và luôn kiểm tra lại JWT cùng trạng thái hiện tại.
        XacThucNhanVienResponse nhanVien = layNhanVienHienTai(request);
        if (nhanVien == null) {
            String queryString = request.getQueryString();
            String requestedPath = uri + (queryString == null ? "" : "?" + queryString);
            response.sendRedirect(contextPath + "/admin/dang-nhap?redirect="
                    + URLEncoder.encode(requestedPath, StandardCharsets.UTF_8));
            return false;
        }

        // 3. Kiểm tra quyền hạn.
        Set<String> quyenSet = layTapQuyen(nhanVien);

        // Quản trị viên ADMIN hoặc có quyền ALL luôn được toàn quyền
        if (quyenSet.contains("ALL") || "ADMIN".equalsIgnoreCase(nhanVien.getMaVaiTro())) {
            return true;
        }

        // Kiểm tra quyền cụ thể của module
        if (quyenSet.contains(quyenYeuCau)) {
            return true;
        }

        // 4. Từ chối truy cập (Bị chặn do không đủ quyền).
        boolean isAjax = "XMLHttpRequest".equalsIgnoreCase(request.getHeader("X-Requested-With"))
                || (request.getHeader("Accept") != null && request.getHeader("Accept").contains("application/json"));

        if (isAjax) {
            response.setStatus(HttpServletResponse.SC_FORBIDDEN);
            response.setContentType("application/json;charset=UTF-8");
            response.getWriter().write("{\"trangThai\":403,\"thongBao\":\"Tài khoản của bạn không có quyền truy cập chức năng [" + quyenYeuCau + "]\"}");
            return false;
        }

        // Chuyển hướng về phân hệ nguồn hàng mặc định với thông báo cảnh báo
        String thongBao = URLEncoder.encode("Tài khoản quyền [" + nhanVien.getTenVaiTro() + "] không có quyền truy cập module này!", StandardCharsets.UTF_8);
        response.sendRedirect("/admin/nha-cung-cap?tuChoiQuyen=" + thongBao);
        return false;
    }

    public static String xacDinhQuyenYeuCau(String uri) {
        if (uri == null) return null;
        if (uri.equals("/admin") || uri.equals("/admin/")) {
            return ChucNangHeThong.DASHBOARD.getMaQuyen();
        }
        if (uri.equals("/api/inbound") || uri.startsWith("/api/inbound/")) {
            return ChucNangHeThong.SAN_PHAM.getMaQuyen();
        }
        if (uri.matches("/api/don-hang/[^/]+/(trang-thai|cap-nhat-trang-thai)")) {
            return ChucNangHeThong.DON_HANG.getMaQuyen();
        }
        if (uri.startsWith("/admin/nha-cung-cap")
                || uri.startsWith("/admin/nha-cung-cap-sku")
                || uri.startsWith("/admin/don-mua")
                || uri.startsWith("/admin/lay-hang")
                || uri.startsWith("/admin/lich-su-bao-gia")) {
            return ChucNangHeThong.SAN_PHAM.getMaQuyen();
        }
        if (uri.startsWith("/admin/san-pham")
                || uri.startsWith("/admin/thuoc-tinh-bien-the")
                || uri.startsWith("/admin/danh-muc")
                || uri.startsWith("/admin/bien-the")
                || uri.startsWith("/admin/bo-suu-tap")
                || uri.startsWith("/admin/mau-sac")
                || uri.startsWith("/admin/kich-thuoc")
                || uri.startsWith("/admin/chat-lieu")
                || uri.startsWith("/admin/form-dang")
                || uri.startsWith("/admin/video-san-pham")) {
            return ChucNangHeThong.SAN_PHAM.getMaQuyen();
        }
        if (uri.startsWith("/admin/ban-hang-tai-quay") || uri.startsWith("/admin/pos")) {
            return ChucNangHeThong.BAN_HANG_POS.getMaQuyen();
        }
        if (uri.startsWith("/admin/don-hang")) {
            return ChucNangHeThong.DON_HANG.getMaQuyen();
        }
        if (uri.startsWith("/admin/doi-tra")) {
            return ChucNangHeThong.DOI_TRA.getMaQuyen();
        }
        if (uri.startsWith("/admin/voucher") || uri.startsWith("/admin/combo") || uri.startsWith("/admin/flash-sale")) {
            return ChucNangHeThong.KHUYEN_MAI.getMaQuyen();
        }
        if (uri.startsWith("/admin/phuong-thuc-thanh-toan") || uri.startsWith("/admin/giao-dich-thanh-toan")) {
            return ChucNangHeThong.THANH_TOAN.getMaQuyen();
        }
        if (uri.startsWith("/admin/noi-dung")) {
            return ChucNangHeThong.NOI_DUNG.getMaQuyen();
        }
        if (uri.startsWith("/admin/khach-hang")) {
            return ChucNangHeThong.KHACH_HANG.getMaQuyen();
        }
        if (uri.startsWith("/admin/nhan-vien") || uri.startsWith("/admin/vai-tro")) {
            return ChucNangHeThong.HE_THONG.getMaQuyen();
        }
        if (uri.startsWith("/admin/dashboard")) {
            return ChucNangHeThong.DASHBOARD.getMaQuyen();
        }
        // Unknown admin routes are protected by default rather than failing open.
        return uri.startsWith("/admin/") ? ChucNangHeThong.HE_THONG.getMaQuyen() : null;
    }

    private XacThucNhanVienResponse layNhanVienHienTai(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        String token = null;
        if (request.getCookies() != null) {
            for (Cookie c : request.getCookies()) {
                if (NhanVienController.COOKIE_ADMIN_TOKEN.equals(c.getName())) {
                    token = c.getValue();
                    break;
                }
            }
        }

        if (token == null && session != null) {
            Object obj = session.getAttribute("nhanVienHienTai");
            if (obj instanceof XacThucNhanVienResponse nhanVien) {
                token = nhanVien.getToken();
            }
        }

        if (token != null) {
            try {
                XacThucNhanVienResponse nhanVien = nhanVienService.layThongTinNhanVienTuToken(token);
                if (session != null) {
                    session.setAttribute("nhanVienHienTai", nhanVien);
                }
                return nhanVien;
            } catch (Exception ignored) {
                if (session != null) {
                    session.removeAttribute("nhanVienHienTai");
                }
            }
        }
        return null;
    }

    private Set<String> layTapQuyen(XacThucNhanVienResponse nhanVien) {
        Set<String> set = new HashSet<>();
        if (nhanVien == null) return set;

        if ("ADMIN".equalsIgnoreCase(nhanVien.getMaVaiTro())) {
            set.add("ALL");
            for (ChucNangHeThong cn : ChucNangHeThong.values()) {
                set.add(cn.getMaQuyen());
            }
        } else if (nhanVien.getDanhSachQuyen() != null) {
            set.addAll(nhanVien.getDanhSachQuyen());
        }
        return set;
    }
}
