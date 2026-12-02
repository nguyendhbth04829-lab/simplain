package vn.fpoly.simplain.controller;

import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.UriComponentsBuilder;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import vn.fpoly.simplain.entity.BoSuuTap;
import vn.fpoly.simplain.entity.HinhAnh;
import vn.fpoly.simplain.entity.SanPham;
import vn.fpoly.simplain.repository.BoSuuTapRepository;
import vn.fpoly.simplain.repository.ChatLieuRepository;
import vn.fpoly.simplain.repository.FormDangRepository;
import vn.fpoly.simplain.service.DanhMucService;
import vn.fpoly.simplain.service.SanPhamService;

/**
 * Controller MVC Quản lý thông tin chung Sản phẩm trên giao diện Web (US08).
 *
 * <p>Đáp ứng tiêu chí US08:
 * 1. Tạo san_pham gắn với danh mục (ma_danh_muc_id) và bộ sưu tập tùy chọn (ma_bo_suu_tap_id).
 * 2. Nhập chất liệu, form dáng, mô tả chi tiết, hướng dẫn chọn size và giá bán cơ bản.
 */
@Controller
@RequestMapping("/admin/san-pham")
public class SanPhamController {

    private final SanPhamService sanPhamService;
    private final DanhMucService danhMucService;
    private final BoSuuTapRepository boSuuTapRepository;
    private final ChatLieuRepository chatLieuRepository;
    private final FormDangRepository formDangRepository;

    @Autowired
    public SanPhamController(SanPhamService sanPhamService,
                             DanhMucService danhMucService,
                             BoSuuTapRepository boSuuTapRepository,
                             ChatLieuRepository chatLieuRepository,
                             FormDangRepository formDangRepository) {
        this.sanPhamService = sanPhamService;
        this.danhMucService = danhMucService;
        this.boSuuTapRepository = boSuuTapRepository;
        this.chatLieuRepository = chatLieuRepository;
        this.formDangRepository = formDangRepository;
    }

    public record SanPhamTrangThaiRequest(Long id) {}
    public record KiemTraBuoc2Request(String maSanPham, String tenSanPham, String duongDanSlug) {}

    @GetMapping({"", "/"})
    public String chuyenHuongMacDinh() {
        return "redirect:/admin/san-pham/hien-thi";
    }

    /**
     * Hiển thị danh sách sản phẩm có phân trang, tìm kiếm đa tiêu chí và lọc theo danh mục, bộ sưu tập, form dáng, trạng thái.
     */
    @GetMapping("/hien-thi")
    public String hienThi(Model model,
                          @RequestParam(defaultValue = "0") Integer page,
                          @RequestParam(defaultValue = "10") Integer size,
                          @RequestParam(required = false) String tuKhoa,
                          @RequestParam(required = false) Long maDanhMucId,
                          @RequestParam(required = false) Long maBoSuuTapId,
                          @RequestParam(required = false) String formDang,
                          @RequestParam(required = false) Boolean kichHoat,
                          @RequestParam(required = false) Boolean noiBat) {
        if (page == null || page < 0) {
            page = 0;
        }
        int pageSize = Math.max(1, Math.min(10, size == null ? 10 : size));
        Pageable pageable = PageRequest.of(page, pageSize, Sort.by("id").descending());
        Page<SanPham> sanPhamPage = sanPhamService.layDanhSachPhanTrang(
                tuKhoa, maDanhMucId, maBoSuuTapId, formDang, kichHoat, noiBat, pageable);

        var listDanhMuc = danhMucService.layTatCa();
        var listBoSuuTap = boSuuTapRepository.findAll(Sort.by("id").descending());

        model.addAttribute("listSanPham", sanPhamPage.getContent());
        model.addAttribute("pageData", sanPhamPage);
        model.addAttribute("listDanhMuc", listDanhMuc);
        model.addAttribute("listBoSuuTap", listBoSuuTap);

        if (!model.containsAttribute("sanPham")) {
            model.addAttribute("sanPham", new SanPham());
        }

        model.addAttribute("tongSanPham", sanPhamService.demTongSanPham());
        model.addAttribute("sanPhamDangBan", sanPhamService.demSanPhamDangBan());
        model.addAttribute("sanPhamNoiBat", sanPhamService.demSanPhamNoiBat());
        model.addAttribute("tongDanhMuc", listDanhMuc.size());

        model.addAttribute("page", page);
        model.addAttribute("pageSize", pageSize);
        model.addAttribute("totalPages", sanPhamPage.getTotalPages());
        model.addAttribute("tuKhoa", tuKhoa != null ? tuKhoa : "");
        model.addAttribute("maDanhMucLoc", maDanhMucId);
        model.addAttribute("maBoSuuTapLoc", maBoSuuTapId);
        String tenDanhMucLoc = (maDanhMucId == null || listDanhMuc == null) ? "" : listDanhMuc.stream()
                .filter(dm -> maDanhMucId.equals(dm.getId()))
                .map(dm -> dm.getDuongDanPhanCap() != null && !dm.getDuongDanPhanCap().isBlank()
                        ? dm.getDuongDanPhanCap() : dm.getTenDanhMuc())
                .findFirst().orElse("");
        String tenBoSuuTapLoc = (maBoSuuTapId == null || listBoSuuTap == null) ? "" : listBoSuuTap.stream()
                .filter(bst -> maBoSuuTapId.equals(bst.getId()))
                .map(BoSuuTap::getTenBoSuuTap)
                .findFirst().orElse("");
        model.addAttribute("tenDanhMucLoc", tenDanhMucLoc);
        model.addAttribute("tenBoSuuTapLoc", tenBoSuuTapLoc);
        model.addAttribute("formDangLoc", formDang != null ? formDang : "");
        model.addAttribute("kichHoatLoc", kichHoat);
        model.addAttribute("noiBatLoc", noiBat);
        boolean dangLoc = (tuKhoa != null && !tuKhoa.isBlank())
                || maDanhMucId != null
                || maBoSuuTapId != null
                || (formDang != null && !formDang.isBlank())
                || kichHoat != null
                || noiBat != null;
        model.addAttribute("dangLoc", dangLoc);

        UriComponentsBuilder listUrl = UriComponentsBuilder.fromPath("/admin/san-pham/hien-thi");
        if (page > 0) listUrl.queryParam("page", page);
        listUrl.queryParam("size", pageSize);
        if (tuKhoa != null && !tuKhoa.isBlank()) listUrl.queryParam("tuKhoa", tuKhoa);
        if (maDanhMucId != null) listUrl.queryParam("maDanhMucId", maDanhMucId);
        if (maBoSuuTapId != null) listUrl.queryParam("maBoSuuTapId", maBoSuuTapId);
        if (formDang != null && !formDang.isBlank()) listUrl.queryParam("formDang", formDang);
        if (kichHoat != null) listUrl.queryParam("kichHoat", kichHoat);
        if (noiBat != null) listUrl.queryParam("noiBat", noiBat);
        model.addAttribute("currentProductListUrl", listUrl.build().encode().toUriString());

        return "admin/san-pham/hien-thi";
    }

    public String hienThi(Model model,
                          Integer page,
                          Integer size,
                          String tuKhoa,
                          Long maDanhMucId,
                          Long maBoSuuTapId,
                          String formDang,
                          Boolean kichHoat) {
        return hienThi(model, page, size, tuKhoa, maDanhMucId, maBoSuuTapId, formDang, kichHoat, null);
    }

    public String hienThi(Model model,
                          Integer page,
                          String tuKhoa,
                          Long maDanhMucId,
                          Long maBoSuuTapId,
                          String formDang,
                          Boolean kichHoat) {
        return hienThi(model, page, 10, tuKhoa, maDanhMucId, maBoSuuTapId, formDang, kichHoat, null);
    }

    @GetMapping("/add")
    public String redirectAddGet() {
        return "redirect:/admin/san-pham/hien-thi";
    }

    /**
     * Xử lý thêm mới sản phẩm gắn với danh mục, chất liệu, form dáng, mô tả chi tiết (US08)
     * và hỗ trợ tải lên riêng biệt Ảnh đại diện chính (Cover Image) và Album ảnh phụ chi tiết.
     */
    @PostMapping("/add")
    public String add(@Valid @ModelAttribute("sanPham") SanPham sanPham,
                      BindingResult result,
                      @RequestParam(value = "fileAnhDaiDien", required = false) MultipartFile fileAnhDaiDien,
                      @RequestParam(value = "urlAnhDaiDien", required = false) String urlAnhDaiDien,
                      @RequestParam(value = "filesAnhPhu", required = false) MultipartFile[] filesAnhPhu,
                      @RequestParam(value = "urlsAnhPhu", required = false) String urlsAnhPhu,
                      @RequestParam(value = "filesAnh", required = false) MultipartFile[] filesAnh,
                      @RequestParam(value = "duongDanAnhUrl", required = false) String duongDanAnhUrl,
                      Model model,
                      RedirectAttributes redirectAttributes,
                      @RequestParam(defaultValue = "0") Integer page) {
        if (result.hasErrors()) {
            model.addAttribute("moModalThemSanPham", true);
            model.addAttribute("thongBaoLoi", "Dữ liệu sản phẩm chưa hợp lệ, vui lòng kiểm tra lại các trường báo đỏ!");
            return hienThi(model, page, null, null, null, null, null);
        }

        try {
            SanPham saved = sanPhamService.them(sanPham);

            boolean coAnhMoiTachBiet = (fileAnhDaiDien != null && !fileAnhDaiDien.isEmpty())
                    || (urlAnhDaiDien != null && !urlAnhDaiDien.isBlank())
                    || (filesAnhPhu != null && filesAnhPhu.length > 0)
                    || (urlsAnhPhu != null && !urlsAnhPhu.isBlank());

            if (coAnhMoiTachBiet) {
                sanPhamService.luuAnhChoSanPhamTachBiet(saved.getId(), fileAnhDaiDien, urlAnhDaiDien, filesAnhPhu, urlsAnhPhu);
            } else if ((filesAnh != null && filesAnh.length > 0) || (duongDanAnhUrl != null && !duongDanAnhUrl.isBlank())) {
                sanPhamService.luuDanhSachHinhAnhSanPham(saved.getId(), filesAnh, duongDanAnhUrl);
            }

            redirectAttributes.addFlashAttribute("thongBaoThanhCong",
                    "Thêm mới sản phẩm [" + saved.getMaSanPham() + " - " + saved.getTenSanPham() + "] thành công!");
            return "redirect:/admin/san-pham/hien-thi";
        } catch (IllegalArgumentException e) {
            model.addAttribute("moModalThemSanPham", true);
            model.addAttribute("thongBaoLoi", e.getMessage());
            return hienThi(model, page, null, null, null, null, null);
        }
    }

    /**
     * Xử lý thêm mới sản phẩm qua AJAX để giữ nguyên modal và ảnh đã chọn khi có lỗi.
     */
    @PostMapping(value = "/add", headers = "X-Requested-With=XMLHttpRequest", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<Map<String, Object>> addAjax(
            @Valid @ModelAttribute("sanPham") SanPham sanPham,
            BindingResult result,
            @RequestParam(value = "fileAnhDaiDien", required = false) MultipartFile fileAnhDaiDien,
            @RequestParam(value = "urlAnhDaiDien", required = false) String urlAnhDaiDien,
            @RequestParam(value = "filesAnhPhu", required = false) MultipartFile[] filesAnhPhu,
            @RequestParam(value = "urlsAnhPhu", required = false) String urlsAnhPhu,
            @RequestParam(value = "filesAnh", required = false) MultipartFile[] filesAnh,
            @RequestParam(value = "duongDanAnhUrl", required = false) String duongDanAnhUrl) {
        if (result.hasErrors()) {
            Map<String, String> fieldErrors = new LinkedHashMap<>();
            result.getFieldErrors().forEach(err -> fieldErrors.putIfAbsent(
                    err.getField(),
                    err.getDefaultMessage() != null ? err.getDefaultMessage() : "Giá trị không hợp lệ"
            ));
            return ResponseEntity.badRequest().body(Map.of(
                    "ok", false,
                    "message", "Dữ liệu sản phẩm chưa hợp lệ, vui lòng kiểm tra lại các trường báo đỏ!",
                    "fieldErrors", fieldErrors
            ));
        }

        try {
            SanPham saved = sanPhamService.them(sanPham);

            boolean coAnhMoiTachBiet = (fileAnhDaiDien != null && !fileAnhDaiDien.isEmpty())
                    || (urlAnhDaiDien != null && !urlAnhDaiDien.isBlank())
                    || (filesAnhPhu != null && filesAnhPhu.length > 0)
                    || (urlsAnhPhu != null && !urlsAnhPhu.isBlank());

            if (coAnhMoiTachBiet) {
                sanPhamService.luuAnhChoSanPhamTachBiet(saved.getId(), fileAnhDaiDien, urlAnhDaiDien, filesAnhPhu, urlsAnhPhu);
            } else if ((filesAnh != null && filesAnh.length > 0) || (duongDanAnhUrl != null && !duongDanAnhUrl.isBlank())) {
                sanPhamService.luuDanhSachHinhAnhSanPham(saved.getId(), filesAnh, duongDanAnhUrl);
            }

            return ResponseEntity.ok(Map.of(
                    "ok", true,
                    "message", "Thêm mới sản phẩm [" + saved.getMaSanPham() + " - " + saved.getTenSanPham() + "] thành công!",
                    "redirectUrl", "/admin/san-pham/hien-thi"
            ));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of(
                    "ok", false,
                    "message", e.getMessage(),
                    "fieldErrors", Map.of()
            ));
        }
    }

    /**
     * Kiểm tra trùng mã sản phẩm, tên sản phẩm, slug ở Bước 2 trước khi sang Bước 3.
     */
    @PostMapping(value = "/api/kiem-tra-buoc-2", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<Map<String, Object>> kiemTraBuoc2(@RequestBody(required = false) KiemTraBuoc2Request req) {
        Map<String, String> fieldErrors = sanPhamService.kiemTraTrungThongTin(
                req != null ? req.maSanPham() : null,
                req != null ? req.tenSanPham() : null,
                req != null ? req.duongDanSlug() : null
        );
        if (!fieldErrors.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of(
                    "ok", false,
                    "message", "Thông tin sản phẩm bị trùng lặp, vui lòng kiểm tra lại các trường báo đỏ!",
                    "fieldErrors", fieldErrors
            ));
        }
        return ResponseEntity.ok(Map.of(
                "ok", true,
                "fieldErrors", Map.of()
        ));
    }

    static String chuanHoaReturnUrlDanhSach(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) return null;
        String trimmed = rawUrl.trim();
        if (!trimmed.startsWith("/admin/san-pham/hien-thi")) return null;
        if (trimmed.startsWith("//")
                || trimmed.contains("://")
                || trimmed.contains("\\")
                || trimmed.chars().anyMatch(ch -> ch <= 0x20 || ch == '<' || ch == '>' || ch == '"' || ch == '\'')) {
            return null;
        }
        return trimmed;
    }

    static String taoCurrentProductViewUrl(Long id, String sanPhamReturnUrl) {
        if (id == null) return null;
        if (sanPhamReturnUrl == null) return "/admin/san-pham/view?id=" + id;
        return UriComponentsBuilder.fromPath("/admin/san-pham/view")
                .queryParam("id", id)
                .queryParam("returnUrl", "{returnUrl}")
                .encode()
                .buildAndExpand(sanPhamReturnUrl)
                .toUriString();
    }

    /**
     * Hiển thị màn hình chi tiết và cập nhật thông tin chung sản phẩm kèm bộ sưu tập ảnh sản phẩm.
     */
    @GetMapping("/view")
    public String view(Model model,
                       @RequestParam Long id,
                       @RequestParam(required = false) String returnUrl,
                       RedirectAttributes redirectAttributes) {
        String sanPhamReturnUrl = chuanHoaReturnUrlDanhSach(returnUrl);
        try {
            SanPham sp = sanPhamService.layTheoId(id);
            model.addAttribute("sanPham", sp);
            model.addAttribute("sanPhamReturnUrl", sanPhamReturnUrl);
            model.addAttribute("currentProductViewUrl", taoCurrentProductViewUrl(id, sanPhamReturnUrl));
            napDuLieuTrangChiTiet(model, id, null);
            return "admin/san-pham/view";
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", e.getMessage());
            return sanPhamReturnUrl != null ? "redirect:" + sanPhamReturnUrl : "redirect:/admin/san-pham/hien-thi";
        }
    }

    /**
     * Xử lý cập nhật thông tin chung sản phẩm (US08).
     */
    @PostMapping("/update")
    public String update(@Valid @ModelAttribute("sanPham") SanPham sanPham,
                         BindingResult result,
                         @RequestParam(value = "filesAnh", required = false) MultipartFile[] filesAnh,
                         @RequestParam(value = "duongDanAnhUrl", required = false) String duongDanAnhUrl,
                         @RequestParam(value = "returnUrl", required = false) String returnUrl,
                         Model model,
                         RedirectAttributes redirectAttributes) {
        String sanPhamReturnUrl = chuanHoaReturnUrlDanhSach(returnUrl);
        if (result.hasErrors()) {
            model.addAttribute("thongBaoLoi", "Dữ liệu cập nhật sản phẩm chưa hợp lệ, vui lòng kiểm tra lại!");
            model.addAttribute("sanPhamReturnUrl", sanPhamReturnUrl);
            model.addAttribute("currentProductViewUrl", taoCurrentProductViewUrl(sanPham.getId(), sanPhamReturnUrl));
            napDuLieuTrangChiTiet(model, sanPham.getId(), sanPham);
            return "admin/san-pham/view";
        }

        try {
            SanPham updated = sanPhamService.sua(sanPham.getId(), sanPham);
            boolean hasFiles = filesAnh != null && java.util.Arrays.stream(filesAnh).anyMatch(f -> f != null && !f.isEmpty());
            boolean hasUrls = duongDanAnhUrl != null && !duongDanAnhUrl.isBlank();
            if (hasFiles || hasUrls) {
                sanPhamService.luuDanhSachHinhAnhSanPham(updated.getId(), filesAnh, duongDanAnhUrl);
            }
            redirectAttributes.addFlashAttribute("thongBaoThanhCong",
                    "Cập nhật sản phẩm [" + updated.getMaSanPham() + " - " + updated.getTenSanPham() + "] thành công!");
            return sanPhamReturnUrl != null ? "redirect:" + sanPhamReturnUrl : "redirect:/admin/san-pham/hien-thi";
        } catch (IllegalArgumentException e) {
            model.addAttribute("thongBaoLoi", e.getMessage());
            model.addAttribute("sanPhamReturnUrl", sanPhamReturnUrl);
            model.addAttribute("currentProductViewUrl", taoCurrentProductViewUrl(sanPham.getId(), sanPhamReturnUrl));
            napDuLieuTrangChiTiet(model, sanPham.getId(), sanPham);
            return "admin/san-pham/view";
        }
    }

    private void napDuLieuTrangChiTiet(Model model, Long sanPhamId, SanPham formTarget) {
        model.addAttribute("listDanhMuc", danhMucService.layTatCa());
        model.addAttribute("listBoSuuTap", boSuuTapRepository.findAll(Sort.by("id").descending()));
        if (sanPhamId == null) {
            model.addAttribute("danhSachHinhAnh", List.of());
            model.addAttribute("danhSachAnhPhu", List.of());
            return;
        }
        model.addAttribute("anhDaiDien", sanPhamService.layAnhDaiDienSanPham(sanPhamId));
        model.addAttribute("danhSachAnhPhu", sanPhamService.layDanhSachAnhPhuSanPham(sanPhamId));
        model.addAttribute("danhSachHinhAnh", sanPhamService.layDanhSachHinhAnhSanPham(sanPhamId));
        if (formTarget != null) {
            try {
                SanPham persisted = sanPhamService.layTheoId(sanPhamId);
                if (formTarget.getGiaCoBan() == null) {
                    formTarget.setGiaCoBan(persisted.getGiaCoBan());
                }
                formTarget.setSoBienThe(persisted.getSoBienThe());
            } catch (Exception ignored) {
            }
        }
    }

    /**
     * Đổi nhanh trạng thái Kinh doanh (Đang mở bán / Ngưng bán).
     */
    @GetMapping("/doi-trang-thai")
    public String doiTrangThai(@RequestParam Long id, RedirectAttributes redirectAttributes) {
        try {
            SanPham sp = sanPhamService.doiTrangThai(id);
            String trangThaiText = Boolean.TRUE.equals(sp.getKichHoat()) ? "ĐANG MỞ BÁN" : "NGỪNG KINH DOANH";
            redirectAttributes.addFlashAttribute("thongBaoThanhCong",
                    "Đã chuyển trạng thái sản phẩm [" + sp.getTenSanPham() + "] sang: " + trangThaiText);
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", e.getMessage());
        }
        return "redirect:/admin/san-pham/hien-thi";
    }

    /**
     * API chuyển đổi nhanh trạng thái mở bán/ngưng bán của sản phẩm qua POST JSON.
     */
    @PostMapping(value = "/api/trang-thai", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<Map<String, Object>> apiDoiTrangThai(
            @RequestBody(required = false) SanPhamTrangThaiRequest request) {
        if (request == null || request.id() == null) {
            return ResponseEntity.badRequest().body(Map.of("message", "Thiếu ID sản phẩm cần đổi trạng thái."));
        }
        try {
            SanPham sp = sanPhamService.doiTrangThai(request.id());
            boolean active = Boolean.TRUE.equals(sp.getKichHoat());
            return ResponseEntity.ok(Map.of(
                    "id", sp.getId(),
                    "tenSanPham", sp.getTenSanPham() != null ? sp.getTenSanPham() : "",
                    "kichHoat", active,
                    "statusLabel", active ? "Đang mở bán" : "Ngưng bán"
            ));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    /**
     * API bật/tắt nhanh trạng thái Sản phẩm nổi bật qua POST JSON.
     */
    @PostMapping(value = "/api/noi-bat", consumes = MediaType.APPLICATION_JSON_VALUE, produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<Map<String, Object>> apiDoiNoiBat(
            @RequestBody(required = false) SanPhamTrangThaiRequest request) {
        if (request == null || request.id() == null) {
            return ResponseEntity.badRequest().body(Map.of("message", "Thiếu ID sản phẩm cần cập nhật nổi bật."));
        }
        try {
            SanPham sp = sanPhamService.doiNoiBat(request.id());
            boolean featured = Boolean.TRUE.equals(sp.getNoiBat());
            return ResponseEntity.ok(Map.of(
                    "id", sp.getId(),
                    "tenSanPham", sp.getTenSanPham() != null ? sp.getTenSanPham() : "",
                    "noiBat", featured,
                    "sanPhamNoiBat", sanPhamService.demSanPhamNoiBat()
            ));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message", e.getMessage()));
        }
    }

    /**
     * Đổi nhanh trạng thái Sản phẩm nổi bật (Best Seller / Thường).
     */
    @GetMapping("/doi-noi-bat")
    public String doiNoiBat(@RequestParam Long id, RedirectAttributes redirectAttributes) {
        try {
            SanPham sp = sanPhamService.doiNoiBat(id);
            String noiBatText = Boolean.TRUE.equals(sp.getNoiBat()) ? "SẢN PHẨM NỔI BẬT (BEST SELLER)" : "SẢN PHẨM THƯỜNG";
            redirectAttributes.addFlashAttribute("thongBaoThanhCong",
                    "Đã cập nhật đánh dấu sản phẩm [" + sp.getTenSanPham() + "] thành: " + noiBatText);
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", e.getMessage());
        }
        return "redirect:/admin/san-pham/hien-thi";
    }

    /**
     * Xử lý xóa sản phẩm (Bảo vệ toàn vẹn nếu sản phẩm đang có biến thể, hình ảnh hoặc nằm trong combo).
     */
    @GetMapping("/delete")
    public String delete(@RequestParam Long id, RedirectAttributes redirectAttributes) {
        try {
            sanPhamService.xoa(id);
            redirectAttributes.addFlashAttribute("thongBaoThanhCong", "Xóa sản phẩm thành công!");
        } catch (IllegalStateException | IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", e.getMessage());
        }
        return "redirect:/admin/san-pham/hien-thi";
    }

    /**
     * Thao tác hàng loạt trên danh sách ID sản phẩm được chọn (Mở bán hoặc Ngừng kinh doanh).
     */
    @PostMapping("/thao-tac-hang-loat")
    public String thaoTacHangLoat(@RequestParam(name = "ids", required = false) List<Long> ids,
                                  @RequestParam(name = "hanhDong", required = false) String hanhDong,
                                  @RequestParam(name = "returnUrl", required = false) String returnUrl,
                                  RedirectAttributes redirectAttributes) {
        String safeReturnUrl = chuanHoaReturnUrlDanhSach(returnUrl);
        String redirectTarget = safeReturnUrl != null ? "redirect:" + safeReturnUrl : "redirect:/admin/san-pham/hien-thi";

        if (hanhDong == null || hanhDong.isBlank()) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", "Hành động thao tác hàng loạt không hợp lệ!");
            return redirectTarget;
        }

        if (ids == null || ids.isEmpty()) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", "Vui lòng tích chọn ít nhất một sản phẩm để thao tác hàng loạt!");
            return redirectTarget;
        }

        boolean batHoatDong = "KICH_HOAT".equalsIgnoreCase(hanhDong);
        int soLuong = 0;
        for (Long id : ids) {
            try {
                SanPham sp = sanPhamService.layTheoId(id);
                if (sp != null && !Boolean.valueOf(batHoatDong).equals(sp.getKichHoat())) {
                    sanPhamService.doiTrangThai(id);
                    soLuong++;
                }
            } catch (Exception ignored) {
            }
        }

        String trangThaiMoi = batHoatDong ? "ĐANG MỞ BÁN" : "NGỪNG KINH DOANH";
        redirectAttributes.addFlashAttribute("thongBaoThanhCong",
                "Đã chuyển trạng thái " + soLuong + " sản phẩm đã chọn sang: " + trangThaiMoi + " thành công!");
        return redirectTarget;
    }

    // =========================================================================
    // QUẢN LÝ ALBUM HÌNH ẢNH SẢN PHẨM (ẢNH BÌA & ẢNH PHỤ CHUẨN SÀN TMĐT SIMPLAIN)
    // =========================================================================

    /**
     * Upload bổ sung hình ảnh (File hoặc URL) cho sản phẩm từ trang Chi tiết (view.html).
     */
    @PostMapping("/upload-anh")
    public String uploadAnh(@RequestParam Long id,
                            @RequestParam(value = "filesAnh", required = false) MultipartFile[] filesAnh,
                            @RequestParam(value = "duongDanAnhUrl", required = false) String duongDanAnhUrl,
                            RedirectAttributes redirectAttributes) {
        try {
            int soAnh = sanPhamService.luuDanhSachHinhAnhSanPham(id, filesAnh, duongDanAnhUrl);
            redirectAttributes.addFlashAttribute("thongBaoThanhCong",
                    "Đã tải lên thành công " + soAnh + " hình ảnh cho sản phẩm!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", e.getMessage());
        }
        return "redirect:/admin/san-pham/view?id=" + id;
    }

    /**
     * Cập nhật riêng Ảnh đại diện chính (Cover Image) cho sản phẩm từ trang Chi tiết (view.html).
     */
    @PostMapping("/cap-nhat-anh-dai-dien")
    public String capNhatAnhDaiDien(@RequestParam Long sanPhamId,
                                    @RequestParam(value = "fileAnhDaiDien", required = false) MultipartFile fileAnhDaiDien,
                                    @RequestParam(value = "urlAnhDaiDien", required = false) String urlAnhDaiDien,
                                    RedirectAttributes redirectAttributes) {
        try {
            sanPhamService.capNhatAnhDaiDienSanPham(sanPhamId, fileAnhDaiDien, urlAnhDaiDien);
            redirectAttributes.addFlashAttribute("thongBaoThanhCong", "Đã cập nhật Ảnh đại diện chính cho sản phẩm thành công!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", e.getMessage());
        }
        return "redirect:/admin/san-pham/view?id=" + sanPhamId;
    }

    /**
     * Tải lên bổ sung các Ảnh phụ chi tiết cho sản phẩm từ trang Chi tiết (view.html).
     */
    @PostMapping("/them-anh-phu")
    public String themAnhPhu(@RequestParam Long sanPhamId,
                             @RequestParam(value = "filesAnhPhu", required = false) MultipartFile[] filesAnhPhu,
                             @RequestParam(value = "urlsAnhPhu", required = false) String urlsAnhPhu,
                             RedirectAttributes redirectAttributes) {
        try {
            int count = sanPhamService.themAnhPhuChoSanPham(sanPhamId, filesAnhPhu, urlsAnhPhu);
            redirectAttributes.addFlashAttribute("thongBaoThanhCong", "Đã thêm thành công " + count + " ảnh phụ vào Album!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", e.getMessage());
        }
        return "redirect:/admin/san-pham/view?id=" + sanPhamId;
    }

    /**
     * Đặt ảnh được chọn làm Ảnh bìa / Ảnh đại diện chính cho sản phẩm.
     */
    @GetMapping("/chon-anh-dai-dien")
    public String chonAnhDaiDien(@RequestParam Long hinhAnhId,
                                 @RequestParam Long sanPhamId,
                                 RedirectAttributes redirectAttributes) {
        try {
            sanPhamService.datAnhDaiDienSanPham(sanPhamId, hinhAnhId);
            redirectAttributes.addFlashAttribute("thongBaoThanhCong",
                    "Đã đặt làm Ảnh bìa (Ảnh đại diện chính) sản phẩm thành công!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", e.getMessage());
        }
        return "redirect:/admin/san-pham/view?id=" + sanPhamId;
    }

    /**
     * Xóa một hình ảnh khỏi sản phẩm.
     */
    @GetMapping("/xoa-anh")
    public String xoaAnh(@RequestParam Long hinhAnhId,
                         @RequestParam Long sanPhamId,
                         RedirectAttributes redirectAttributes) {
        try {
            sanPhamService.xoaHinhAnhSanPham(sanPhamId, hinhAnhId);
            redirectAttributes.addFlashAttribute("thongBaoThanhCong", "Đã xóa hình ảnh khỏi sản phẩm thành công!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", e.getMessage());
        }
        return "redirect:/admin/san-pham/view?id=" + sanPhamId;
    }

    /**
     * Thay đổi vị trí / thứ tự hiển thị của hình ảnh sản phẩm.
     */
    @GetMapping("/doi-thu-tu-anh")
    public String doiThuTuAnh(@RequestParam Long hinhAnhId,
                              @RequestParam Long sanPhamId,
                              @RequestParam String huongDi,
                              RedirectAttributes redirectAttributes) {
        try {
            sanPhamService.doiThuTuHinhAnhSanPham(sanPhamId, hinhAnhId, huongDi);
            redirectAttributes.addFlashAttribute("thongBaoThanhCong", "Đã cập nhật thứ tự hình ảnh thành công!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", e.getMessage());
        }
        return "redirect:/admin/san-pham/view?id=" + sanPhamId;
    }

    // =========================================================================
    // REST API DÀNH CHO POPUP MODAL QUẢN LÝ ẢNH NHANH TRÊN DANH SÁCH (hien-thi.html)
    // =========================================================================

    /**
     * Lấy danh sách ảnh của sản phẩm qua AJAX (tách riêng ảnh đại diện và ảnh phụ).
     */
    @GetMapping("/api/danh-sach-anh")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> apiLayDanhSachAnh(@RequestParam Long sanPhamId) {
        Map<String, Object> resp = new HashMap<>();
        try {
            SanPham sp = sanPhamService.layTheoId(sanPhamId);
            List<HinhAnh> ds = sanPhamService.layDanhSachHinhAnhSanPham(sanPhamId);
            HinhAnh daiDien = sanPhamService.layAnhDaiDienSanPham(sanPhamId);
            List<HinhAnh> dsPhu = sanPhamService.layDanhSachAnhPhuSanPham(sanPhamId);

            resp.put("success", true);
            resp.put("sanPhamId", sp.getId());
            resp.put("maSanPham", sp.getMaSanPham());
            resp.put("tenSanPham", sp.getTenSanPham());
            resp.put("anhDaiDienUrl", sp.getAnhDaiDienUrl());
            resp.put("anhDaiDien", daiDien);
            resp.put("danhSachAnhPhu", dsPhu);
            resp.put("danhSachHinhAnh", ds);
            return ResponseEntity.ok(resp);
        } catch (Exception e) {
            resp.put("success", false);
            resp.put("message", e.getMessage());
            return ResponseEntity.badRequest().body(resp);
        }
    }

    /**
     * Cập nhật riêng Ảnh đại diện qua AJAX.
     */
    @PostMapping("/api/cap-nhat-anh-dai-dien")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> apiCapNhatAnhDaiDien(
            @RequestParam Long sanPhamId,
            @RequestParam(value = "fileAnhDaiDien", required = false) MultipartFile fileAnhDaiDien,
            @RequestParam(value = "urlAnhDaiDien", required = false) String urlAnhDaiDien) {
        Map<String, Object> resp = new HashMap<>();
        try {
            sanPhamService.capNhatAnhDaiDienSanPham(sanPhamId, fileAnhDaiDien, urlAnhDaiDien);
            List<HinhAnh> ds = sanPhamService.layDanhSachHinhAnhSanPham(sanPhamId);
            HinhAnh daiDien = sanPhamService.layAnhDaiDienSanPham(sanPhamId);
            List<HinhAnh> dsPhu = sanPhamService.layDanhSachAnhPhuSanPham(sanPhamId);
            SanPham sp = sanPhamService.layTheoId(sanPhamId);
            resp.put("success", true);
            resp.put("message", "Đã cập nhật Ảnh đại diện chính thành công!");
            resp.put("anhDaiDien", daiDien);
            resp.put("danhSachAnhPhu", dsPhu);
            resp.put("danhSachHinhAnh", ds);
            resp.put("anhDaiDienUrl", sp.getAnhDaiDienUrl());
            return ResponseEntity.ok(resp);
        } catch (Exception e) {
            resp.put("success", false);
            resp.put("message", e.getMessage());
            return ResponseEntity.badRequest().body(resp);
        }
    }

    /**
     * Thêm riêng Ảnh phụ qua AJAX.
     */
    @PostMapping("/api/them-anh-phu")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> apiThemAnhPhu(
            @RequestParam Long sanPhamId,
            @RequestParam(value = "filesAnhPhu", required = false) MultipartFile[] filesAnhPhu,
            @RequestParam(value = "urlsAnhPhu", required = false) String urlsAnhPhu) {
        Map<String, Object> resp = new HashMap<>();
        try {
            int count = sanPhamService.themAnhPhuChoSanPham(sanPhamId, filesAnhPhu, urlsAnhPhu);
            List<HinhAnh> ds = sanPhamService.layDanhSachHinhAnhSanPham(sanPhamId);
            HinhAnh daiDien = sanPhamService.layAnhDaiDienSanPham(sanPhamId);
            List<HinhAnh> dsPhu = sanPhamService.layDanhSachAnhPhuSanPham(sanPhamId);
            SanPham sp = sanPhamService.layTheoId(sanPhamId);
            resp.put("success", true);
            resp.put("message", "Đã thêm thành công " + count + " ảnh phụ vào Album!");
            resp.put("anhDaiDien", daiDien);
            resp.put("danhSachAnhPhu", dsPhu);
            resp.put("danhSachHinhAnh", ds);
            resp.put("anhDaiDienUrl", sp.getAnhDaiDienUrl());
            return ResponseEntity.ok(resp);
        } catch (Exception e) {
            resp.put("success", false);
            resp.put("message", e.getMessage());
            return ResponseEntity.badRequest().body(resp);
        }
    }

    /**
     * Upload ảnh mới qua AJAX trong popup modal (hỗ trợ cả chọn làm ảnh đại diện).
     */
    @PostMapping("/api/upload-anh")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> apiUploadAnh(@RequestParam Long sanPhamId,
                                                            @RequestParam(value = "filesAnh", required = false) MultipartFile[] filesAnh,
                                                            @RequestParam(value = "duongDanAnhUrl", required = false) String duongDanAnhUrl,
                                                            @RequestParam(value = "laAnhDaiDien", required = false) Boolean laAnhDaiDien) {
        Map<String, Object> resp = new HashMap<>();
        try {
            if (Boolean.TRUE.equals(laAnhDaiDien)) {
                MultipartFile fileDauTien = (filesAnh != null && filesAnh.length > 0) ? filesAnh[0] : null;
                sanPhamService.capNhatAnhDaiDienSanPham(sanPhamId, fileDauTien, duongDanAnhUrl);
            } else {
                sanPhamService.luuDanhSachHinhAnhSanPham(sanPhamId, filesAnh, duongDanAnhUrl);
            }
            List<HinhAnh> ds = sanPhamService.layDanhSachHinhAnhSanPham(sanPhamId);
            HinhAnh daiDien = sanPhamService.layAnhDaiDienSanPham(sanPhamId);
            List<HinhAnh> dsPhu = sanPhamService.layDanhSachAnhPhuSanPham(sanPhamId);
            SanPham sp = sanPhamService.layTheoId(sanPhamId);
            resp.put("success", true);
            resp.put("message", "Đã cập nhật hình ảnh thành công!");
            resp.put("anhDaiDien", daiDien);
            resp.put("danhSachAnhPhu", dsPhu);
            resp.put("danhSachHinhAnh", ds);
            resp.put("anhDaiDienUrl", sp.getAnhDaiDienUrl());
            return ResponseEntity.ok(resp);
        } catch (Exception e) {
            resp.put("success", false);
            resp.put("message", e.getMessage());
            return ResponseEntity.badRequest().body(resp);
        }
    }

    /**
     * Chọn ảnh bìa qua AJAX.
     */
    @PostMapping("/api/chon-anh-dai-dien")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> apiChonAnhDaiDien(@RequestParam Long sanPhamId,
                                                                 @RequestParam Long hinhAnhId) {
        Map<String, Object> resp = new HashMap<>();
        try {
            sanPhamService.datAnhDaiDienSanPham(sanPhamId, hinhAnhId);
            List<HinhAnh> ds = sanPhamService.layDanhSachHinhAnhSanPham(sanPhamId);
            SanPham sp = sanPhamService.layTheoId(sanPhamId);
            resp.put("success", true);
            resp.put("message", "Đã đặt làm Ảnh bìa chính thành công!");
            resp.put("danhSachHinhAnh", ds);
            resp.put("anhDaiDienUrl", sp.getAnhDaiDienUrl());
            return ResponseEntity.ok(resp);
        } catch (Exception e) {
            resp.put("success", false);
            resp.put("message", e.getMessage());
            return ResponseEntity.badRequest().body(resp);
        }
    }

    /**
     * Xóa ảnh qua AJAX.
     */
    @PostMapping("/api/xoa-anh")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> apiXoaAnh(@RequestParam Long sanPhamId,
                                                         @RequestParam Long hinhAnhId) {
        Map<String, Object> resp = new HashMap<>();
        try {
            sanPhamService.xoaHinhAnhSanPham(sanPhamId, hinhAnhId);
            List<HinhAnh> ds = sanPhamService.layDanhSachHinhAnhSanPham(sanPhamId);
            SanPham sp = sanPhamService.layTheoId(sanPhamId);
            resp.put("success", true);
            resp.put("message", "Đã xóa hình ảnh thành công!");
            resp.put("danhSachHinhAnh", ds);
            resp.put("anhDaiDienUrl", sp.getAnhDaiDienUrl());
            return ResponseEntity.ok(resp);
        } catch (Exception e) {
            resp.put("success", false);
            resp.put("message", e.getMessage());
            return ResponseEntity.badRequest().body(resp);
        }
    }

    /**
     * Đổi vị trí ảnh qua AJAX.
     */
    @PostMapping("/api/doi-thu-tu-anh")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> apiDoiThuTuAnh(@RequestParam Long sanPhamId,
                                                              @RequestParam Long hinhAnhId,
                                                              @RequestParam String huongDi) {
        Map<String, Object> resp = new HashMap<>();
        try {
            sanPhamService.doiThuTuHinhAnhSanPham(sanPhamId, hinhAnhId, huongDi);
            List<HinhAnh> ds = sanPhamService.layDanhSachHinhAnhSanPham(sanPhamId);
            SanPham sp = sanPhamService.layTheoId(sanPhamId);
            resp.put("success", true);
            resp.put("message", "Đã di chuyển vị trí ảnh thành công!");
            resp.put("danhSachHinhAnh", ds);
            resp.put("anhDaiDienUrl", sp.getAnhDaiDienUrl());
            return ResponseEntity.ok(resp);
        } catch (Exception e) {
            resp.put("success", false);
            resp.put("message", e.getMessage());
            return ResponseEntity.badRequest().body(resp);
        }
    }
}
