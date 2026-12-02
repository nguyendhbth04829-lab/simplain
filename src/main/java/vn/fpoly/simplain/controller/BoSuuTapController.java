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
import vn.fpoly.simplain.entity.BoSuuTap;
import vn.fpoly.simplain.entity.SanPham;
import vn.fpoly.simplain.service.BoSuuTapService;
import vn.fpoly.simplain.service.DanhMucService;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Controller MVC Quản lý Bộ sưu tập thời trang kèm Banner chiến dịch & Gán sản phẩm (US06).
 */
@Controller
@RequestMapping("/admin/bo-suu-tap")
public class BoSuuTapController {

    private final BoSuuTapService boSuuTapService;

    @Autowired
    private DanhMucService danhMucService;

    @Autowired
    public BoSuuTapController(BoSuuTapService boSuuTapService) {
        this.boSuuTapService = boSuuTapService;
    }

    public record BoSuuTapTrangThaiRequest(Long id) {}

    /**
     * Hiển thị danh sách bộ sưu tập có phân trang, tìm kiếm và lọc trạng thái, banner, sản phẩm.
     */
    @GetMapping({"", "/", "/hien-thi"})
    public String hienThi(Model model,
                          @RequestParam(defaultValue = "0") Integer page,
                          @RequestParam(defaultValue = "10") Integer size,
                          @RequestParam(required = false) String ten,
                          @RequestParam(required = false) Boolean kichHoat,
                          @RequestParam(required = false) Boolean coBanner,
                          @RequestParam(required = false) Boolean coSanPham) {
        if (page == null || page < 0) {
            page = 0;
        }
        int pageSize = Math.max(1, Math.min(10, size == null ? 10 : size));
        Pageable pageable = PageRequest.of(page, pageSize, Sort.by("id").descending());
        Page<BoSuuTap> boSuuTapPage = boSuuTapService.layDanhSachPhanTrang(ten, kichHoat, coBanner, coSanPham, pageable);

        model.addAttribute("listBoSuuTap", boSuuTapPage.getContent());
        model.addAttribute("pageData", boSuuTapPage);
        model.addAttribute("thongKe", boSuuTapService.demThongKe());
        if (!model.containsAttribute("boSuuTap")) {
            model.addAttribute("boSuuTap", new BoSuuTap());
        }
        model.addAttribute("page", page);
        model.addAttribute("pageSize", pageSize);
        model.addAttribute("totalPages", boSuuTapPage.getTotalPages());
        model.addAttribute("ten", ten != null ? ten : "");
        model.addAttribute("kichHoatLoc", kichHoat);
        model.addAttribute("coBannerLoc", coBanner);
        model.addAttribute("coSanPhamLoc", coSanPham);
        boolean dangLoc = (ten != null && !ten.isBlank()) || kichHoat != null || coBanner != null || coSanPham != null;
        model.addAttribute("dangLoc", dangLoc);

        return "admin/bo-suu-tap/hien-thi";
    }

    public String hienThi(Model model,
                          Integer page,
                          Integer size,
                          String ten,
                          Boolean kichHoat) {
        return hienThi(model, page, size, ten, kichHoat, null, null);
    }

    /**
     * Điều hướng GET /add (ví dụ khi tải lại trang sau khi submit lỗi) về danh sách bộ sưu tập.
     */
    @GetMapping("/add")
    public String redirectAddGet() {
        return "redirect:/admin/bo-suu-tap/hien-thi";
    }

    /**
     * Xử lý thêm mới bộ sưu tập kèm upload ảnh Banner.
     */
    @PostMapping("/add")
    public String add(@Valid @ModelAttribute("boSuuTap") BoSuuTap boSuuTap,
                      BindingResult result,
                      Model model,
                      RedirectAttributes redirectAttributes,
                      @RequestParam(defaultValue = "0") Integer page,
                      @RequestParam(value = "fileBanner", required = false) MultipartFile fileBanner) {
        if (result.hasErrors()) {
            model.addAttribute("thongBaoLoi", "Dữ liệu bộ sưu tập chưa hợp lệ, vui lòng kiểm tra lại các trường báo đỏ!");
            return hienThi(model, page, 10, null, null);
        }

        try {
            BoSuuTap saved = boSuuTapService.them(boSuuTap, fileBanner);
            redirectAttributes.addFlashAttribute("thongBaoThanhCong",
                    "Thêm mới bộ sưu tập [" + saved.getTenBoSuuTap() + "] thành công!");
            return "redirect:/admin/bo-suu-tap/hien-thi";
        } catch (IllegalArgumentException | IllegalStateException e) {
            model.addAttribute("thongBaoLoi", e.getMessage());
            return hienThi(model, page, 10, null, null);
        }
    }

    /**
     * Xử lý thêm mới bộ sưu tập qua AJAX để giữ nguyên modal và ảnh banner đã chọn khi có lỗi.
     */
    @PostMapping(value = "/add", headers = "X-Requested-With=XMLHttpRequest", produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<Map<String, Object>> addAjax(
            @Valid @ModelAttribute("boSuuTap") BoSuuTap boSuuTap,
            BindingResult result,
            @RequestParam(value = "fileBanner", required = false) MultipartFile fileBanner) {
        if (result.hasErrors()) {
            Map<String, String> fieldErrors = new LinkedHashMap<>();
            result.getFieldErrors().forEach(err -> fieldErrors.putIfAbsent(
                    err.getField(),
                    err.getDefaultMessage() != null ? err.getDefaultMessage() : "Giá trị không hợp lệ"
            ));
            return ResponseEntity.badRequest().body(Map.of(
                    "ok", false,
                    "message", "Dữ liệu bộ sưu tập chưa hợp lệ, vui lòng kiểm tra lại các trường báo đỏ!",
                    "fieldErrors", fieldErrors
            ));
        }

        try {
            BoSuuTap saved = boSuuTapService.them(boSuuTap, fileBanner);
            return ResponseEntity.ok(Map.of(
                    "ok", true,
                    "message", "Thêm mới bộ sưu tập [" + saved.getTenBoSuuTap() + "] thành công!",
                    "redirectUrl", "/admin/bo-suu-tap/hien-thi"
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
     * Hiển thị màn hình chi tiết, cập nhật bộ sưu tập và danh sách sản phẩm thuộc BST.
     */
    @GetMapping("/view")
    public String view(Model model,
                       @RequestParam Long id,
                       RedirectAttributes redirectAttributes) {
        try {
            BoSuuTap bst = boSuuTapService.layTheoId(id);
            model.addAttribute("boSuuTap", bst);

            List<SanPham> sanPhamTrongBST = boSuuTapService.layDanhSachSanPhamTrongBST(id);
            model.addAttribute("danhSachSanPhamTrongBST", sanPhamTrongBST);

            List<SanPham> sanPhamKhaDung = boSuuTapService.layDanhSachSanPhamKhaDung(id, null, null);
            model.addAttribute("danhSachSanPhamKhaDung", sanPhamKhaDung);

            if (danhMucService != null) {
                model.addAttribute("danhSachDanhMuc", danhMucService.layTatCa());
            }

            return "admin/bo-suu-tap/view";
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", e.getMessage());
            return "redirect:/admin/bo-suu-tap/hien-thi";
        }
    }

    /**
     * Thêm các sản phẩm được chọn vào bộ sưu tập.
     */
    @PostMapping("/them-san-pham")
    public String themSanPham(@RequestParam("boSuuTapId") Long boSuuTapId,
                              @RequestParam(name = "sanPhamIds", required = false) List<Long> sanPhamIds,
                              RedirectAttributes redirectAttributes) {
        if (sanPhamIds == null || sanPhamIds.isEmpty()) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", "Vui lòng tích chọn ít nhất 1 sản phẩm để thêm vào bộ sưu tập!");
            return "redirect:/admin/bo-suu-tap/view?id=" + boSuuTapId;
        }

        try {
            int soLuong = boSuuTapService.themSanPhamVaoBoSuuTap(boSuuTapId, sanPhamIds);
            redirectAttributes.addFlashAttribute("thongBaoThanhCong",
                    "Đã thêm thành công " + soLuong + " sản phẩm vào bộ sưu tập!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", e.getMessage());
        }
        return "redirect:/admin/bo-suu-tap/view?id=" + boSuuTapId;
    }

    /**
     * Gỡ bỏ sản phẩm khỏi bộ sưu tập.
     */
    @RequestMapping(value = "/xoa-san-pham", method = {RequestMethod.POST, RequestMethod.GET})
    public String xoaSanPham(@RequestParam("boSuuTapId") Long boSuuTapId,
                             @RequestParam("sanPhamId") Long sanPhamId,
                             RedirectAttributes redirectAttributes) {
        try {
            boSuuTapService.xoaSanPhamKhoiBoSuuTap(boSuuTapId, sanPhamId);
            redirectAttributes.addFlashAttribute("thongBaoThanhCong", "Đã gỡ sản phẩm khỏi bộ sưu tập thành công!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", e.getMessage());
        }
        return "redirect:/admin/bo-suu-tap/view?id=" + boSuuTapId;
    }

    /**
     * Xử lý cập nhật bộ sưu tập và thay đổi / gỡ bỏ / giữ nguyên ảnh Banner.
     */
    @PostMapping("/update")
    public String update(@Valid @ModelAttribute("boSuuTap") BoSuuTap boSuuTap,
                         BindingResult result,
                         Model model,
                         RedirectAttributes redirectAttributes,
                         @RequestParam(value = "fileBanner", required = false) MultipartFile fileBanner,
                         @RequestParam(name = "xoaBanner", defaultValue = "false") boolean xoaBanner) {
        if (result.hasErrors()) {
            model.addAttribute("thongBaoLoi", "Dữ liệu cập nhật bộ sưu tập chưa hợp lệ, vui lòng kiểm tra lại!");
            try {
                model.addAttribute("danhSachSanPhamTrongBST", boSuuTapService.layDanhSachSanPhamTrongBST(boSuuTap.getId()));
                model.addAttribute("danhSachSanPhamKhaDung", boSuuTapService.layDanhSachSanPhamKhaDung(boSuuTap.getId(), null, null));
                if (danhMucService != null) {
                    model.addAttribute("danhSachDanhMuc", danhMucService.layTatCa());
                }
            } catch (Exception ignored) {
            }
            return "admin/bo-suu-tap/view";
        }

        try {
            BoSuuTap updated = boSuuTapService.sua(boSuuTap.getId(), boSuuTap, fileBanner, xoaBanner);
            redirectAttributes.addFlashAttribute("thongBaoThanhCong",
                    "Cập nhật bộ sưu tập [" + updated.getTenBoSuuTap() + "] thành công!");
            return "redirect:/admin/bo-suu-tap/hien-thi";
        } catch (IllegalArgumentException | IllegalStateException e) {
            model.addAttribute("thongBaoLoi", e.getMessage());
            try {
                model.addAttribute("danhSachSanPhamTrongBST", boSuuTapService.layDanhSachSanPhamTrongBST(boSuuTap.getId()));
                model.addAttribute("danhSachSanPhamKhaDung", boSuuTapService.layDanhSachSanPhamKhaDung(boSuuTap.getId(), null, null));
                if (danhMucService != null) {
                    model.addAttribute("danhSachDanhMuc", danhMucService.layTatCa());
                }
            } catch (Exception ignored) {
            }
            return "admin/bo-suu-tap/view";
        }
    }

    @PostMapping(value = "/api/trang-thai", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<Map<String, Object>> doiTrangThaiJson(
            @RequestBody(required = false) BoSuuTapTrangThaiRequest request) {
        Long id = request == null ? null : request.id();
        if (id == null) {
            return ResponseEntity.badRequest().body(Map.of("message", "ID bộ sưu tập không được để trống."));
        }
        try {
            BoSuuTap bst = boSuuTapService.doiTrangThai(id);
            return ResponseEntity.ok(Map.of(
                    "id", id,
                    "kichHoat", Boolean.TRUE.equals(bst.getKichHoat()),
                    "tenBoSuuTap", bst.getTenBoSuuTap() == null ? "" : bst.getTenBoSuuTap()));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message",
                    e.getMessage() == null ? "Không thể cập nhật trạng thái bộ sưu tập." : e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(Map.of(
                    "message", "Không thể cập nhật trạng thái bộ sưu tập."));
        }
    }

    /**
     * Đổi nhanh trạng thái Kích hoạt / Đã ẩn của bộ sưu tập.
     */
    @GetMapping("/doi-trang-thai")
    public String doiTrangThai(@RequestParam Long id, RedirectAttributes redirectAttributes) {
        try {
            BoSuuTap bst = boSuuTapService.doiTrangThai(id);
            String trangThaiText = Boolean.TRUE.equals(bst.getKichHoat()) ? "HOẠT ĐỘNG" : "ĐÃ ẨN";
            redirectAttributes.addFlashAttribute("thongBaoThanhCong",
                    "Đã chuyển trạng thái bộ sưu tập [" + bst.getTenBoSuuTap() + "] sang: " + trangThaiText);
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", e.getMessage());
        }
        return "redirect:/admin/bo-suu-tap/hien-thi";
    }

    /**
     * Xử lý xóa bộ sưu tập (Chặn xóa nếu đang có sản phẩm thuộc bộ sưu tập này).
     */
    @GetMapping("/delete")
    public String delete(@RequestParam Long id, RedirectAttributes redirectAttributes) {
        try {
            boSuuTapService.xoa(id);
            redirectAttributes.addFlashAttribute("thongBaoThanhCong", "Xóa bộ sưu tập thành công!");
        } catch (IllegalStateException | IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", e.getMessage());
        }
        return "redirect:/admin/bo-suu-tap/hien-thi";
    }

    /**
     * Thao tác hàng loạt trên danh sách ID bộ sưu tập được chọn (Kích hoạt hoặc Ẩn).
     */
    @PostMapping("/thao-tac-hang-loat")
    public String thaoTacHangLoat(@RequestParam(name = "ids", required = false) List<Long> ids,
                                  @RequestParam(name = "hanhDong") String hanhDong,
                                  RedirectAttributes redirectAttributes) {
        if (ids == null || ids.isEmpty()) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", "Vui lòng tích chọn ít nhất một bộ sưu tập để thao tác hàng loạt!");
            return "redirect:/admin/bo-suu-tap/hien-thi";
        }

        boolean batHoatDong = "KICH_HOAT".equalsIgnoreCase(hanhDong);
        int soLuong = 0;
        for (Long id : ids) {
            try {
                BoSuuTap bst = boSuuTapService.layTheoId(id);
                if (bst != null && !Boolean.valueOf(batHoatDong).equals(bst.getKichHoat())) {
                    boSuuTapService.doiTrangThai(id);
                    soLuong++;
                }
            } catch (Exception ignored) {
            }
        }

        String trangThaiMoi = batHoatDong ? "HOẠT ĐỘNG" : "ĐÃ ẨN";
        redirectAttributes.addFlashAttribute("thongBaoThanhCong",
                "Đã chuyển trạng thái " + soLuong + " bộ sưu tập đã chọn sang: " + trangThaiMoi + " thành công!");
        return "redirect:/admin/bo-suu-tap/hien-thi";
    }
}