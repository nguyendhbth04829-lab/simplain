package vn.fpoly.simplain.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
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
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import vn.fpoly.simplain.entity.DanhMuc;
import vn.fpoly.simplain.service.DanhMucService;

/**
 * Controller MVC Quản lý Danh mục sản phẩm hỗ trợ phân cấp Cha / Con trên giao diện Web (US06).
 */
@Controller
@RequestMapping("/admin/danh-muc")
public class DanhMucController {

    private final DanhMucService danhMucService;

    @Autowired
    public DanhMucController(DanhMucService danhMucService) {
        this.danhMucService = danhMucService;
    }

    /**
     * Hiển thị danh sách danh mục có phân cấp Cha / Con, tìm kiếm theo từ khóa, lọc theo danh mục cha & trạng thái.
     */
    @GetMapping({"", "/", "/hien-thi"})
    public String hienThi(Model model,
                           @RequestParam(defaultValue = "0") Integer page,
                           @RequestParam(defaultValue = "10") Integer size,
                           @RequestParam(required = false) String ten,
                           @RequestParam(required = false) Long maDanhMucCha,
                           @RequestParam(required = false) Boolean kichHoat,
                           @RequestParam(defaultValue = "cay") String cheDoXem,
                           @RequestParam(name = "capDo", required = false) String capDo,
                           @RequestParam(defaultValue = "false") boolean showOthers,
                           @RequestParam(required = false) Long editId) {
        if (page == null || page < 0) {
            page = 0;
        }
        napDuLieuDanhSach(model, page, size, ten, maDanhMucCha, kichHoat, cheDoXem, capDo, showOthers);
        if (editId != null) {
            try {
                model.addAttribute("editDanhMuc", danhMucService.layTheoId(editId));
            } catch (IllegalArgumentException ignored) {
            }
        }
        if (!model.containsAttribute("danhMuc")) {
            model.addAttribute("danhMuc", new DanhMuc());
        }
        return "admin/danh-muc/hien-thi";
    }

    @GetMapping(value = "/api/listing", produces = MediaType.TEXT_HTML_VALUE)
    public String layDanhSachFragment(Model model,
                                      @RequestParam(defaultValue = "0") Integer page,
                                      @RequestParam(defaultValue = "10") Integer size,
                                      @RequestParam(required = false) String ten,
                                       @RequestParam(required = false) Long maDanhMucCha,
                                       @RequestParam(required = false) Boolean kichHoat,
                                       @RequestParam(defaultValue = "cay") String cheDoXem,
                                       @RequestParam(name = "capDo", required = false) String capDo,
                                       @RequestParam(defaultValue = "false") boolean showOthers) {
        if (page == null || page < 0) {
            page = 0;
        }
        napDuLieuDanhSach(model, page, size, ten, maDanhMucCha, kichHoat, cheDoXem, capDo, showOthers);
        return "admin/danh-muc/hien-thi :: categoryListing";
    }

    static int clampPageSize(Integer size) {
        return Math.max(1, Math.min(10, size == null ? 10 : size));
    }

    private void napDuLieuDanhSach(Model model, int page, Integer requestedSize, String ten, Long maDanhMucCha,
                                   Boolean kichHoat, String cheDoXem, String capDoText, boolean showOthers) {
        int pageSize = clampPageSize(requestedSize);
        Integer capDo = parseCapDo(capDoText);
        Pageable pageable = PageRequest.of(page, pageSize, Sort.by("thuTuHienThi").ascending().and(Sort.by("id").descending()));
        Page<DanhMuc> danhMucPage = danhMucService.layDanhSachPhanTrang(ten, maDanhMucCha, kichHoat, capDo, pageable);
        List<DanhMuc> tatCa = danhMucService.layTatCa();
        boolean coBoLoc = (ten != null && !ten.isBlank()) || maDanhMucCha != null
                || kichHoat != null || capDo != null;
        Set<Long> danhMucKhop = new HashSet<>();
        if (coBoLoc) {
            tatCa.stream()
                    .filter(dm -> khopBoLoc(dm, ten, maDanhMucCha, kichHoat, capDo))
                    .map(DanhMuc::getId)
                    .filter(Objects::nonNull)
                    .forEach(danhMucKhop::add);
        }
        List<DanhMuc> cayDanhMuc = danhMucService.layCayDanhMuc(null, null);
        if (coBoLoc && !showOthers) {
            cayDanhMuc = locCayTheoDanhMucKhop(cayDanhMuc, danhMucKhop);
        }

        model.addAttribute("listDanhMuc", danhMucPage.getContent());
        model.addAttribute("pageData", danhMucPage);
        model.addAttribute("listTatCa", tatCa);
        model.addAttribute("listDanhMucChaChoPhep", danhMucService.layDanhSachChaCoTheThem());
        model.addAttribute("cayDanhMuc", cayDanhMuc);
        model.addAttribute("danhMucKhopBoLoc", danhMucKhop);
        model.addAttribute("coBoLocDanhMuc", coBoLoc);
        model.addAttribute("showOthers", showOthers);
        model.addAttribute("thongKePhanCap", danhMucService.demThongKePhanCap());
        model.addAttribute("coDanhMucTamNgungCoHauDue", danhMucService.coDanhMucTamNgungCoHauDue());
        model.addAttribute("cheDoXem", (cheDoXem != null && !cheDoXem.isBlank()) ? cheDoXem : "cay");
        model.addAttribute("page", page);
        model.addAttribute("pageSize", pageSize);
        model.addAttribute("totalPages", danhMucPage.getTotalPages());
        model.addAttribute("ten", ten != null ? ten : "");
        model.addAttribute("maDanhMucChaLoc", maDanhMucCha);
        model.addAttribute("kichHoatLoc", kichHoat);
        model.addAttribute("capDoLoc", capDo);
    }

    private Integer parseCapDo(String capDo) {
        if (capDo == null || capDo.isBlank()) return null;
        try {
            int value = Integer.parseInt(capDo);
            return value >= 1 && value <= 3 ? value : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private boolean khopBoLoc(DanhMuc dm, String ten, Long maDanhMucCha, Boolean kichHoat, Integer capDo) {
        String keyword = ten == null ? "" : ten.trim().toLowerCase(Locale.ROOT);
        boolean khopTuKhoa = keyword.isEmpty()
                || (dm.getTenDanhMuc() != null && dm.getTenDanhMuc().toLowerCase(Locale.ROOT).contains(keyword))
                || (dm.getDuongDanSlug() != null && dm.getDuongDanSlug().toLowerCase(Locale.ROOT).contains(keyword));
        return khopTuKhoa
                && (maDanhMucCha == null || Objects.equals(dm.getMaDanhMucCha(), maDanhMucCha))
                && (kichHoat == null || Objects.equals(dm.getKichHoat(), kichHoat))
                && (capDo == null || dm.getCapDo() == capDo);
    }

    private List<DanhMuc> locCayTheoDanhMucKhop(List<DanhMuc> nodes, Set<Long> danhMucKhop) {
        List<DanhMuc> ketQua = new ArrayList<>();
        for (DanhMuc node : nodes) {
            List<DanhMuc> con = locCayTheoDanhMucKhop(node.getDanhMucConList(), danhMucKhop);
            node.setDanhMucConList(con);
            node.setSoDanhMucCon(con.size());
            if (Objects.equals(node.getId(), -1L) ? !con.isEmpty()
                    : danhMucKhop.contains(node.getId()) || !con.isEmpty()) {
                ketQua.add(node);
            }
        }
        return ketQua;
    }

    /**
     * Xử lý thêm mới danh mục sản phẩm (Hỗ trợ chọn danh mục cha).
     */
    @PostMapping("/add")
    public String add(@Valid @ModelAttribute("danhMuc") DanhMuc danhMuc,
                      BindingResult result,
                      Model model,
                      RedirectAttributes redirectAttributes,
                      @RequestParam(defaultValue = "0") Integer page,
                      @RequestParam(name = "capDoPhanLoai", required = false) String capDoPhanLoai) {
        if (result.hasErrors()) {
            model.addAttribute("thongBaoLoi", "Dữ liệu danh mục chưa hợp lệ, vui lòng kiểm tra lại các trường báo đỏ!");
            model.addAttribute("capDoPhanLoaiDaChon", capDoPhanLoai);
            return hienThi(model, page, 10, null, null, null, "cay", null, false, null);
        }

        try {
            DanhMuc saved = danhMucService.them(danhMuc);
            redirectAttributes.addFlashAttribute("thongBaoThanhCong",
                    "Thêm mới danh mục [" + saved.getTenDanhMuc() + "] thành công!");
            return "redirect:/admin/danh-muc/hien-thi";
        } catch (IllegalArgumentException e) {
            model.addAttribute("thongBaoLoi", e.getMessage());
            model.addAttribute("capDoPhanLoaiDaChon", capDoPhanLoai);
            return hienThi(model, page, 10, null, null, null, "cay", null, false, null);
        }
    }

    /**
     * Hiển thị màn hình chi tiết và cập nhật danh mục.
     */
    @GetMapping("/view")
    public String view(Model model,
                       @RequestParam Long id,
                       RedirectAttributes redirectAttributes) {
        try {
            DanhMuc dm = danhMucService.layTheoId(id);
            model.addAttribute("danhMuc", dm);
            model.addAttribute("listTatCa", danhMucService.layTatCa());
            model.addAttribute("listDanhMucChaHopLe", danhMucService.layDanhSachChaHopLe(id));
            model.addAttribute("danhMucConList", dm.getDanhMucConList());
            return "admin/danh-muc/view";
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", e.getMessage());
            return "redirect:/admin/danh-muc/hien-thi";
        }
    }

    /**
     * Xử lý cập nhật danh mục và kiểm tra phân cấp Danh mục Cha / Con.
     */
    @PostMapping("/update")
    public String update(@Valid @ModelAttribute("danhMuc") DanhMuc danhMuc,
                         BindingResult result,
                         Model model,
                         RedirectAttributes redirectAttributes) {
        if (result.hasErrors()) {
            model.addAttribute("thongBaoLoi", "Dữ liệu cập nhật danh mục chưa hợp lệ, vui lòng kiểm tra lại!");
            model.addAttribute("listTatCa", danhMucService.layTatCa());
            model.addAttribute("listDanhMucChaHopLe", danhMucService.layDanhSachChaHopLe(danhMuc.getId()));
            try {
                DanhMuc dm = danhMucService.layTheoId(danhMuc.getId());
                model.addAttribute("danhMucConList", dm.getDanhMucConList());
            } catch (Exception ignored) {
            }
            return "admin/danh-muc/view";
        }

        try {
            DanhMuc updated = danhMucService.sua(danhMuc.getId(), danhMuc);
            redirectAttributes.addFlashAttribute("thongBaoThanhCong",
                    "Cập nhật danh mục [" + updated.getTenDanhMuc() + "] thành công!");
            return "redirect:/admin/danh-muc/hien-thi";
        } catch (IllegalArgumentException e) {
            model.addAttribute("thongBaoLoi", e.getMessage());
            model.addAttribute("listTatCa", danhMucService.layTatCa());
            model.addAttribute("listDanhMucChaHopLe", danhMucService.layDanhSachChaHopLe(danhMuc.getId()));
            try {
                DanhMuc dm = danhMucService.layTheoId(danhMuc.getId());
                model.addAttribute("danhMucConList", dm.getDanhMucConList());
            } catch (Exception ignored) {
            }
            return "admin/danh-muc/view";
        }
    }

    /**
     * Đổi nhanh trạng thái Kích hoạt / Đã ẩn của danh mục.
     */
    @GetMapping("/doi-trang-thai")
    public String doiTrangThai(@RequestParam Long id, RedirectAttributes redirectAttributes) {
        try {
            DanhMuc dm = danhMucService.doiTrangThai(id);
            String trangThaiText = Boolean.TRUE.equals(dm.getKichHoat()) ? "HOẠT ĐỘNG" : "ĐÃ ẨN";
            redirectAttributes.addFlashAttribute("thongBaoThanhCong",
                    "Đã chuyển trạng thái danh mục [" + dm.getTenDanhMuc() + "] sang: " + trangThaiText);
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", e.getMessage());
        }
        return "redirect:/admin/danh-muc/hien-thi";
    }

    @PostMapping(value = "/api/trang-thai", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<Map<String, Object>> doiTrangThaiJson(
            @RequestBody(required = false) Map<String, Long> request) {
        Long id = request == null ? null : request.get("id");
        if (id == null) {
            return ResponseEntity.badRequest().body(Map.of("message", "ID danh mục không được để trống."));
        }
        try {
            DanhMuc dm = danhMucService.doiTrangThai(id);
            return ResponseEntity.ok(Map.of(
                    "id", id,
                    "kichHoat", Boolean.TRUE.equals(dm.getKichHoat()),
                    "tenDanhMuc", dm.getTenDanhMuc() == null ? "" : dm.getTenDanhMuc()));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message",
                    e.getMessage() == null ? "Không thể cập nhật trạng thái danh mục." : e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(Map.of(
                    "message", "Không thể cập nhật trạng thái danh mục."));
        }
    }

    @PostMapping(value = "/api/update", consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<Map<String, Object>> updateJson(
            @RequestBody @Valid DanhMucUpdateRequest request, BindingResult result) {
        if (result.hasErrors()) {
            Map<String, String> fieldErrors = new LinkedHashMap<>();
            result.getFieldErrors().forEach(error ->
                    fieldErrors.putIfAbsent(error.getField(), error.getDefaultMessage()));
            return ResponseEntity.badRequest().body(Map.of(
                    "message", "Dữ liệu cập nhật danh mục chưa hợp lệ, vui lòng kiểm tra lại.",
                    "fieldErrors", fieldErrors));
        }
        try {
            DanhMuc input = DanhMuc.builder()
                    .id(request.id())
                    .maDanhMucCha(request.maDanhMucCha())
                    .tenDanhMuc(request.tenDanhMuc())
                    .duongDanSlug(request.duongDanSlug())
                    .thuTuHienThi(request.thuTuHienThi())
                    .kichHoat(request.kichHoat())
                    .build();
            DanhMuc updated = danhMucService.sua(request.id(), input);
            DanhMuc updatedTree = danhMucService.layTheoId(updated.getId());
            List<Map<String, Object>> descendantPaths = new ArrayList<>();
            appendDescendantPaths(updatedTree, descendantPaths);

            Map<String, Object> body = new LinkedHashMap<>();
            body.put("id", updated.getId());
            body.put("tenDanhMuc", updated.getTenDanhMuc());
            body.put("duongDanSlug", updated.getDuongDanSlug());
            body.put("thuTuHienThi", updated.getThuTuHienThi());
            body.put("kichHoat", updated.getKichHoat());
            body.put("maDanhMucCha", updatedTree.getMaDanhMucCha());
            body.put("tenDanhMucCha", updatedTree.getTenDanhMucCha());
            body.put("capDo", updatedTree.getCapDo());
            body.put("duongDanPhanCap", updatedTree.getDuongDanPhanCap());
            body.put("duongDanSlugPhanCap", updatedTree.getDuongDanSlugPhanCap());
            body.put("descendantPaths", descendantPaths);
            body.put("parentName", updatedTree.getTenDanhMucCha());
            return ResponseEntity.ok(body);
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of(
                    "message", e.getMessage() == null ? "Không thể cập nhật danh mục." : e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(Map.of(
                    "message", "Không thể cập nhật danh mục."));
        }
    }

    private void appendDescendantPaths(DanhMuc parent, List<Map<String, Object>> paths) {
        for (DanhMuc child : parent.getDanhMucConList()) {
            Map<String, Object> path = new LinkedHashMap<>();
            path.put("id", child.getId());
            path.put("path", child.getDuongDanPhanCap());
            path.put("slugPath", child.getDuongDanSlugPhanCap());
            path.put("parentName", parent.getTenDanhMuc());
            path.put("capDo", child.getCapDo());
            paths.add(path);
            appendDescendantPaths(child, paths);
        }
    }

    public record DanhMucUpdateRequest(
            @NotNull(message = "ID danh mục không được để trống") Long id,
            @NotBlank(message = "Tên danh mục không được để trống")
            @Size(min = 2, max = 150, message = "Tên danh mục phải từ 2 đến 150 ký tự") String tenDanhMuc,
            @NotBlank(message = "Đường dẫn slug không được để trống")
            @Size(min = 2, max = 150, message = "Đường dẫn slug phải từ 2 đến 150 ký tự")
            @Pattern(regexp = "^[a-z0-9]+(-[a-z0-9]+)*$", message = "Slug chỉ gồm chữ thường không dấu, chữ số và dấu gạch ngang") String duongDanSlug,
            Long maDanhMucCha,
            @NotNull(message = "Thứ tự hiển thị không được để trống")
            @Min(value = 0, message = "Thứ tự hiển thị phải từ 0 trở lên")
            @Max(value = 9999, message = "Thứ tự hiển thị không được vượt quá 9999") Integer thuTuHienThi,
            @NotNull(message = "Trạng thái hoạt động không được để trống") Boolean kichHoat) {
    }

    /**
     * Xử lý xóa danh mục (Chặn xóa nếu đang có danh mục con hoặc đang có sản phẩm).
     */
    @GetMapping("/delete")
    public String delete(@RequestParam Long id, RedirectAttributes redirectAttributes) {
        try {
            danhMucService.xoa(id);
            redirectAttributes.addFlashAttribute("thongBaoThanhCong", "Xóa danh mục sản phẩm thành công!");
        } catch (IllegalStateException | IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", e.getMessage());
        }
        return "redirect:/admin/danh-muc/hien-thi";
    }

    /**
     * Thao tác hàng loạt trên danh sách ID danh mục được chọn (Kích hoạt hoặc Ngưng hoạt động).
     */
    @PostMapping("/thao-tac-hang-loat")
    public String thaoTacHangLoat(@RequestParam(name = "ids", required = false) List<Long> ids,
                                  @RequestParam(name = "hanhDong") String hanhDong,
                                  RedirectAttributes redirectAttributes) {
        if (ids == null || ids.isEmpty()) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", "Vui lòng tích chọn ít nhất một danh mục để thao tác hàng loạt!");
            return "redirect:/admin/danh-muc/hien-thi";
        }

        boolean batHoatDong = "KICH_HOAT".equalsIgnoreCase(hanhDong);
        int soLuong = 0;
        for (Long id : ids) {
            try {
                DanhMuc dm = danhMucService.layTheoId(id);
                if (dm != null && !Boolean.valueOf(batHoatDong).equals(dm.getKichHoat())) {
                    danhMucService.doiTrangThai(id);
                    soLuong++;
                }
            } catch (Exception ignored) {
            }
        }

        String trangThaiMoi = batHoatDong ? "CÒN HOẠT ĐỘNG" : "NGƯNG HOẠT ĐỘNG";
        redirectAttributes.addFlashAttribute("thongBaoThanhCong",
                "Đã chuyển trạng thái " + soLuong + " danh mục đã chọn sang: " + trangThaiMoi + " thành công!");
        return "redirect:/admin/danh-muc/hien-thi";
    }
}
