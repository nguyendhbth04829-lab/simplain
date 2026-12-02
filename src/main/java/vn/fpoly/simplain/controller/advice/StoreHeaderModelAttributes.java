package vn.fpoly.simplain.controller.advice;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import vn.fpoly.simplain.entity.DanhMuc;
import vn.fpoly.simplain.service.DanhMucService;
import vn.fpoly.simplain.service.KhachHangService;

import java.util.Collections;
import java.util.List;

/**
 * Nạp dữ liệu cho header dùng chung của các trang khách hàng
 * (templates/fragments/header-khach.html): cây danh mục cho mega menu
 * và khách hàng đang đăng nhập. Chỉ chạy cho trang HTML phía cửa hàng,
 * bỏ qua /admin, /api và các lời gọi fetch/JSON.
 */
@ControllerAdvice(basePackages = "vn.fpoly.simplain.controller")
public class StoreHeaderModelAttributes {

    private static final String COOKIE_TOKEN = "jwt_token";

    private final DanhMucService danhMucService;
    private final KhachHangService khachHangService;

    public StoreHeaderModelAttributes(DanhMucService danhMucService, KhachHangService khachHangService) {
        this.danhMucService = danhMucService;
        this.khachHangService = khachHangService;
    }

    @ModelAttribute("headerCayDanhMuc")
    public List<DanhMuc> napCayDanhMucHeader(HttpServletRequest request) {
        if (!laTrangCuaHang(request)) return Collections.emptyList();
        try {
            return danhMucService.layCayDanhMuc(null, true);
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    /** Mega menu Nam / Nữ trên header (dựng từ cây danh mục thật trong CSDL). */
    @ModelAttribute("headerMenuGioiTinh")
    public List<DanhMucService.MenuGioiTinh> napMenuGioiTinhHeader(HttpServletRequest request) {
        if (!laTrangCuaHang(request)) return Collections.emptyList();
        try {
            return danhMucService.layMenuTheoGioiTinh();
        } catch (Exception e) {
            return Collections.emptyList();
        }
    }

    /**
     * Khách hàng đang đăng nhập cho header. Cookie JWT là nguồn chuẩn (giống các controller);
     * dùng bản lưu trong session nếu có để khỏi truy vấn lại.
     */
    @ModelAttribute("headerKhachHang")
    public Object napKhachHangHeader(HttpServletRequest request) {
        if (!laTrangCuaHang(request)) return null;
        String token = layTokenTuCookie(request);
        if (token == null || token.isBlank()) return null;

        HttpSession session = request.getSession(false);
        if (session != null) {
            Object daLuu = session.getAttribute("khachHangHienTai");
            if (daLuu != null) return daLuu;
        }
        try {
            return khachHangService.layThongTinTuToken(token);
        } catch (Exception e) {
            return null;
        }
    }

    private boolean laTrangCuaHang(HttpServletRequest request) {
        // Cả POST: form báo lỗi validate và render lại trang vẫn cần mega menu + trạng thái đăng nhập
        if (request == null || !("GET".equalsIgnoreCase(request.getMethod()) || "POST".equalsIgnoreCase(request.getMethod()))) return false;
        String uri = request.getRequestURI();
        if (uri == null || uri.startsWith("/admin") || uri.startsWith("/api") || uri.contains("/api/")) return false;
        String accept = request.getHeader("Accept");
        return accept != null && accept.contains("text/html");
    }

    private String layTokenTuCookie(HttpServletRequest request) {
        if (request.getCookies() == null) return null;
        for (Cookie cookie : request.getCookies()) {
            if (COOKIE_TOKEN.equals(cookie.getName())) return cookie.getValue();
        }
        return null;
    }
}
