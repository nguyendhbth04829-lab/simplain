package vn.fpoly.simplain.controller;

import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.util.UriComponentsBuilder;
import vn.fpoly.simplain.dto.ThemNhanhBienTheRequest;
import vn.fpoly.simplain.entity.BienTheSanPham;
import vn.fpoly.simplain.service.BienTheSanPhamService;
import vn.fpoly.simplain.service.KichThuocService;
import vn.fpoly.simplain.service.MauSacService;
import vn.fpoly.simplain.service.SanPhamService;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Controller MVC Quản lý Biến thể sản phẩm (SKU), Tồn kho, Giá bán/Giá gốc và Upload nhiều hình ảnh (US09).
 *
 * <p>Đáp ứng tiêu chí US09:
 * 1. Map Màu + Size tạo bien_the_san_pham.
 * 2. Quản lý Giá bán / Giá gốc, Tồn kho (hỗ trợ cập nhật nhanh tồn kho & giá ngay trên bảng).
 * 3. Upload nhiều hinh_anh cho từng biến thể SKU, chọn ảnh đại diện và xóa ảnh.
 */
@Controller
@RequestMapping("/admin/bien-the")
public class BienTheSanPhamController {

    private final BienTheSanPhamService bienTheService;
    private final SanPhamService sanPhamService;
    private final MauSacService mauSacService;
    private final KichThuocService kichThuocService;

    @Autowired
    public BienTheSanPhamController(BienTheSanPhamService bienTheService,
                                    SanPhamService sanPhamService,
                                    MauSacService mauSacService,
                                    KichThuocService kichThuocService) {
        this.bienTheService = bienTheService;
        this.sanPhamService = sanPhamService;
        this.mauSacService = mauSacService;
        this.kichThuocService = kichThuocService;
    }

    @GetMapping({"", "/"})
    public String chuyenHuongMacDinh() {
        return "redirect:/admin/bien-the/hien-thi";
    }

    private static String chuanHoaInternalUrl(String rawUrl, String requiredPrefix) {
        if (rawUrl == null || rawUrl.isBlank()) return null;
        String trimmed = rawUrl.trim();
        if (!trimmed.startsWith(requiredPrefix)) return null;
        if (trimmed.startsWith("//")
                || trimmed.contains("://")
                || trimmed.contains("\\")
                || trimmed.chars().anyMatch(ch -> ch <= 0x20 || ch == '<' || ch == '>' || ch == '"' || ch == '\'')) {
            return null;
        }
        return trimmed;
    }

    static String chuanHoaReturnUrlSanPham(String rawUrl) {
        return chuanHoaInternalUrl(rawUrl, "/admin/san-pham/");
    }

    static String chuanHoaReturnUrlBienThe(String rawUrl) {
        return chuanHoaInternalUrl(rawUrl, "/admin/bien-the/hien-thi");
    }

    private String redirectViewSku(Long id, String skuBackUrl) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromPath("/admin/bien-the/view")
                .queryParam("id", id);
        if (skuBackUrl != null) builder.queryParam("backUrl", skuBackUrl);
        return "redirect:" + builder.build().encode().toUriString();
    }

    /**
     * Hiển thị danh sách SKU có phân trang, tìm kiếm và lọc theo sản phẩm, catalog options, trạng thái.
     */
    @GetMapping("/hien-thi")
    public String hienThi(Model model,
                          @RequestParam(defaultValue = "0") Integer page,
                          @RequestParam(defaultValue = "6") Integer size,
                          @RequestParam(required = false) String tuKhoa,
                          @RequestParam(required = false) Long maSanPhamId,
                          @RequestParam(name = "thuocTinhOptionLoc", required = false) List<Long> thuocTinhOptionLoc,
                          @RequestParam(required = false) Boolean kichHoat,
                          @RequestParam(required = false) String returnUrl,
                          @RequestParam(required = false) Long originSanPhamId) {
        if (page == null || page < 0) {
            page = 0;
        }
        size = Math.max(1, Math.min(10, size == null ? 6 : size));
        String sanPhamReturnUrl = chuanHoaReturnUrlSanPham(returnUrl);
        Long sanPhamOriginId = null;
        if (sanPhamReturnUrl != null) {
            if (maSanPhamId == null || (originSanPhamId != null && !originSanPhamId.equals(maSanPhamId))) {
                sanPhamReturnUrl = null;
            } else {
                sanPhamOriginId = maSanPhamId;
            }
        }
        Map<String, Long> selectedAttributeFilters = bienTheService.chuanHoaThuocTinhLoc(thuocTinhOptionLoc);
        List<Long> selectedOptionIds = new ArrayList<>(selectedAttributeFilters.values());
        Pageable pageable = PageRequest.of(page, size, Sort.by("id").descending());
        Page<BienTheSanPham> bienThePage = bienTheService.layDanhSachPhanTrang(
                tuKhoa, maSanPhamId, selectedOptionIds, kichHoat, pageable);

        var listSanPham = sanPhamService.layTatCaKemAnhDaiDien();
        Map<Long, String> anhSanPhamTheoId = new HashMap<>();
        listSanPham.forEach(product -> anhSanPhamTheoId.put(product.getId(), product.getAnhDaiDienUrl()));
        bienThePage.getContent().forEach(sku ->
                sku.setAnhSanPhamUrl(anhSanPhamTheoId.get(sku.getMaSanPhamId())));

        model.addAttribute("listBienThe", bienThePage.getContent());
        model.addAttribute("pageData", bienThePage);
        model.addAttribute("listSanPham", listSanPham);
        model.addAttribute("tenSanPhamLoc", listSanPham.stream()
                .filter(product -> maSanPhamId != null && maSanPhamId.equals(product.getId()))
                .map(product -> product.getTenSanPham()).findFirst().orElse(null));
        model.addAttribute("listMauSac", mauSacService.layTatCa());
        model.addAttribute("listKichThuoc", kichThuocService.layTatCa());

        if (!model.containsAttribute("bienThe")) {
            BienTheSanPham formMacDinh = new BienTheSanPham();
            if (maSanPhamId != null) {
                formMacDinh.setMaSanPhamId(maSanPhamId);
            }
            formMacDinh.setGiaBan(null);
            formMacDinh.setGiaGoc(BigDecimal.ZERO);
            formMacDinh.setSoLuong(0);
            formMacDinh.setKichHoat(true);
            model.addAttribute("bienThe", formMacDinh);
        }
        napThuocTinhSku(model, Map.of());
        BienTheSanPham form = (BienTheSanPham) model.getAttribute("bienThe");
        Map<String, Long> optionsToRender = new LinkedHashMap<>();
        if (form != null && form.getGiaTriThuocTinhOptionIds() != null) {
            optionsToRender.putAll(form.getGiaTriThuocTinhOptionIds());
        }
        optionsToRender.putAll(selectedAttributeFilters);
        napThuocTinhTaoSku(model, optionsToRender);

        model.addAttribute("tongBienThe", bienTheService.demTongBienThe());
        model.addAttribute("tongTonKho", bienTheService.tinhTongTonKho());
        model.addAttribute("soSkuSapHetHang", bienTheService.demSkuSapHetHang());
        model.addAttribute("tongHinhAnh", bienTheService.demTongHinhAnh());

        model.addAttribute("page", page);
        model.addAttribute("pageSize", size);
        model.addAttribute("totalPages", bienThePage.getTotalPages());
        model.addAttribute("tuKhoa", tuKhoa != null ? tuKhoa : "");
        model.addAttribute("maSanPhamLoc", maSanPhamId);
        model.addAttribute("thuocTinhOptionLoc", selectedOptionIds);
        model.addAttribute("kichHoatLoc", kichHoat);
        model.addAttribute("sanPhamReturnUrl", sanPhamReturnUrl);
        model.addAttribute("sanPhamOriginId", sanPhamOriginId);
        model.addAttribute("currentSkuListUrl", lienKetTrangSku(page, size, tuKhoa, maSanPhamId,
                selectedOptionIds, kichHoat, sanPhamReturnUrl, sanPhamOriginId));
        model.addAttribute("previousPageUrl", lienKetTrangSku(page - 1, size, tuKhoa, maSanPhamId,
                selectedOptionIds, kichHoat, sanPhamReturnUrl, sanPhamOriginId));
        model.addAttribute("nextPageUrl", lienKetTrangSku(page + 1, size, tuKhoa, maSanPhamId,
                selectedOptionIds, kichHoat, sanPhamReturnUrl, sanPhamOriginId));

        return "admin/bien-the/hien-thi";
    }

    public String hienThi(Model model,
                          Integer page,
                          Integer size,
                          String tuKhoa,
                          Long maSanPhamId,
                          List<Long> thuocTinhOptionLoc,
                          Boolean kichHoat,
                          String returnUrl) {
        return hienThi(model, page, size, tuKhoa, maSanPhamId, thuocTinhOptionLoc, kichHoat, returnUrl, null);
    }

    public String hienThi(Model model,
                          Integer page,
                          Integer size,
                          String tuKhoa,
                          Long maSanPhamId,
                          List<Long> thuocTinhOptionLoc,
                          Boolean kichHoat) {
        return hienThi(model, page, size, tuKhoa, maSanPhamId, thuocTinhOptionLoc, kichHoat, null, null);
    }

    private String lienKetTrangSku(int targetPage, int size, String tuKhoa, Long maSanPhamId,
                                   List<Long> selectedOptionIds, Boolean kichHoat,
                                   String sanPhamReturnUrl, Long sanPhamOriginId) {
        UriComponentsBuilder link = UriComponentsBuilder.fromPath("/admin/bien-the/hien-thi")
                .queryParam("page", targetPage)
                .queryParam("size", size);
        if (tuKhoa != null) link.queryParam("tuKhoa", tuKhoa);
        if (maSanPhamId != null) link.queryParam("maSanPhamId", maSanPhamId);
        selectedOptionIds.forEach(optionId -> link.queryParam("thuocTinhOptionLoc", optionId));
        if (kichHoat != null) link.queryParam("kichHoat", kichHoat);
        if (sanPhamReturnUrl != null) {
            link.queryParam("returnUrl", sanPhamReturnUrl);
            if (sanPhamOriginId != null) link.queryParam("originSanPhamId", sanPhamOriginId);
        }
        return link.build().encode().toUriString();
    }

    /**
     * Xử lý tạo mới biến thể SKU (Map Sản phẩm + Màu sắc + Kích thước), nhập Giá bán/Giá gốc, Tồn kho và Upload nhiều hình ảnh.
     */
    @PostMapping("/add")
    public String add(@Valid @ModelAttribute("bienThe") BienTheSanPham bienThe,
                      BindingResult result,
                      @RequestParam(value = "filesAnh", required = false) MultipartFile[] filesAnh,
                      @RequestParam(value = "duongDanAnhUrl", required = false) String duongDanAnhUrl,
                       Model model,
                       RedirectAttributes redirectAttributes,
                       @RequestParam(defaultValue = "0") Integer page,
                       @RequestParam(defaultValue = "6") Integer size,
                       @RequestParam(defaultValue = "3") Integer wizardStep,
                      @RequestParam(required = false) Long maSanPhamLoc,
                      @RequestParam(required = false) String returnUrl,
                      @RequestParam(required = false) Long originSanPhamId) {
        String sanPhamReturnUrl = chuanHoaReturnUrlSanPham(returnUrl);
        if (result.hasErrors()) {
            model.addAttribute("thongBaoLoi", "Dữ liệu biến thể SKU chưa hợp lệ, vui lòng kiểm tra lại các trường báo đỏ!");
            model.addAttribute("wizardStep", result.hasFieldErrors("maSanPhamId") ? 1
                    : result.hasFieldErrors("maMauSacId") || result.hasFieldErrors("maKichThuocId") ? 2 : wizardStep);
            return hienThi(model, page, size, null, maSanPhamLoc, null, null, sanPhamReturnUrl, originSanPhamId);
        }

        try {
            BienTheSanPham saved = bienTheService.them(bienThe, filesAnh, duongDanAnhUrl);
            redirectAttributes.addFlashAttribute("thongBaoThanhCong",
                    "Tạo mới biến thể SKU [" + saved.getMaSku() + "] (" + saved.getTenMauSac() + " - " +
                    saved.getMaKichThuoc() + ") kèm " + saved.getDanhSachHinhAnh().size() + " hình ảnh thành công!");
            Long effectiveOriginId = originSanPhamId != null ? originSanPhamId : maSanPhamLoc;
            if (sanPhamReturnUrl != null && effectiveOriginId != null && effectiveOriginId.equals(saved.getMaSanPhamId())) {
                UriComponentsBuilder redirectUrl = UriComponentsBuilder.fromPath("/admin/bien-the/hien-thi")
                        .queryParam("maSanPhamId", effectiveOriginId)
                        .queryParam("returnUrl", sanPhamReturnUrl)
                        .queryParam("originSanPhamId", effectiveOriginId);
                return "redirect:" + redirectUrl.build().encode().toUriString();
            }
            if (saved.getMaSanPhamId() != null) {
                return "redirect:/admin/bien-the/hien-thi?maSanPhamId=" + saved.getMaSanPhamId();
            }
            return "redirect:/admin/bien-the/hien-thi";
        } catch (IllegalArgumentException | IllegalStateException e) {
            model.addAttribute("thongBaoLoi", e.getMessage());
            String message = e.getMessage();
            int step = message != null && message.contains("Sản phẩm") ? 1
                    : message != null && (message.contains("Giá bán") || message.contains("Mã SKU")
                    || message.contains("Mã vạch") || message.contains("tồn kho") || message.contains("Giá gốc")) ? 3 : 2;
            model.addAttribute("wizardStep", step);
            return hienThi(model, page, size, null, maSanPhamLoc, null, null, sanPhamReturnUrl, originSanPhamId);
        }
    }

    /**
     * Hiển thị màn hình chi tiết, chỉnh sửa biến thể SKU và quản lý bộ sưu tập nhiều hình ảnh.
     */
    @GetMapping("/view")
    public String view(Model model,
                       @RequestParam Long id,
                       @RequestParam(required = false) String backUrl,
                       RedirectAttributes redirectAttributes) {
        String skuBackUrl = chuanHoaReturnUrlBienThe(backUrl);
        try {
            BienTheSanPham bt = bienTheService.layTheoId(id);
            model.addAttribute("bienThe", bt);
            model.addAttribute("skuBackUrl", skuBackUrl);
            model.addAttribute("listSanPham", sanPhamService.layTatCa());
            model.addAttribute("listMauSac", mauSacService.layTatCa());
            model.addAttribute("listKichThuoc", kichThuocService.layTatCa());
            napThuocTinhEditSku(model, bt.getGiaTriThuocTinhOptionIds());
            return "admin/bien-the/view";
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", e.getMessage());
            return skuBackUrl != null ? "redirect:" + skuBackUrl : "redirect:/admin/bien-the/hien-thi";
        }
    }

    /**
     * Xử lý cập nhật biến thể SKU, Giá bán/Giá gốc, Tồn kho và tải thêm nhiều hình ảnh.
     */
    @PostMapping("/update")
    public String update(@Valid @ModelAttribute("bienThe") BienTheSanPham bienThe,
                         BindingResult result,
                         @RequestParam(value = "filesAnh", required = false) MultipartFile[] filesAnh,
                         @RequestParam(value = "duongDanAnhUrl", required = false) String duongDanAnhUrl,
                         @RequestParam(required = false) String backUrl,
                         Model model,
                         RedirectAttributes redirectAttributes) {
        String skuBackUrl = chuanHoaReturnUrlBienThe(backUrl);
        if (result.hasErrors()) {
            model.addAttribute("thongBaoLoi", "Dữ liệu cập nhật biến thể SKU chưa hợp lệ, vui lòng kiểm tra lại!");
            model.addAttribute("skuBackUrl", skuBackUrl);
            napDuLieuPhuChoTrangView(model, bienThe.getId());
            return "admin/bien-the/view";
        }

        try {
            BienTheSanPham updated = bienTheService.sua(bienThe.getId(), bienThe, filesAnh, duongDanAnhUrl);
            redirectAttributes.addFlashAttribute("thongBaoThanhCong",
                    "Cập nhật biến thể SKU [" + updated.getMaSku() + "] thành công!");
            return skuBackUrl != null ? "redirect:" + skuBackUrl : "redirect:/admin/bien-the/hien-thi";
        } catch (IllegalArgumentException | IllegalStateException e) {
            model.addAttribute("thongBaoLoi", e.getMessage());
            model.addAttribute("skuBackUrl", skuBackUrl);
            napDuLieuPhuChoTrangView(model, bienThe.getId());
            return "admin/bien-the/view";
        }
    }

    /**
     * Cập nhật nhanh Số lượng tồn kho & Giá bán/Giá gốc ngay trên bảng danh sách (US09 Tiêu chí 2).
     */
    @PostMapping("/cap-nhat-ton-kho")
    public String capNhatTonKho(@RequestParam Long id,
                                @RequestParam Integer soLuong,
                                @RequestParam BigDecimal giaBan,
                                @RequestParam(required = false) BigDecimal giaGoc,
                                RedirectAttributes redirectAttributes) {
        try {
            BienTheSanPham bt = bienTheService.capNhatNhanhTonKhoVaGia(id, soLuong, giaBan, giaGoc);
            redirectAttributes.addFlashAttribute("thongBaoThanhCong",
                    "Đã cập nhật tồn kho & giá bán cho SKU [" + bt.getMaSku() + "]: Tồn kho = " + bt.getSoLuong());
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", e.getMessage());
        }
        return "redirect:/admin/bien-the/hien-thi";
    }

    /**
     * Upload bổ sung nhiều hình ảnh trực tiếp trong màn hình chi tiết biến thể SKU (US09 Tiêu chí 3).
     */
    @PostMapping("/upload-anh")
    public String uploadAnh(@RequestParam Long id,
                            @RequestParam(value = "filesAnh", required = false) MultipartFile[] filesAnh,
                            @RequestParam(value = "duongDanAnhUrl", required = false) String duongDanAnhUrl,
                            @RequestParam(required = false) String backUrl,
                            RedirectAttributes redirectAttributes) {
        try {
            int soAnh = bienTheService.uploadThemNhieuHinhAnh(id, filesAnh, duongDanAnhUrl);
            redirectAttributes.addFlashAttribute("thongBaoThanhCong",
                    "Đã tải lên thành công " + soAnh + " hình ảnh mới cho biến thể SKU!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", e.getMessage());
        }
        return redirectViewSku(id, chuanHoaReturnUrlBienThe(backUrl));
    }

    /**
     * Chọn một hình ảnh làm Ảnh đại diện chính của biến thể SKU.
     */
    @GetMapping("/chon-anh-dai-dien")
    public String chonAnhDaiDien(@RequestParam Long hinhAnhId,
                                 @RequestParam Long bienTheId,
                                 @RequestParam(required = false) String backUrl,
                                 RedirectAttributes redirectAttributes) {
        try {
            bienTheService.chonAnhDaiDien(hinhAnhId);
            redirectAttributes.addFlashAttribute("thongBaoThanhCong", "Đã đặt ảnh đại diện chính cho biến thể SKU!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", e.getMessage());
        }
        return redirectViewSku(bienTheId, chuanHoaReturnUrlBienThe(backUrl));
    }

    /**
     * Xóa một hình ảnh khỏi biến thể SKU.
     */
    @GetMapping("/xoa-anh")
    public String xoaAnh(@RequestParam Long hinhAnhId,
                         @RequestParam Long bienTheId,
                         @RequestParam(required = false) String backUrl,
                         RedirectAttributes redirectAttributes) {
        try {
            bienTheService.xoaHinhAnh(hinhAnhId);
            redirectAttributes.addFlashAttribute("thongBaoThanhCong", "Đã xóa hình ảnh khỏi biến thể SKU!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", e.getMessage());
        }
        return redirectViewSku(bienTheId, chuanHoaReturnUrlBienThe(backUrl));
    }

    /**
     * Đổi nhanh trạng thái Kích hoạt (Đang mở bán / Tạm ngừng) của biến thể SKU.
     */
    @PostMapping("/doi-trang-thai")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> doiTrangThai(@RequestParam Long id) {
        try {
            BienTheSanPham bt = bienTheService.doiTrangThai(id);
            return ResponseEntity.ok(Map.of(
                    "kichHoat", Boolean.TRUE.equals(bt.getKichHoat()),
                    "maSku", bt.getMaSku() == null ? "" : bt.getMaSku()));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("message",
                    e.getMessage() == null ? "Không thể cập nhật trạng thái SKU." : e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("message", "Không thể cập nhật trạng thái SKU."));
        }
    }

    /**
     * Xóa biến thể SKU (Bảo vệ toàn vẹn nếu SKU đã phát sinh trong đơn hàng, giỏ hàng, đổi trả hoặc Flash Sale).
     */
    @GetMapping("/delete")
    public String delete(@RequestParam Long id, RedirectAttributes redirectAttributes) {
        try {
            bienTheService.xoa(id);
            redirectAttributes.addFlashAttribute("thongBaoThanhCong", "Xóa biến thể sản phẩm (SKU) thành công!");
        } catch (IllegalStateException | IllegalArgumentException e) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", e.getMessage());
        }
        return "redirect:/admin/bien-the/hien-thi";
    }

    private void napDuLieuPhuChoTrangView(Model model, Long bienTheId) {
        model.addAttribute("listSanPham", sanPhamService.layTatCa());
        model.addAttribute("listMauSac", mauSacService.layTatCa());
        model.addAttribute("listKichThuoc", kichThuocService.layTatCa());
        Map<String, Long> linkedOptions = Map.of();
        if (bienTheId != null) {
            try {
                BienTheSanPham hienTai = bienTheService.layTheoId(bienTheId);
                linkedOptions = hienTai.getGiaTriThuocTinhOptionIds();
                BienTheSanPham formModel = (BienTheSanPham) model.getAttribute("bienThe");
                if (formModel != null) {
                    formModel.setDanhSachHinhAnh(hienTai.getDanhSachHinhAnh());
                    formModel.setAnhDaiDienUrl(hienTai.getAnhDaiDienUrl());
                    Map<String, Long> submittedOptions = new HashMap<>(
                            formModel.getGiaTriThuocTinhOptionIds() == null
                                    ? Map.of() : formModel.getGiaTriThuocTinhOptionIds());
                    hienTai.getGiaTriThuocTinhOptionIds().forEach((code, valueId) -> {
                        if (!submittedOptions.containsKey(code)) submittedOptions.put(code, valueId);
                    });
                    formModel.setGiaTriThuocTinhOptionIds(submittedOptions);
                }
            } catch (Exception ignored) {
            }
        }
        napThuocTinhEditSku(model, linkedOptions);
    }

    private void napThuocTinhSku(Model model, Map<String, Long> linkedOptions) {
        var definitions = bienTheService.layThuocTinhTuyChonSku();
        model.addAttribute("listThuocTinhTuyChon", definitions);
        model.addAttribute("giaTriThuocTinhTuyChon",
                bienTheService.layGiaTriTuyChonSku(definitions, linkedOptions));
    }

    private void napThuocTinhEditSku(Model model, Map<String, Long> linkedOptions) {
        var definitions = bienTheService.layThuocTinhTaoSku().stream()
                .filter(definition -> !"mauSac".equalsIgnoreCase(definition.getMaThuocTinh())
                        && !"kichThuoc".equalsIgnoreCase(definition.getMaThuocTinh()))
                .toList();
        model.addAttribute("listThuocTinhTuyChon", definitions);
        model.addAttribute("giaTriThuocTinhTuyChon",
                bienTheService.layGiaTriTuyChonSku(definitions, linkedOptions));
    }

    private void napThuocTinhTaoSku(Model model, Map<String, Long> selectedOptions) {
        var definitions = bienTheService.layThuocTinhTaoSku();
        var valuesByAttribute = bienTheService.layGiaTriTaoSku(definitions, selectedOptions);
        model.addAttribute("listThuocTinhTaoSku", definitions);
        model.addAttribute("giaTriThuocTinhTaoSku", valuesByAttribute);
        model.addAttribute("coNhomThuocTinhTaoSku",
                valuesByAttribute.values().stream().anyMatch(values -> values != null && !values.isEmpty()));
    }

    /**
     * Thao tác hàng loạt trên danh sách ID biến thể SKU được chọn (Mở bán hoặc Tạm ngừng).
     */
    @PostMapping("/thao-tac-hang-loat")
    public String thaoTacHangLoat(@RequestParam(name = "ids", required = false) List<Long> ids,
                                  @RequestParam(name = "hanhDong") String hanhDong,
                                  RedirectAttributes redirectAttributes) {
        if (ids == null || ids.isEmpty()) {
            redirectAttributes.addFlashAttribute("thongBaoLoi", "Vui lòng tích chọn ít nhất một biến thể SKU để thao tác hàng loạt!");
            return "redirect:/admin/bien-the/hien-thi";
        }

        boolean batHoatDong = "KICH_HOAT".equalsIgnoreCase(hanhDong);
        int soLuong = 0;
        for (Long id : ids) {
            try {
                BienTheSanPham bt = bienTheService.layTheoId(id);
                if (bt != null && !Boolean.valueOf(batHoatDong).equals(bt.getKichHoat())) {
                    bienTheService.doiTrangThai(id);
                    soLuong++;
                }
            } catch (Exception ignored) {
            }
        }

        String trangThaiMoi = batHoatDong ? "ĐANG MỞ BÁN" : "TẠM NGỪNG";
        redirectAttributes.addFlashAttribute("thongBaoThanhCong",
                "Đã chuyển trạng thái " + soLuong + " biến thể SKU đã chọn sang: " + trangThaiMoi + " thành công!");
        return "redirect:/admin/bien-the/hien-thi";
    }

    /**
     * API sinh SKU từ sản phẩm và mọi catalog option đã chọn, kèm mã vạch Barcode.
     * Option IDs use giaTriThuocTinhOptionIds[attributeCode]=catalogValueId.
     */
    @GetMapping("/api/sinh-ma")
    @ResponseBody
    public ResponseEntity<Map<String, String>> apiSinhMaTuDong(
            @RequestParam(required = false) Long maSanPhamId,
            @RequestParam(required = false) Long maMauSacId,
            @RequestParam(required = false) Long maKichThuocId,
            @RequestParam Map<String, String> requestParameters) {
        try {
            Map<String, Long> selectedOptions = new HashMap<>();
            requestParameters.forEach((name, value) -> {
                String prefix = "giaTriThuocTinhOptionIds[";
                if (!name.startsWith(prefix) || !name.endsWith("]") || value == null || value.isBlank()) return;
                String code = name.substring(prefix.length(), name.length() - 1);
                selectedOptions.put(code, Long.valueOf(value));
            });
            String sku = bienTheService.sinhMaSkuTheoThuocTinh(
                    maSanPhamId, maMauSacId, maKichThuocId, selectedOptions);
            return ResponseEntity.ok(Map.of("sku", sku, "barcode", bienTheService.sinhMaVachBarcodeTuDong(sku)));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    /**
     * API Thêm nhanh nhiều biến thể SKU cùng 1 lần - SIMPLAIN Matrix (Ma trận phân loại hàng).
     * Endpoint: POST /admin/bien-the/api/them-hang-loat
     */
    @PostMapping(value = "/api/them-hang-loat", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public ResponseEntity<?> apiThemHangLoat(@Valid @RequestBody ThemNhanhBienTheRequest request) {
        try {
            List<BienTheSanPham> ketQua = bienTheService.themHangLoat(request);
            Map<String, Object> res = new HashMap<>();
            res.put("success", true);
            res.put("soLuong", ketQua.size());
            res.put("message", "Đã tạo/cập nhật thành công " + ketQua.size() + " biến thể phân loại cho sản phẩm!");
            return ResponseEntity.status(HttpStatus.CREATED).body(res);
        } catch (IllegalArgumentException | IllegalStateException e) {
            Map<String, Object> err = new HashMap<>();
            err.put("success", false);
            err.put("message", e.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(err);
        } catch (Exception e) {
            Map<String, Object> err = new HashMap<>();
            err.put("success", false);
            err.put("message", "Đã xảy ra lỗi hệ thống khi thêm biến thể: " + e.getMessage());
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(err);
        }
    }
}
