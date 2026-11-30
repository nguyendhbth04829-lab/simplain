package vn.fpoly.simplain.config;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import vn.fpoly.simplain.controller.NhanVienController;
import vn.fpoly.simplain.repository.NhanVienRepository;
import vn.fpoly.simplain.util.JwtUtil;

import java.io.IOException;
import java.util.Arrays;

@TestConfiguration(proxyBeanMethods = false)
public class AdminMockMvcTestConfiguration {

    /** Gives management-controller tests a real seeded staff JWT unless they provide an explicit cookie. */
    @Bean
    MockMvcBuilderCustomizer adminCookieForManagementTests(NhanVienRepository nhanVienRepository, JwtUtil jwtUtil) {
        String token = jwtUtil.generateToken(nhanVienRepository.findByTenDangNhap("superadmin")
                .orElseThrow(() -> new IllegalStateException("Missing superadmin test account")));
        Filter adminCookie = new Filter() {
            @Override
            public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
                    throws IOException, ServletException {
                HttpServletRequest httpRequest = (HttpServletRequest) request;
                Cookie[] cookies = httpRequest.getCookies();
                boolean hasAdminCookie = cookies != null && Arrays.stream(cookies)
                        .anyMatch(cookie -> NhanVienController.COOKIE_ADMIN_TOKEN.equals(cookie.getName()));
                if (hasAdminCookie) {
                    chain.doFilter(request, response);
                    return;
                }

                HttpServletRequest wrapped = new HttpServletRequestWrapper(httpRequest) {
                    @Override
                    public Cookie[] getCookies() {
                        Cookie[] existing = super.getCookies();
                        Cookie adminToken = new Cookie(NhanVienController.COOKIE_ADMIN_TOKEN, token);
                        if (existing == null) {
                            return new Cookie[]{adminToken};
                        }
                        Cookie[] withAdmin = Arrays.copyOf(existing, existing.length + 1);
                        withAdmin[existing.length] = adminToken;
                        return withAdmin;
                    }
                };
                chain.doFilter(wrapped, response);
            }
        };
        return builder -> builder.addFilters(adminCookie);
    }
}
