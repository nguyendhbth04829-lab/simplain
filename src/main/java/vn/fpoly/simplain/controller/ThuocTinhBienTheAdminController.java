package vn.fpoly.simplain.controller;

import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import vn.fpoly.simplain.dto.ThuocTinhBienTheAdminView;
import vn.fpoly.simplain.dto.ThuocTinhBienTheGiaTriForm;
import vn.fpoly.simplain.entity.ThuocTinhBienThe;
import vn.fpoly.simplain.entity.ThuocTinhBienTheGiaTri;
import vn.fpoly.simplain.service.ThuocTinhBienTheGiaTriService;
import vn.fpoly.simplain.service.ThuocTinhBienTheService;

import java.util.List;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

@Controller
@RequestMapping("/admin/thuoc-tinh-bien-the")
public class ThuocTinhBienTheAdminController {

    private static final String VIEW = "admin/thuoc-tinh-bien-the/index";
    private static final int VALUE_PAGE_SIZE = 10;

    private final ThuocTinhBienTheService service;
    private final ThuocTinhBienTheGiaTriService valueService;

    public ThuocTinhBienTheAdminController(ThuocTinhBienTheService service,
                                           ThuocTinhBienTheGiaTriService valueService) {
        this.service = service;
        this.valueService = valueService;
    }

    @GetMapping({"", "/"})
    public String hienThi(@RequestParam(required = false) Long editId,
                          @RequestParam(defaultValue = "definitions") String tab,
                          @RequestParam(required = false) Long thuocTinhId,
                          @RequestParam(defaultValue = "all") String valueStatus,
                          @RequestParam(defaultValue = "") String q,
                          @RequestParam(required = false) Long editValueId,
                          @RequestParam(defaultValue = "0") int page,
                          Model model) {
        List<ThuocTinhBienTheAdminView> danhSach = service.layDanhSachAdmin();
        model.addAttribute("danhSachThuocTinh", danhSach);
        if (!model.containsAttribute("form")) {
            ThuocTinhBienThe form = editId == null ? new ThuocTinhBienThe()
                    : danhSach.stream().map(ThuocTinhBienTheAdminView::thuocTinh)
                    .filter(item -> editId.equals(item.getId()))
                    .findFirst().orElseGet(ThuocTinhBienThe::new);
            if (editId != null && form.getId() == null) {
                model.addAttribute("thongBaoLoi", "Không tìm thấy thuộc tính cần chỉnh sửa.");
            }
            model.addAttribute("form", form);
        }
        boolean dangSua = ((ThuocTinhBienThe) model.getAttribute("form")).getId() != null;
        model.addAttribute("dangSua", dangSua);
        model.addAttribute("formMo", dangSua);
        model.addAttribute("activeTab", "values".equals(tab) ? "values" : "definitions");
        model.addAttribute("valueForm", new ThuocTinhBienTheGiaTriForm());
        model.addAttribute("valueFormMo", false);
        model.addAttribute("valueDangSua", false);
        model.addAttribute("danhSachGiaTri", List.of());
        model.addAttribute("selectedAttribute", null);
        model.addAttribute("selectedAttributeId", null);
        model.addAttribute("valueStatus", "all");
        model.addAttribute("valueQuery", "");
        model.addAttribute("valueSkuUsage", Map.of());
        model.addAttribute("valuePage", 0);
        model.addAttribute("valueTotalPages", 0);
        model.addAttribute("valueTotalCount", 0L);
        model.addAttribute("valueRangeStart", 0);
        model.addAttribute("valueRangeEnd", 0);

        if ("values".equals(tab)) {
            hienThiGiaTri(danhSach, thuocTinhId, valueStatus, q, editValueId, page, model);
        }
        return VIEW;
    }

    @PostMapping("/tao")
    public String tao(@Valid @ModelAttribute("form") ThuocTinhBienThe form,
                      BindingResult result,
                      Model model,
                      RedirectAttributes redirectAttributes) {
        if (result.hasErrors()) return hienThiSauLoi(model, form, false);
        try {
            ThuocTinhBienThe saved = service.them(form);
            redirectAttributes.addFlashAttribute("thongBaoThanhCong",
                    "Đã tạo thuộc tính “" + saved.getTenThuocTinh() + "”.");
            return "redirect:/admin/thuoc-tinh-bien-the";
        } catch (IllegalArgumentException e) {
            result.reject("thuocTinhBienThe.invalid", e.getMessage());
            model.addAttribute("thongBaoLoi", e.getMessage());
            return hienThiSauLoi(model, form, false);
        }
    }

    @PostMapping("/sua/{id}")
    public String sua(@PathVariable Long id,
                      @Valid @ModelAttribute("form") ThuocTinhBienThe form,
                      BindingResult result,
                      Model model,
                      RedirectAttributes redirectAttributes) {
        form.setId(id);
        if (result.hasErrors()) return hienThiSauLoi(model, form, true);
        try {
            ThuocTinhBienThe saved = service.sua(id, form);
            redirectAttributes.addFlashAttribute("thongBaoThanhCong",
                    "Đã cập nhật thuộc tính “" + saved.getTenThuocTinh() + "”.");
            return "redirect:/admin/thuoc-tinh-bien-the";
        } catch (IllegalArgumentException e) {
            result.reject("thuocTinhBienThe.invalid", e.getMessage());
            model.addAttribute("thongBaoLoi", e.getMessage());
            return hienThiSauLoi(model, form, true);
        }
    }

    @PostMapping("/{id}/ngung")
    public String ngung(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            service.ngungSuDung(id);
            redirectAttributes.addFlashAttribute("thongBaoThanhCong", "Đã ngừng sử dụng thuộc tính.");
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", e.getMessage());
        }
        return "redirect:/admin/thuoc-tinh-bien-the";
    }

    @PostMapping("/{id}/kich-hoat")
    public String kichHoat(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            service.kichHoatLai(id);
            redirectAttributes.addFlashAttribute("thongBaoThanhCong", "Đã khôi phục thuộc tính.");
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", e.getMessage());
        }
        return "redirect:/admin/thuoc-tinh-bien-the";
    }

    @PostMapping("/sap-xep")
    public String sapXep(@RequestParam(value = "ids", required = false) List<Long> orderedIds,
                         RedirectAttributes redirectAttributes) {
        try {
            service.sapXep(orderedIds);
            redirectAttributes.addFlashAttribute("thongBaoThanhCong", "Đã lưu thứ tự ưu tiên thuộc tính.");
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", e.getMessage());
        }
        return "redirect:/admin/thuoc-tinh-bien-the";
    }

    @PostMapping("/gia-tri/tao")
    public String taoGiaTri(@RequestParam(required = false) Long thuocTinhId,
                            @RequestParam(defaultValue = "all") String valueStatus,
                            @RequestParam(defaultValue = "") String q,
                            @RequestParam(defaultValue = "0") int page,
                            @Valid @ModelAttribute("valueForm") ThuocTinhBienTheGiaTriForm form,
                            BindingResult result,
                            Model model,
                            RedirectAttributes redirectAttributes) {
        if (result.hasErrors()) return hienThiGiaTriSauLoi(
                thuocTinhId, valueStatus, q, page, null, form, result, model, null);
        try {
            ThuocTinhBienTheGiaTri saved = valueService.them(thuocTinhId, form);
            redirectAttributes.addFlashAttribute("thongBaoThanhCong",
                    "Đã thêm giá trị “" + saved.getGiaTri() + "”.");
            return redirectGiaTri(thuocTinhId, valueStatus, q, page, redirectAttributes);
        } catch (IllegalArgumentException e) {
            result.reject("thuocTinhBienTheGiaTri.invalid", e.getMessage());
            return hienThiGiaTriSauLoi(
                    thuocTinhId, valueStatus, q, page, null, form, result, model, e.getMessage());
        }
    }

    @PostMapping("/gia-tri/sua/{id}")
    public String suaGiaTri(@PathVariable Long id,
                            @RequestParam(required = false) Long thuocTinhId,
                            @RequestParam(defaultValue = "all") String valueStatus,
                            @RequestParam(defaultValue = "") String q,
                            @RequestParam(defaultValue = "0") int page,
                            @Valid @ModelAttribute("valueForm") ThuocTinhBienTheGiaTriForm form,
                            BindingResult result,
                            Model model,
                            RedirectAttributes redirectAttributes) {
        if (result.hasErrors()) return hienThiGiaTriSauLoi(
                thuocTinhId, valueStatus, q, page, id, form, result, model, null);
        try {
            ThuocTinhBienTheGiaTri saved = valueService.sua(thuocTinhId, id, form);
            redirectAttributes.addFlashAttribute("thongBaoThanhCong",
                    "Đã cập nhật giá trị “" + saved.getGiaTri() + "”.");
            return redirectGiaTri(thuocTinhId, valueStatus, q, page, redirectAttributes);
        } catch (IllegalArgumentException e) {
            result.reject("thuocTinhBienTheGiaTri.invalid", e.getMessage());
            return hienThiGiaTriSauLoi(
                    thuocTinhId, valueStatus, q, page, id, form, result, model, e.getMessage());
        }
    }

    @PostMapping("/gia-tri/{id}/ngung")
    public String ngungGiaTri(@PathVariable Long id,
                              @RequestParam(required = false) Long thuocTinhId,
                              @RequestParam(defaultValue = "all") String valueStatus,
                              @RequestParam(defaultValue = "") String q,
                              @RequestParam(defaultValue = "0") int page,
                              RedirectAttributes redirectAttributes) {
        try {
            valueService.ngungSuDung(thuocTinhId, id);
            redirectAttributes.addFlashAttribute("thongBaoThanhCong", "Đã ngừng sử dụng giá trị.");
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", e.getMessage());
        }
        return redirectGiaTri(thuocTinhId, valueStatus, q, page, redirectAttributes);
    }

    @PostMapping("/gia-tri/{id}/kich-hoat")
    public String kichHoatGiaTri(@PathVariable Long id,
                                 @RequestParam(required = false) Long thuocTinhId,
                                 @RequestParam(defaultValue = "all") String valueStatus,
                                 @RequestParam(defaultValue = "") String q,
                                 @RequestParam(defaultValue = "0") int page,
                                 RedirectAttributes redirectAttributes) {
        try {
            valueService.kichHoatLai(thuocTinhId, id);
            redirectAttributes.addFlashAttribute("thongBaoThanhCong", "Đã khôi phục giá trị.");
        } catch (IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", e.getMessage());
        }
        return redirectGiaTri(thuocTinhId, valueStatus, q, page, redirectAttributes);
    }

    private void hienThiGiaTri(List<ThuocTinhBienTheAdminView> danhSach,
                               Long requestedAttributeId,
                               String valueStatus,
                               String q,
                               Long editValueId,
                               int requestedPage,
                               Model model) {
        String status = chuanHoaTrangThai(valueStatus);
        String query = q == null ? "" : q;
        Long selectedId = requestedAttributeId;
        if (selectedId == null && !danhSach.isEmpty()) {
            selectedId = danhSach.stream().map(view -> view.thuocTinh())
                    .filter(item -> Boolean.TRUE.equals(item.getKichHoat()))
                    .map(ThuocTinhBienThe::getId).findFirst()
                    .orElse(danhSach.get(0).thuocTinh().getId());
        }
        Long selectedParentId = selectedId;
        ThuocTinhBienThe selected = danhSach.stream().map(ThuocTinhBienTheAdminView::thuocTinh)
                .filter(item -> Objects.equals(item.getId(), selectedParentId))
                .findFirst().orElse(null);
        if (requestedAttributeId != null && selected == null) {
            model.addAttribute("thongBaoLoi", "Không tìm thấy thuộc tính đã chọn.");
        }

        model.addAttribute("selectedAttribute", selected);
        model.addAttribute("selectedAttributeId", selected == null ? null : selected.getId());
        model.addAttribute("valueStatus", status);
        model.addAttribute("valueQuery", query);
        if (selected == null) {
            model.addAttribute("danhSachGiaTri", List.of());
            return;
        }

        int pageNumber = Math.max(0, requestedPage);
        Page<ThuocTinhBienTheGiaTri> values = valueService.layDanhSachPhanTrang(
                selected.getId(), status, query, PageRequest.of(pageNumber, VALUE_PAGE_SIZE));
        if (values.getTotalPages() > 0 && pageNumber >= values.getTotalPages()) {
            pageNumber = values.getTotalPages() - 1;
            values = valueService.layDanhSachPhanTrang(
                    selected.getId(), status, query, PageRequest.of(pageNumber, VALUE_PAGE_SIZE));
        }
        List<ThuocTinhBienTheGiaTri> pageValues = values.getContent();
        Map<Long, Long> skuUsage = new HashMap<>(
                valueService.demSoSkuSuDung(pageValues));
        pageValues.forEach(value -> skuUsage.putIfAbsent(value.getId(), 0L));
        model.addAttribute("danhSachGiaTri", pageValues);
        model.addAttribute("valueSkuUsage", skuUsage);
        model.addAttribute("valuePage", values.getTotalPages() == 0 ? 0 : values.getNumber());
        model.addAttribute("valueTotalPages", values.getTotalPages());
        model.addAttribute("valueTotalCount", values.getTotalElements());
        model.addAttribute("valueRangeStart",
                values.getTotalElements() == 0 ? 0 : values.getNumber() * VALUE_PAGE_SIZE + 1);
        model.addAttribute("valueRangeEnd",
                Math.min(values.getTotalElements(), (long) (values.getNumber() + 1) * VALUE_PAGE_SIZE));
        if (editValueId != null && selected != null) {
            try {
                ThuocTinhBienTheGiaTri value = valueService.layTheoId(editValueId);
                if (!Objects.equals(value.getThuocTinhBienThe().getId(), selected.getId())) {
                    throw new IllegalArgumentException("Giá trị không thuộc thuộc tính đã chọn.");
                }
                model.addAttribute("valueForm", ThuocTinhBienTheGiaTriForm.from(value));
                model.addAttribute("valueFormMo", true);
                model.addAttribute("valueDangSua", true);
                model.addAttribute("editValueId", value.getId());
            } catch (IllegalArgumentException e) {
                model.addAttribute("thongBaoLoi", e.getMessage());
            }
        }
    }

    private String hienThiGiaTriSauLoi(Long thuocTinhId,
                                       String valueStatus,
                                       String q,
                                       int page,
                                       Long editValueId,
                                       ThuocTinhBienTheGiaTriForm form,
                                       BindingResult result,
                                       Model model,
                                       String errorMessage) {
        List<ThuocTinhBienTheAdminView> danhSach = service.layDanhSachAdmin();
        model.addAttribute("danhSachThuocTinh", danhSach);
        model.addAttribute("form", new ThuocTinhBienThe());
        model.addAttribute("dangSua", false);
        model.addAttribute("formMo", false);
        model.addAttribute("activeTab", "values");
        model.addAttribute("valueForm", form);
        model.addAttribute("valueFormMo", true);
        model.addAttribute("valueDangSua", editValueId != null);
        model.addAttribute("editValueId", editValueId);
        model.addAttribute("danhSachGiaTri", List.of());
        model.addAttribute("selectedAttribute", null);
        model.addAttribute("selectedAttributeId", null);
        model.addAttribute("valueStatus", chuanHoaTrangThai(valueStatus));
        model.addAttribute("valueQuery", q == null ? "" : q);
        model.addAttribute("valueSkuUsage", Map.of());
        model.addAttribute("valuePage", Math.max(0, page));
        model.addAttribute("valueTotalPages", 0);
        model.addAttribute("valueTotalCount", 0L);
        model.addAttribute("valueRangeStart", 0);
        model.addAttribute("valueRangeEnd", 0);
        if (errorMessage != null) model.addAttribute("thongBaoLoi", errorMessage);
        hienThiGiaTri(danhSach, thuocTinhId, valueStatus, q, null, page, model);
        // Re-attach the binding result after rebuilding the page model.
        model.addAttribute(BindingResult.MODEL_KEY_PREFIX + "valueForm", result);
        return VIEW;
    }

    private String redirectGiaTri(Long thuocTinhId,
                                  String valueStatus,
                                  String q,
                                  int page,
                                  RedirectAttributes redirectAttributes) {
        redirectAttributes.addAttribute("tab", "values");
        if (thuocTinhId != null) redirectAttributes.addAttribute("thuocTinhId", thuocTinhId);
        redirectAttributes.addAttribute("valueStatus", chuanHoaTrangThai(valueStatus));
        if (q != null && !q.isBlank()) redirectAttributes.addAttribute("q", q);
        redirectAttributes.addAttribute("page", Math.max(0, page));
        return "redirect:/admin/thuoc-tinh-bien-the";
    }

    private String hienThiSauLoi(Model model, ThuocTinhBienThe form, boolean dangSua) {
        model.addAttribute("form", form);
        model.addAttribute("dangSua", dangSua);
        model.addAttribute("formMo", true);
        model.addAttribute("danhSachThuocTinh", service.layDanhSachAdmin());
        model.addAttribute("activeTab", "definitions");
        return VIEW;
    }

    private String chuanHoaTrangThai(String status) {
        return switch (status == null ? "" : status) {
            case "active", "inactive" -> status;
            default -> "all";
        };
    }
}
