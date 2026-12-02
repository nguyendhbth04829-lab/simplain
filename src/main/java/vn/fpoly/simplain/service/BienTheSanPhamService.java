package vn.fpoly.simplain.service;

import jakarta.persistence.EntityManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import vn.fpoly.simplain.dto.BienTheHangLoatItemRequest;
import vn.fpoly.simplain.dto.SkuAttributeView;
import vn.fpoly.simplain.dto.SkuCatalogOptionView;
import vn.fpoly.simplain.dto.ThemNhanhBienTheRequest;
import vn.fpoly.simplain.entity.*;
import vn.fpoly.simplain.inbound.LichSuBaoGiaService;
import vn.fpoly.simplain.repository.*;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Dịch vụ xử lý nghiệp vụ và Validate chuyên nghiệp cho Quản lý Biến thể sản phẩm (SKU),
 * Quản lý Tồn kho, Giá bán/Giá gốc và Upload nhiều hình ảnh (US09).
 *
 * <p>Đáp ứng tiêu chí US09:
 * 1. Map required legacy color/size plus selected catalog attributes to a product SKU identity.
 *    Chặn tạo trùng identity và chặn trùng mã SKU / Barcode.
 * 2. Quản lý Giá bán (gia_ban), Giá gốc (gia_goc) và Số lượng tồn kho (so_luong), hỗ trợ điều chỉnh tồn kho nhanh.
 * 3. Upload nhiều hình ảnh (hinh_anh) cùng lúc cho biến thể, kiểm tra định dạng file ảnh an toàn, chọn ảnh đại diện.
 * 4. Bảo vệ toàn vẹn dữ liệu khi xóa: Chặn xóa SKU đã phát sinh trong đơn hàng, giỏ hàng, đổi trả hoặc Flash Sale.
 */
@Service
public class BienTheSanPhamService {

    private static final long DUNG_LUONG_ANH_TOI_DA = 5L * 1024 * 1024; // 5MB / ảnh
    private static final List<String> DUOI_ANH_HOP_LE = Arrays.asList(".jpg", ".jpeg", ".png", ".webp", ".gif", ".svg");
    private record CatalogContext(
            List<ThuocTinhBienThe> definitions,
            Map<String, ThuocTinhBienThe> definitionsByCode,
            Map<Long, ThuocTinhBienTheGiaTri> valuesById) {}

    private final BienTheSanPhamRepository bienTheRepository;
    private final HinhAnhRepository hinhAnhRepository;
    private final SanPhamRepository sanPhamRepository;
    private final MauSacRepository mauSacRepository;
    private final KichThuocRepository kichThuocRepository;
    private final ThuocTinhBienTheRepository thuocTinhRepository;
    private final ThuocTinhBienTheGiaTriRepository thuocTinhGiaTriRepository;
    private final BienTheSanPhamThuocTinhRepository bienTheThuocTinhRepository;
    private final JdbcTemplate jdbcTemplate;
    private final EntityManager entityManager;
    private final LichSuBaoGiaService lichSuBaoGiaService;

    @Autowired
    public BienTheSanPhamService(BienTheSanPhamRepository bienTheRepository,
                                 HinhAnhRepository hinhAnhRepository,
                                 SanPhamRepository sanPhamRepository,
                                 MauSacRepository mauSacRepository,
                                 KichThuocRepository kichThuocRepository,
                                   ThuocTinhBienTheRepository thuocTinhRepository,
                                   ThuocTinhBienTheGiaTriRepository thuocTinhGiaTriRepository,
                                   BienTheSanPhamThuocTinhRepository bienTheThuocTinhRepository,
                                  JdbcTemplate jdbcTemplate,
                                  EntityManager entityManager,
                                  LichSuBaoGiaService lichSuBaoGiaService) {
        this.bienTheRepository = bienTheRepository;
        this.hinhAnhRepository = hinhAnhRepository;
        this.sanPhamRepository = sanPhamRepository;
        this.mauSacRepository = mauSacRepository;
        this.kichThuocRepository = kichThuocRepository;
        this.thuocTinhRepository = thuocTinhRepository;
        this.thuocTinhGiaTriRepository = thuocTinhGiaTriRepository;
        this.bienTheThuocTinhRepository = bienTheThuocTinhRepository;
        this.jdbcTemplate = jdbcTemplate;
        this.entityManager = entityManager;
        this.lichSuBaoGiaService = lichSuBaoGiaService;
    }

    /** Lấy danh sách SKU đã lọc theo sản phẩm, catalog options, từ khóa và trạng thái trước khi phân trang. */
    @Transactional(readOnly = true)
    public Page<BienTheSanPham> layDanhSachPhanTrang(String tuKhoa,
                                                     Long maSanPhamId,
                                                     List<Long> giaTriThuocTinhOptionIds,
                                                     Boolean kichHoat,
                                                     Pageable pageable) {
        String tuKhoaChuan = (tuKhoa != null && !tuKhoa.isBlank()) ? tuKhoa.trim() : null;
        List<Long> selectedOptionIds = giaTriThuocTinhOptionIds == null
                ? List.of()
                : giaTriThuocTinhOptionIds.stream().filter(Objects::nonNull).distinct().toList();
        List<Long> queryOptionIds = selectedOptionIds.isEmpty() ? List.of(-1L) : selectedOptionIds;
        Page<BienTheSanPham> pageData = bienTheRepository.timKiemPhanTrang(
                tuKhoaChuan, maSanPhamId, queryOptionIds, selectedOptionIds.size(), kichHoat, pageable);

        napThongTinHienThiChoDanhSach(pageData.getContent());
        return pageData;
    }

    /**
     * Accept only catalog values belonging to active wizard attributes, and at most one value
     * per attribute. The value ID determines its attribute dynamically.
     */
    @Transactional(readOnly = true)
    public Map<String, Long> chuanHoaThuocTinhLoc(List<Long> requestedOptionIds) {
        if (requestedOptionIds == null || requestedOptionIds.isEmpty()) return Map.of();

        List<ThuocTinhBienThe> definitions = layThuocTinhTaoSku();
        Map<Long, ThuocTinhBienThe> definitionsById = definitions.stream()
                .filter(definition -> definition.getId() != null)
                .collect(Collectors.toMap(ThuocTinhBienThe::getId, definition -> definition));
        List<Long> distinctRequestedIds = requestedOptionIds.stream()
                .filter(Objects::nonNull).distinct().toList();
        if (distinctRequestedIds.isEmpty()) return Map.of();
        Map<Long, ThuocTinhBienTheGiaTri> valuesById = thuocTinhGiaTriRepository
                .findByIdIn(distinctRequestedIds).stream()
                .collect(Collectors.toMap(ThuocTinhBienTheGiaTri::getId, value -> value));

        Map<Long, Long> selectedByAttribute = new LinkedHashMap<>();
        for (Long optionId : distinctRequestedIds) {
            ThuocTinhBienTheGiaTri option = valuesById.get(optionId);
            if (option == null || option.getThuocTinhBienThe() == null) continue;
            Long attributeId = option.getThuocTinhBienThe().getId();
            if (definitionsById.containsKey(attributeId)) selectedByAttribute.putIfAbsent(attributeId, optionId);
        }

        Map<String, Long> normalized = new LinkedHashMap<>();
        for (ThuocTinhBienThe definition : definitions) {
            Long selectedId = selectedByAttribute.get(definition.getId());
            if (selectedId != null) normalized.put(definition.getMaThuocTinh(), selectedId);
        }
        return normalized;
    }

    /**
     * Lấy chi tiết một biến thể SKU theo ID kèm danh sách toàn bộ hình ảnh.
     */
    @Transactional(readOnly = true)
    public BienTheSanPham layTheoId(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("ID biến thể sản phẩm không được để trống!");
        }
        BienTheSanPham bt = bienTheRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy biến thể sản phẩm với ID: " + id));
        napThongTinHienThiChoDanhSach(Collections.singletonList(bt));
        return bt;
    }

    @Transactional(readOnly = true)
    public List<ThuocTinhBienThe> layThuocTinhTuyChonSku() {
        return thuocTinhRepository.findByKichHoatTrueOrderByThuTuAscIdAsc().stream()
                .filter(definition -> !laThuocTinhLegacy(definition.getMaThuocTinh()))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ThuocTinhBienThe> layThuocTinhTaoSku() {
        return thuocTinhRepository.findByKichHoatTrueOrderByThuTuAscIdAsc();
    }

    @Transactional(readOnly = true)
    public Map<Long, List<SkuCatalogOptionView>> layGiaTriTaoSku(
            List<ThuocTinhBienThe> definitions, Map<String, Long> selectedIds) {
        Map<Long, List<ThuocTinhBienTheGiaTri>> optionsByAttribute =
                layGiaTriTuyChonSku(definitions, selectedIds);
        List<MauSac> colors = mauSacRepository.findAll();
        List<KichThuoc> sizes = kichThuocRepository.findAll();
        Map<Long, List<SkuCatalogOptionView>> result = new LinkedHashMap<>();
        for (ThuocTinhBienThe definition : definitions) {
            result.put(definition.getId(), optionsByAttribute
                    .getOrDefault(definition.getId(), List.of()).stream()
                    .map(option -> new SkuCatalogOptionView(option,
                            legacyLookupId(definition.getMaThuocTinh(), option, colors, sizes)))
                    .toList());
        }
        return result;
    }

    @Transactional(readOnly = true)
    public Map<Long, List<ThuocTinhBienTheGiaTri>> layGiaTriTuyChonSku(
            List<ThuocTinhBienThe> definitions, Map<String, Long> selectedIds) {
        Map<Long, List<ThuocTinhBienTheGiaTri>> valuesByAttribute = new LinkedHashMap<>();
        if (definitions == null || definitions.isEmpty()) return valuesByAttribute;

        Map<Long, ThuocTinhBienThe> definitionsById = definitions.stream()
                .filter(definition -> definition.getId() != null)
                .collect(Collectors.toMap(ThuocTinhBienThe::getId, definition -> definition));
        definitionsById.keySet().forEach(id -> valuesByAttribute.put(id, new ArrayList<>()));

        for (ThuocTinhBienTheGiaTri value : thuocTinhGiaTriRepository
                .findActiveByAttributeIds(new ArrayList<>(definitionsById.keySet()))) {
            valuesByAttribute.get(value.getThuocTinhBienThe().getId()).add(value);
        }

        if (selectedIds != null) {
            List<Long> selected = selectedIds.values().stream().filter(Objects::nonNull).distinct().toList();
            if (!selected.isEmpty()) {
                for (ThuocTinhBienTheGiaTri value : thuocTinhGiaTriRepository.findByIdIn(selected)) {
                    Long attributeId = value.getThuocTinhBienThe().getId();
                    List<ThuocTinhBienTheGiaTri> choices = valuesByAttribute.get(attributeId);
                    if (choices != null && !Boolean.TRUE.equals(value.getKichHoat())
                            && choices.stream().noneMatch(choice -> Objects.equals(choice.getId(), value.getId()))) {
                        choices.add(value);
                    }
                }
            }
        }
        return valuesByAttribute;
    }

    /**
     * Đếm tổng số biến thể SKU.
     */
    @Transactional(readOnly = true)
    public long demTongBienThe() {
        return bienTheRepository.count();
    }

    /**
     * Tính tổng số lượng tồn kho của toàn bộ SKU.
     */
    @Transactional(readOnly = true)
    public long tinhTongTonKho() {
        return bienTheRepository.tinhTongTonKho();
    }

    /**
     * Đếm số lượng SKU sắp hết hàng hoặc hết hàng (soLuong <= 5).
     */
    @Transactional(readOnly = true)
    public long demSkuSapHetHang() {
        return bienTheRepository.countBySoLuongLessThanEqual(5);
    }

    /**
     * Đếm tổng số hình ảnh sản phẩm & biến thể.
     */
    @Transactional(readOnly = true)
    public long demTongHinhAnh() {
        return hinhAnhRepository.count();
    }

    /**
     * Tạo mới biến thể sản phẩm (Map Sản phẩm + Màu sắc + Kích thước), quản lý giá/tồn kho và upload nhiều hình ảnh (US09).
     */
    @Transactional
    public BienTheSanPham them(BienTheSanPham bienThe, MultipartFile[] filesAnh, String duongDanAnhUrl) {
        if (bienThe == null) throw new IllegalArgumentException("Dữ liệu biến thể sản phẩm không được để trống!");
        CatalogContext catalog = taoCatalogContext(Collections.singletonList(bienThe.getGiaTriThuocTinhOptionIds()));
        validateSkuOptionSelections(bienThe, catalog, List.of());
        ganMaLegacyLookup(bienThe, catalog);
        validateLegacyFields(bienThe);
        SanPham sp = sanPhamRepository.findById(bienThe.getMaSanPhamId())
                .orElseThrow(() -> new IllegalArgumentException("Sản phẩm gốc được chọn không tồn tại trên hệ thống!"));
        mauSacRepository.findById(bienThe.getMaMauSacId())
                .orElseThrow(() -> new IllegalArgumentException("Màu sắc được chọn không tồn tại trên hệ thống!"));
        kichThuocRepository.findById(bienThe.getMaKichThuocId())
                .orElseThrow(() -> new IllegalArgumentException("Kích thước (Size) được chọn không tồn tại trên hệ thống!"));
        String identityKey = taoSkuIdentityKey(bienThe, catalog, List.of());
        if (bienTheRepository.existsBySkuIdentityKey(identityKey)) {
            throw new IllegalArgumentException("Biến thể với các thuộc tính đã chọn đã tồn tại trên hệ thống!");
        }
        if (bienThe.getMaSku() == null || bienThe.getMaSku().isBlank()) {
            bienThe.setMaSku(sinhMaSku(identityKey, sp, null));
        }
        chuanHoaVaValidateCoBan(bienThe);
        if (bienThe.getSoLuong() == 0) {
            bienThe.setKichHoat(false);
        }

        // The identity is independent from the user-editable visible SKU.
        if (bienTheRepository.existsByMaSkuIgnoreCase(bienThe.getMaSku())) {
            throw new IllegalArgumentException("Mã SKU [" + bienThe.getMaSku() + "] đã tồn tại trên hệ thống!");
        }

        if (bienTheRepository.existsByMaVachBarcodeIgnoreCase(bienThe.getMaVachBarcode())) {
            throw new IllegalArgumentException("Mã vạch Barcode [" + bienThe.getMaVachBarcode() + "] đã tồn tại trên hệ thống!");
        }

        // 5. Validate danh sách file ảnh tải lên TRƯỚC KHI lưu để đảm bảo tính nguyên tử (rollback nếu file lỗi)
        List<MultipartFile> danhSachFileHopLe = locVaValidateDanhSachFileAnh(filesAnh);
        bienThe.setSkuIdentityKey(identityKey);
        BienTheSanPham saved = bienTheRepository.save(bienThe);
        lichSuBaoGiaService.ghiGiaBanBanDau(saved);
        capNhatGiaTriThuocTinh(saved, catalog);

        // 6. Lưu nhiều hình ảnh gắn với biến thể và sản phẩm
        luuDanhSachHinhAnhSauValidate(saved.getMaSanPhamId(), saved.getId(), danhSachFileHopLe, duongDanAnhUrl);
        dongBoGiaCoBanSanPham(saved.getMaSanPhamId());

        return layTheoId(saved.getId());
    }

    /**
     * Cập nhật thông tin biến thể SKU, Giá bán/Giá gốc, Tồn kho và tải thêm nhiều hình ảnh mới (US09).
     */
    @Transactional
    public BienTheSanPham sua(Long id, BienTheSanPham duLieuMoi, MultipartFile[] filesAnh, String duongDanAnhUrl) {
        BienTheSanPham hienTai = layTheoId(id);
        if (duLieuMoi == null) throw new IllegalArgumentException("Dữ liệu biến thể sản phẩm không được để trống!");
        Boolean trangThaiDuocChon = duLieuMoi.getKichHoat();
        CatalogContext catalog = taoCatalogContext(Collections.singletonList(duLieuMoi.getGiaTriThuocTinhOptionIds()));
        List<BienTheSanPhamThuocTinh> existingRows =
                bienTheThuocTinhRepository.findByBienThe_Id(id);
        validateSkuOptionSelections(duLieuMoi, catalog, existingRows);
        ganMaLegacyLookup(duLieuMoi, catalog);
        validateLegacyFields(duLieuMoi);
        String identityKey = taoSkuIdentityKey(duLieuMoi, catalog, existingRows);
        if (bienTheRepository.existsBySkuIdentityKeyAndIdNot(identityKey, id)) {
            throw new IllegalArgumentException("Biến thể với các thuộc tính đã chọn đã tồn tại ở SKU khác!");
        }
        if (duLieuMoi.getMaSku() == null || duLieuMoi.getMaSku().isBlank()) {
            SanPham product = sanPhamRepository.findById(duLieuMoi.getMaSanPhamId())
                    .orElseThrow(() -> new IllegalArgumentException("Sản phẩm gốc được chọn không tồn tại trên hệ thống!"));
            duLieuMoi.setMaSku(sinhMaSku(identityKey, product, id));
        }
        chuanHoaVaValidateCoBan(duLieuMoi);

        // 1. Kiểm tra Sản phẩm, Màu sắc, Kích thước tồn tại
        sanPhamRepository.findById(duLieuMoi.getMaSanPhamId())
                .orElseThrow(() -> new IllegalArgumentException("Sản phẩm gốc được chọn không tồn tại trên hệ thống!"));
        mauSacRepository.findById(duLieuMoi.getMaMauSacId())
                .orElseThrow(() -> new IllegalArgumentException("Màu sắc được chọn không tồn tại trên hệ thống!"));
        kichThuocRepository.findById(duLieuMoi.getMaKichThuocId())
                .orElseThrow(() -> new IllegalArgumentException("Kích thước (Size) được chọn không tồn tại trên hệ thống!"));

        if (bienTheRepository.existsByMaSkuIgnoreCaseAndIdNot(duLieuMoi.getMaSku(), id)) {
            throw new IllegalArgumentException("Mã SKU [" + duLieuMoi.getMaSku() + "] đã được sử dụng ở biến thể khác!");
        }

        if (bienTheRepository.existsByMaVachBarcodeIgnoreCaseAndIdNot(duLieuMoi.getMaVachBarcode(), id)) {
            throw new IllegalArgumentException("Mã vạch Barcode [" + duLieuMoi.getMaVachBarcode() + "] đã được sử dụng ở biến thể khác!");
        }

        // Validate danh sách file ảnh mới if any.
        List<MultipartFile> danhSachFileHopLe = locVaValidateDanhSachFileAnh(filesAnh);

        Long maSanPhamIdCu = hienTai.getMaSanPhamId();
        BigDecimal giaBanCu = hienTai.getGiaBan();
        hienTai.setMaSanPhamId(duLieuMoi.getMaSanPhamId());
        hienTai.setMaMauSacId(duLieuMoi.getMaMauSacId());
        hienTai.setMaKichThuocId(duLieuMoi.getMaKichThuocId());
        hienTai.setSkuIdentityKey(identityKey);
        hienTai.setMaSku(duLieuMoi.getMaSku());
        hienTai.setMaVachBarcode(duLieuMoi.getMaVachBarcode());
        hienTai.setSoLuong(duLieuMoi.getSoLuong());
        hienTai.setGiaBan(duLieuMoi.getGiaBan());
        hienTai.setGiaGoc(duLieuMoi.getGiaGoc());
        hienTai.setKichHoat(duLieuMoi.getSoLuong() == 0 ? false
                : trangThaiDuocChon != null ? trangThaiDuocChon : hienTai.getKichHoat());
        hienTai.setGiaTriThuocTinhOptionIds(duLieuMoi.getGiaTriThuocTinhOptionIds());
        hienTai.setXoaGiaTriThuocTinh(duLieuMoi.getXoaGiaTriThuocTinh());

        BienTheSanPham updated = bienTheRepository.save(hienTai);
        lichSuBaoGiaService.ghiGiaBanNeuThayDoi(updated, giaBanCu);
        capNhatGiaTriThuocTinh(updated, catalog);

        // 6. Lưu thêm các hình ảnh mới (nếu người dùng chọn upload thêm)
        luuDanhSachHinhAnhSauValidate(updated.getMaSanPhamId(), updated.getId(), danhSachFileHopLe, duongDanAnhUrl);
        dongBoGiaCoBanSanPham(updated.getMaSanPhamId());
        if (!Objects.equals(maSanPhamIdCu, updated.getMaSanPhamId())) {
            dongBoGiaCoBanSanPham(maSanPhamIdCu);
        }

        return layTheoId(updated.getId());
    }

    /**
     * Cập nhật nhanh Số lượng tồn kho & Giá bán trực tiếp từ bảng danh sách (US09 Tiêu chí 2).
     */
    @Transactional
    public BienTheSanPham capNhatNhanhTonKhoVaGia(Long id, Integer soLuongMoi, BigDecimal giaBanMoi, BigDecimal giaGocMoi) {
        BienTheSanPham bt = layTheoId(id);

        if (soLuongMoi == null || soLuongMoi < 0 || soLuongMoi > 999999) {
            throw new IllegalArgumentException("Số lượng tồn kho phải từ 0 đến 999.999!");
        }
        if (giaBanMoi == null || giaBanMoi.compareTo(BigDecimal.ZERO) < 0 || giaBanMoi.compareTo(new BigDecimal("999999999")) > 0) {
            throw new IllegalArgumentException("Giá bán phải từ 0 đến 999.999.999 VNĐ!");
        }
        if (giaGocMoi != null) {
            if (giaGocMoi.compareTo(BigDecimal.ZERO) < 0 || giaGocMoi.compareTo(new BigDecimal("999999999")) > 0) {
                throw new IllegalArgumentException("Giá gốc phải từ 0 đến 999.999.999 VNĐ!");
            }
            bt.setGiaGoc(giaGocMoi);
        }

        BigDecimal giaBanCu = bt.getGiaBan();
        bt.setSoLuong(soLuongMoi);
        if (soLuongMoi == 0) {
            bt.setKichHoat(false);
        }
        bt.setGiaBan(giaBanMoi);
        BienTheSanPham updated = bienTheRepository.save(bt);
        lichSuBaoGiaService.ghiGiaBanNeuThayDoi(updated, giaBanCu);
        dongBoGiaCoBanSanPham(updated.getMaSanPhamId());
        return updated;
    }

    /**
     * Upload bổ sung nhiều hình ảnh cho một biến thể SKU.
     */
    @Transactional
    public int uploadThemNhieuHinhAnh(Long bienTheId, MultipartFile[] filesAnh, String duongDanAnhUrl) {
        BienTheSanPham bt = layTheoId(bienTheId);
        List<MultipartFile> danhSachFileHopLe = locVaValidateDanhSachFileAnh(filesAnh);
        boolean coUrl = duongDanAnhUrl != null && !duongDanAnhUrl.isBlank();

        if (danhSachFileHopLe.isEmpty() && !coUrl) {
            throw new IllegalArgumentException("Vui lòng chọn ít nhất 1 file hình ảnh hoặc nhập đường dẫn ảnh để tải lên!");
        }

        return luuDanhSachHinhAnhSauValidate(bt.getMaSanPhamId(), bt.getId(), danhSachFileHopLe, duongDanAnhUrl);
    }

    /**
     * Đặt một hình ảnh làm Ảnh đại diện chính cho biến thể SKU.
     */
    @Transactional
    public HinhAnh chonAnhDaiDien(Long hinhAnhId) {
        HinhAnh anhChon = hinhAnhRepository.findById(hinhAnhId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy hình ảnh với ID: " + hinhAnhId));

        if (anhChon.getMaBienTheId() != null) {
            List<HinhAnh> danhSachCungBienThe = hinhAnhRepository
                    .findByMaBienTheIdOrderByLaAnhDaiDienDescThuTuAscIdAsc(anhChon.getMaBienTheId());
            for (HinhAnh ha : danhSachCungBienThe) {
                ha.setLaAnhDaiDien(ha.getId().equals(hinhAnhId));
            }
            hinhAnhRepository.saveAll(danhSachCungBienThe);
        } else {
            anhChon.setLaAnhDaiDien(true);
            hinhAnhRepository.save(anhChon);
        }
        return anhChon;
    }

    /**
     * Xóa một hình ảnh của biến thể SKU.
     */
    @Transactional
    public Long xoaHinhAnh(Long hinhAnhId) {
        HinhAnh anh = hinhAnhRepository.findById(hinhAnhId)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy hình ảnh với ID: " + hinhAnhId));
        Long maBienTheId = anh.getMaBienTheId();
        boolean dangLaDaiDien = Boolean.TRUE.equals(anh.getLaAnhDaiDien());

        hinhAnhRepository.delete(anh);
        hinhAnhRepository.flush();

        // Nếu vừa xóa ảnh đại diện thì tự động đôn ảnh đầu tiên còn lại lên làm ảnh đại diện
        if (dangLaDaiDien && maBienTheId != null) {
            List<HinhAnh> conLai = hinhAnhRepository.findByMaBienTheIdOrderByLaAnhDaiDienDescThuTuAscIdAsc(maBienTheId);
            if (!conLai.isEmpty()) {
                HinhAnh dauTien = conLai.get(0);
                dauTien.setLaAnhDaiDien(true);
                hinhAnhRepository.save(dauTien);
            }
        }
        return maBienTheId;
    }

    /**
     * Đổi nhanh trạng thái Kích hoạt (Đang bán / Tạm ngừng) của biến thể SKU.
     */
    @Transactional
    public BienTheSanPham doiTrangThai(Long id) {
        BienTheSanPham bt = layTheoId(id);
        boolean trangThaiMoi = (bt.getKichHoat() == null || !bt.getKichHoat());
        if (trangThaiMoi && (bt.getSoLuong() == null || bt.getSoLuong() == 0)) {
            throw new IllegalArgumentException("SKU hết hàng không thể mở bán. Hãy cập nhật tồn kho trước.");
        }
        bt.setKichHoat(trangThaiMoi);
        BienTheSanPham updated = bienTheRepository.save(bt);
        dongBoGiaCoBanSanPham(updated.getMaSanPhamId());
        return updated;
    }

    /**
     * Xóa biến thể SKU (Chặn xóa nếu đã phát sinh đơn hàng, giỏ hàng, đổi trả hoặc Flash Sale).
     */
    @Transactional
    public void xoa(Long id) {
        BienTheSanPham bt = layTheoId(id);

        long soChiTietDonHang = demBanGhiThamChieu("chi_tiet_don_hang", "ma_bien_the_id", id);
        if (soChiTietDonHang > 0) {
            throw new IllegalStateException(
                    "Không thể xóa biến thể SKU [" + bt.getMaSku() + "] vì đã phát sinh trong " + soChiTietDonHang + " chi tiết đơn hàng!"
            );
        }

        long soGioHang = demBanGhiThamChieu("chi_tiet_gio_hang", "ma_bien_the_id", id);
        if (soGioHang > 0) {
            throw new IllegalStateException(
                    "Không thể xóa biến thể SKU [" + bt.getMaSku() + "] vì đang có khách hàng lưu trong giỏ hàng!"
            );
        }

        long soDoiTra = demBanGhiThamChieu("chi_tiet_san_pham_doi_tra", "ma_bien_the_moi_id", id);
        if (soDoiTra > 0) {
            throw new IllegalStateException(
                    "Không thể xóa biến thể SKU [" + bt.getMaSku() + "] vì đang được tham chiếu trong phiếu đổi trả!"
            );
        }

        long soFlashSale = demBanGhiThamChieu("chi_tiet_flash_sale", "ma_bien_the_id", id);
        if (soFlashSale > 0) {
            throw new IllegalStateException(
                    "Không thể xóa biến thể SKU [" + bt.getMaSku() + "] vì đang nằm trong chương trình Flash Sale!"
            );
        }

        Long maSanPhamId = bt.getMaSanPhamId();
        try {
            // Xóa các hình ảnh gắn riêng với biến thể này trước khi xóa biến thể
            hinhAnhRepository.deleteByMaBienTheId(id);
            hinhAnhRepository.flush();
            bienTheThuocTinhRepository.deleteByBienThe_Id(id);

            bienTheRepository.delete(bt);
            bienTheRepository.flush();
            dongBoGiaCoBanSanPham(maSanPhamId);
        } catch (DataIntegrityViolationException e) {
            throw new IllegalStateException(
                    "Không thể xóa biến thể SKU [" + bt.getMaSku() + "] do đang được tham chiếu bởi dữ liệu giao dịch trên hệ thống!"
            );
        }
    }

    private void dongBoGiaCoBanSanPham(Long maSanPhamId) {
        if (maSanPhamId == null) {
            return;
        }
        sanPhamRepository.findById(maSanPhamId).ifPresent(sp -> {
            BigDecimal giaMin = bienTheRepository.findByMaSanPhamIdOrderByIdDesc(maSanPhamId).stream()
                    .filter(bt -> Boolean.TRUE.equals(bt.getKichHoat()) && bt.getGiaBan() != null)
                    .map(BienTheSanPham::getGiaBan)
                    .min(BigDecimal::compareTo)
                    .orElse(BigDecimal.ZERO);
            if (sp.getGiaCoBan() == null || sp.getGiaCoBan().compareTo(giaMin) != 0) {
                sp.setGiaCoBan(giaMin);
                sanPhamRepository.save(sp);
            }
        });
    }

    private void napThongTinHienThiChoDanhSach(List<BienTheSanPham> danhSach) {
        if (danhSach == null || danhSach.isEmpty()) {
            return;
        }

        Map<Long, SanPham> mapSanPham = sanPhamRepository.findAll().stream()
                .collect(Collectors.toMap(SanPham::getId, sp -> sp, (a, b) -> a));
        Map<Long, MauSac> mapMauSac = mauSacRepository.findAll().stream()
                .collect(Collectors.toMap(MauSac::getId, ms -> ms, (a, b) -> a));
        Map<Long, KichThuoc> mapKichThuoc = kichThuocRepository.findAll().stream()
                .collect(Collectors.toMap(KichThuoc::getId, kt -> kt, (a, b) -> a));
        List<ThuocTinhBienThe> danhSachThuocTinh = thuocTinhRepository
                .findAll(Sort.by("thuTu").ascending().and(Sort.by("id").ascending()));
        List<Long> bienTheIds = danhSach.stream().map(BienTheSanPham::getId).filter(Objects::nonNull).toList();
        Map<Long, Map<String, String>> giaTriTheoSku = new HashMap<>();
        Map<Long, Map<String, String>> maMauTheoSku = new HashMap<>();
        Map<Long, Map<String, Long>> giaTriOptionTheoSku = new HashMap<>();
        if (!bienTheIds.isEmpty()) {
            for (BienTheSanPhamThuocTinh giaTri : bienTheThuocTinhRepository.findByBienThe_IdIn(bienTheIds)) {
                String ma = giaTri.getThuocTinh().getMaThuocTinh();
                giaTriTheoSku.computeIfAbsent(giaTri.getBienThe().getId(), ignored -> new LinkedHashMap<>())
                        .put(ma, giaTri.getGiaTri());
                if (giaTri.getMaMauHex() != null) {
                    maMauTheoSku.computeIfAbsent(giaTri.getBienThe().getId(), ignored -> new LinkedHashMap<>())
                            .put(ma, giaTri.getMaMauHex());
                }
                if (!laThuocTinhLegacy(ma) && giaTri.getThuocTinhBienTheGiaTri() != null) {
                    giaTriOptionTheoSku.computeIfAbsent(giaTri.getBienThe().getId(), ignored -> new LinkedHashMap<>())
                            .put(ma, giaTri.getThuocTinhBienTheGiaTri().getId());
                }
            }
        }

        for (BienTheSanPham bt : danhSach) {
            SanPham sp = mapSanPham.get(bt.getMaSanPhamId());
            if (sp != null) {
                bt.setMaSanPham(sp.getMaSanPham());
                bt.setTenSanPham(sp.getTenSanPham());
                bt.setDuongDanSlug(sp.getDuongDanSlug());
            } else {
                bt.setTenSanPham("Sản phẩm #" + bt.getMaSanPhamId());
            }

            MauSac ms = mapMauSac.get(bt.getMaMauSacId());
            if (ms != null) {
                bt.setTenMauSac(ms.getTenMau());
                bt.setMaMauHex(ms.getMaMau());
            } else {
                bt.setTenMauSac("Màu #" + bt.getMaMauSacId());
                bt.setMaMauHex("#000000");
            }

            KichThuoc kt = mapKichThuoc.get(bt.getMaKichThuocId());
            if (kt != null) {
                bt.setMaKichThuoc(kt.getMaKichThuoc());
                bt.setTenKichThuoc(kt.getTenKichThuoc());
            } else {
                bt.setMaKichThuoc("SIZE#" + bt.getMaKichThuocId());
            }

            Map<String, String> giaTriSku = giaTriTheoSku.getOrDefault(bt.getId(), Map.of());
            Map<String, String> maMauSku = maMauTheoSku.getOrDefault(bt.getId(), Map.of());
            Map<String, Long> selectedOptions = giaTriOptionTheoSku.getOrDefault(bt.getId(), Map.of());
            Map<String, String> hienThiThuocTinh = new LinkedHashMap<>();
            Map<String, String> hienThiMaMau = new LinkedHashMap<>();
            List<SkuAttributeView> thuocTinhHienThi = new ArrayList<>();
            for (ThuocTinhBienThe thuocTinh : danhSachThuocTinh) {
                String ma = thuocTinh.getMaThuocTinh();
                String giaTri = giaTriSku.get(ma);
                if (giaTri == null && "mauSac".equalsIgnoreCase(ma) && ms != null) giaTri = ms.getTenMau();
                if (giaTri == null && "kichThuoc".equalsIgnoreCase(ma) && kt != null) giaTri = kt.getTenKichThuoc();
                hienThiThuocTinh.put(ma, giaTri != null ? giaTri : "");
                String maMau = maMauSku.get(ma);
                if (maMau == null && "mauSac".equalsIgnoreCase(ma) && ms != null && laMaHexHopLe(ms.getMaMau())) {
                    maMau = ms.getMaMau().trim().toUpperCase(Locale.ROOT);
                }
                if (maMau != null) hienThiMaMau.put(ma, maMau);
                if (giaTri != null && !giaTri.isBlank()) {
                    String ten = thuocTinh.getTenThuocTinh();
                    thuocTinhHienThi.add(new SkuAttributeView(
                            ten == null || ten.isBlank() ? ma : ten, giaTri, maMau));
                }
            }
            bt.setGiaTriThuocTinh(hienThiThuocTinh);
            bt.setMaMauGiaTriThuocTinh(hienThiMaMau);
            bt.setThuocTinhHienThi(thuocTinhHienThi);
            bt.setThuocTinhTomTat(thuocTinhHienThi.stream()
                    .map(attribute -> attribute.name() + ": " + attribute.value())
                    .collect(Collectors.joining(" · ")));
            bt.setGiaTriThuocTinhOptionIds(new LinkedHashMap<>(selectedOptions));

            List<HinhAnh> dsAnh = hinhAnhRepository.findByMaBienTheIdOrderByLaAnhDaiDienDescThuTuAscIdAsc(bt.getId());
            bt.setDanhSachHinhAnh(dsAnh);
            if (!dsAnh.isEmpty()) {
                bt.setAnhDaiDienUrl(dsAnh.get(0).getDuongDanAnh());
            } else {
                bt.setAnhDaiDienUrl(null);
            }
        }
    }

    private CatalogContext taoCatalogContext(Collection<Map<String, Long>> selections) {
        List<ThuocTinhBienThe> definitions =
                thuocTinhRepository.findAll(Sort.by("thuTu").ascending().and(Sort.by("id").ascending()));
        Map<String, ThuocTinhBienThe> definitionsByCode = definitions.stream()
                .filter(definition -> definition.getMaThuocTinh() != null)
                .collect(Collectors.toMap(
                        definition -> definition.getMaThuocTinh().toLowerCase(Locale.ROOT),
                        definition -> definition,
                        (first, ignored) -> first));
        List<Long> selectedIds = selections == null ? List.of() : selections.stream()
                .filter(Objects::nonNull)
                .flatMap(selection -> selection.values().stream())
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        Map<Long, ThuocTinhBienTheGiaTri> valuesById = selectedIds.isEmpty() ? new LinkedHashMap<>()
                : thuocTinhGiaTriRepository.findByIdIn(selectedIds).stream()
                .collect(Collectors.toMap(ThuocTinhBienTheGiaTri::getId, value -> value,
                        (first, ignored) -> first, LinkedHashMap::new));
        return new CatalogContext(definitions, definitionsByCode, valuesById);
    }

    private void validateSkuOptionSelections(BienTheSanPham bienThe,
                                             CatalogContext catalog,
                                             List<BienTheSanPhamThuocTinh> existingRows) {
        Map<String, BienTheSanPhamThuocTinh> existing = new HashMap<>();
        if (existingRows != null) {
            existingRows.forEach(row -> existing.put(
                    row.getThuocTinh().getMaThuocTinh().toLowerCase(Locale.ROOT), row));
        }
        Map<String, Long> selections = bienThe.getGiaTriThuocTinhOptionIds();
        Set<String> clearCodes = bienThe.getXoaGiaTriThuocTinh() == null ? Set.of()
                : bienThe.getXoaGiaTriThuocTinh().stream().filter(Objects::nonNull)
                .map(code -> code.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());

        for (String code : clearCodes) {
            ThuocTinhBienThe definition = catalog.definitionsByCode().get(code);
            if (definition == null || laThuocTinhLegacy(definition.getMaThuocTinh())
                    || !Boolean.TRUE.equals(definition.getKichHoat())) {
                throw new IllegalArgumentException("Chỉ có thể xóa giá trị của thuộc tính bổ sung đang hoạt động.");
            }
            if (!existing.containsKey(code)) continue;
            if (findSelection(selections, code) != null) {
                throw new IllegalArgumentException("Không thể vừa chọn vừa xóa cùng một giá trị thuộc tính.");
            }
        }

        if (selections == null) return;
        Set<String> submittedCodes = new HashSet<>();
        for (Map.Entry<String, Long> selection : selections.entrySet()) {
            String code = selection.getKey() == null ? "" : selection.getKey().toLowerCase(Locale.ROOT);
            Long selectedId = selection.getValue();
            if (!submittedCodes.add(code)) {
                throw new IllegalArgumentException("Mỗi thuộc tính chỉ được chọn một giá trị.");
            }

            ThuocTinhBienThe definition = catalog.definitionsByCode().get(code);
            if (definition == null) {
                throw new IllegalArgumentException("Thuộc tính được chọn không hợp lệ.");
            }
            if (selectedId == null) continue;
            ThuocTinhBienTheGiaTri option = catalog.valuesById().get(selectedId);
            if (option == null || !Objects.equals(option.getThuocTinhBienThe().getId(), definition.getId())) {
                throw new IllegalArgumentException("Giá trị đã chọn không thuộc thuộc tính tương ứng.");
            }
            BienTheSanPhamThuocTinh current = existing.get(code);
            boolean unchangedCurrentValue = current != null && current.getThuocTinhBienTheGiaTri() != null
                    && Objects.equals(current.getThuocTinhBienTheGiaTri().getId(), selectedId);
            if ((!Boolean.TRUE.equals(definition.getKichHoat())
                    || !Boolean.TRUE.equals(option.getKichHoat())) && !unchangedCurrentValue) {
                throw new IllegalArgumentException("Không thể chọn thuộc tính hoặc giá trị đã ngừng sử dụng.");
            }
        }
    }

    private Long findSelection(Map<String, Long> selections, String code) {
        if (selections == null) return null;
        return selections.entrySet().stream()
                .filter(entry -> entry.getKey() != null && entry.getKey().equalsIgnoreCase(code))
                .map(Map.Entry::getValue)
                .filter(Objects::nonNull)
                .findFirst()
                .orElse(null);
    }

    private void capNhatGiaTriThuocTinh(BienTheSanPham bienThe, CatalogContext catalog) {
        Map<String, BienTheSanPhamThuocTinh> existing = new HashMap<>();
        if (bienThe.getId() != null) {
            bienTheThuocTinhRepository.findByBienThe_Id(bienThe.getId()).stream()
                    .forEach(value -> existing.put(
                            value.getThuocTinh().getMaThuocTinh().toLowerCase(Locale.ROOT), value));
        }
        MauSac mauSac = mauSacRepository.findById(bienThe.getMaMauSacId()).orElse(null);
        KichThuoc kichThuoc = kichThuocRepository.findById(bienThe.getMaKichThuocId()).orElse(null);
        Map<String, String> valuesToPersist = new LinkedHashMap<>();
        Map<String, String> colorsToPersist = new LinkedHashMap<>();
        List<BienTheSanPhamThuocTinh> records = new ArrayList<>();
        for (ThuocTinhBienThe definition : catalog.definitions()) {
            if (!laThuocTinhLegacy(definition.getMaThuocTinh())) continue;
            if (findSelection(bienThe.getGiaTriThuocTinhOptionIds(), definition.getMaThuocTinh()) != null) continue;
            String key = definition.getMaThuocTinh();
            String value = "mauSac".equalsIgnoreCase(key)
                    ? mauSac != null ? mauSac.getTenMau() : null
                    : kichThuoc != null ? kichThuoc.getTenKichThuoc() : null;
            if (value != null && !value.isBlank()) {
                valuesToPersist.put(key, value.trim());
                if ("mauSac".equalsIgnoreCase(key) && mauSac != null && laMaHexHopLe(mauSac.getMaMau())) {
                    colorsToPersist.put(key, mauSac.getMaMau().trim().toUpperCase(Locale.ROOT));
                }
                BienTheSanPhamThuocTinh record = existing.get(key.toLowerCase(Locale.ROOT));
                if (record == null) {
                    record = BienTheSanPhamThuocTinh.builder()
                            .bienThe(bienThe)
                            .thuocTinh(definition)
                            .build();
                }
                record.setGiaTri(valuesToPersist.get(key));
                record.setMaMauHex(colorsToPersist.get(key));
                record.setThuocTinhBienTheGiaTri(layHoacTaoGiaTriCatalog(
                        definition, record.getGiaTri(), colorsToPersist.get(key)));
                records.add(record);
            }
        }

        Set<String> clearCodes = new HashSet<>();
        if (bienThe.getXoaGiaTriThuocTinh() != null) {
            bienThe.getXoaGiaTriThuocTinh().stream().filter(Objects::nonNull)
                    .map(code -> code.toLowerCase(Locale.ROOT)).forEach(clearCodes::add);
        }
        for (String code : clearCodes) {
            ThuocTinhBienThe definition = catalog.definitionsByCode().get(code);
            BienTheSanPhamThuocTinh record = existing.get(code);
            if (definition == null || laThuocTinhLegacy(definition.getMaThuocTinh())
                    || !Boolean.TRUE.equals(definition.getKichHoat())) {
                throw new IllegalArgumentException("Chỉ có thể xóa giá trị của thuộc tính bổ sung đang hoạt động.");
            }
            if (record == null) continue;
            if (bienThe.getGiaTriThuocTinhOptionIds() != null
                    && findSelection(bienThe.getGiaTriThuocTinhOptionIds(), definition.getMaThuocTinh()) != null) {
                throw new IllegalArgumentException("Không thể vừa chọn vừa xóa cùng một giá trị thuộc tính.");
            }
            bienTheThuocTinhRepository.delete(record);
            existing.remove(code);
        }

        if (bienThe.getGiaTriThuocTinhOptionIds() != null) {
            for (Map.Entry<String, Long> selection : bienThe.getGiaTriThuocTinhOptionIds().entrySet()) {
                String code = selection.getKey() == null ? "" : selection.getKey().toLowerCase(Locale.ROOT);
                Long selectedId = selection.getValue();
                if (selectedId == null) continue; // Blank is optional; only the explicit clear control deletes.
                ThuocTinhBienThe definition = catalog.definitionsByCode().get(code);
                if (definition == null) {
                    throw new IllegalArgumentException("Thuộc tính được chọn không hợp lệ.");
                }
                ThuocTinhBienTheGiaTri option = catalog.valuesById().get(selectedId);
                if (option == null || !Objects.equals(
                        option.getThuocTinhBienThe().getId(), definition.getId())) {
                    throw new IllegalArgumentException("Giá trị đã chọn không thuộc thuộc tính tương ứng.");
                }
                BienTheSanPhamThuocTinh current = existing.get(code);
                boolean unchangedCurrentValue = current != null && current.getThuocTinhBienTheGiaTri() != null
                        && Objects.equals(current.getThuocTinhBienTheGiaTri().getId(), selectedId);
                if ((!Boolean.TRUE.equals(definition.getKichHoat())
                        || !Boolean.TRUE.equals(option.getKichHoat())) && !unchangedCurrentValue) {
                    throw new IllegalArgumentException("Không thể chọn thuộc tính hoặc giá trị đã ngừng sử dụng.");
                }

                if (current == null) {
                    current = BienTheSanPhamThuocTinh.builder()
                            .bienThe(bienThe)
                            .thuocTinh(definition)
                            .build();
                    existing.put(code, current);
                }
                current.setGiaTri(option.getGiaTri());
                current.setMaMauHex(option.getMaMauHex());
                current.setThuocTinhBienTheGiaTri(option);
                valuesToPersist.put(definition.getMaThuocTinh(), option.getGiaTri());
                if (option.getMaMauHex() != null) {
                    colorsToPersist.put(definition.getMaThuocTinh(), option.getMaMauHex());
                }
                records.add(current);
            }
        }

        if (!records.isEmpty()) bienTheThuocTinhRepository.saveAll(records);
        bienThe.setGiaTriThuocTinh(valuesToPersist);
        bienThe.setMaMauGiaTriThuocTinh(colorsToPersist);
    }

    private void ganMaLegacyLookup(BienTheSanPham bienThe, CatalogContext catalog) {
        Map<String, Long> selections = bienThe.getGiaTriThuocTinhOptionIds();
        Long colorOptionId = findSelection(selections, "mauSac");
        if (colorOptionId != null) {
            Long lookupId = legacyLookupId("mauSac", catalog.valuesById().get(colorOptionId),
                    mauSacRepository.findAll(), List.of());
            if (lookupId == null) {
                throw new IllegalArgumentException("Giá trị màu đã chọn chưa liên kết với màu sắc dùng cho SKU.");
            }
            bienThe.setMaMauSacId(lookupId);
        }
        Long sizeOptionId = findSelection(selections, "kichThuoc");
        if (sizeOptionId != null) {
            Long lookupId = legacyLookupId("kichThuoc", catalog.valuesById().get(sizeOptionId),
                    List.of(), kichThuocRepository.findAll());
            if (lookupId == null) {
                throw new IllegalArgumentException("Giá trị kích thước đã chọn chưa liên kết với kích thước dùng cho SKU.");
            }
            bienThe.setMaKichThuocId(lookupId);
        }
    }

    private Long legacyLookupId(String code,
                                ThuocTinhBienTheGiaTri option,
                                List<MauSac> colors,
                                List<KichThuoc> sizes) {
        if (option == null || code == null) return null;
        String normalizedValue = ThuocTinhBienTheGiaTriNormalizer.chuanHoa(option.getGiaTri());
        Set<Long> matches = new LinkedHashSet<>();
        if ("mauSac".equalsIgnoreCase(code)) {
            colors.stream().filter(color -> !Boolean.FALSE.equals(color.getKichHoat()))
                    .filter(color -> normalizedValue.equals(
                            ThuocTinhBienTheGiaTriNormalizer.chuanHoa(color.getTenMau()))
                            || (laMaHexHopLe(option.getMaMauHex())
                            && option.getMaMauHex().equalsIgnoreCase(color.getMaMau())))
                    .map(MauSac::getId).filter(Objects::nonNull).forEach(matches::add);
        } else if ("kichThuoc".equalsIgnoreCase(code)) {
            sizes.stream().filter(size -> !Boolean.FALSE.equals(size.getKichHoat()))
                    .filter(size -> normalizedValue.equals(
                            ThuocTinhBienTheGiaTriNormalizer.chuanHoa(size.getMaKichThuoc()))
                            || normalizedValue.equals(
                            ThuocTinhBienTheGiaTriNormalizer.chuanHoa(size.getTenKichThuoc())))
                    .map(KichThuoc::getId).filter(Objects::nonNull).forEach(matches::add);
        }
        return matches.size() == 1 ? matches.iterator().next() : null;
    }

    private void validateLegacyFields(BienTheSanPham bienThe) {
        if (bienThe.getMaSanPhamId() == null) throw new IllegalArgumentException("Vui lòng chọn sản phẩm gốc!");
        if (bienThe.getMaMauSacId() == null) throw new IllegalArgumentException("Vui lòng chọn màu sắc cho biến thể!");
        if (bienThe.getMaKichThuocId() == null) {
            throw new IllegalArgumentException("Vui lòng chọn kích thước (Size) cho biến thể!");
        }
    }

    private String taoSkuIdentityKey(BienTheSanPham bienThe,
                                     CatalogContext catalog,
                                     List<BienTheSanPhamThuocTinh> existingRows) {
        validateLegacyFields(bienThe);
        Map<Long, Long> selectedByAttributeId = new TreeMap<>();
        Map<String, Long> submitted = bienThe.getGiaTriThuocTinhOptionIds() == null
                ? Map.of() : bienThe.getGiaTriThuocTinhOptionIds();
        Set<String> cleared = bienThe.getXoaGiaTriThuocTinh() == null ? Set.of()
                : bienThe.getXoaGiaTriThuocTinh().stream().filter(Objects::nonNull)
                .map(code -> code.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());

        if (existingRows != null) {
            for (BienTheSanPhamThuocTinh row : existingRows) {
                ThuocTinhBienThe definition = row.getThuocTinh();
                String code = definition == null || definition.getMaThuocTinh() == null
                        ? "" : definition.getMaThuocTinh().toLowerCase(Locale.ROOT);
                if (code.isBlank() || definition.getId() == null) {
                    throw new IllegalArgumentException("Thuộc tính SKU hiện tại chưa có ID catalog ổn định.");
                }
                if (laThuocTinhLegacy(code) || cleared.contains(code)
                        || findSelection(submitted, code) != null) continue;
                ThuocTinhBienTheGiaTri value = row.getThuocTinhBienTheGiaTri();
                if (value == null || value.getId() == null
                        || definition.getId() == null
                        || value.getThuocTinhBienThe() == null
                        || !Objects.equals(definition.getId(), value.getThuocTinhBienThe().getId())) {
                    throw new IllegalArgumentException("Thuộc tính SKU hiện tại chưa liên kết với giá trị catalog ổn định.");
                }
                putIdentitySelection(selectedByAttributeId, definition.getId(), value.getId());
            }
        }

        for (Map.Entry<String, Long> selection : submitted.entrySet()) {
            if (selection.getValue() == null) continue;
            ThuocTinhBienThe definition = catalog.definitionsByCode()
                    .get(selection.getKey().toLowerCase(Locale.ROOT));
            ThuocTinhBienTheGiaTri value = catalog.valuesById().get(selection.getValue());
            if (definition == null || definition.getId() == null || value == null
                    || value.getThuocTinhBienThe() == null
                    || !Objects.equals(definition.getId(), value.getThuocTinhBienThe().getId())) {
                throw new IllegalArgumentException("Giá trị đã chọn không thuộc thuộc tính tương ứng.");
            }
            putIdentitySelection(selectedByAttributeId, definition.getId(), value.getId());
        }

        addLegacyIdentitySelection(selectedByAttributeId, bienThe, catalog, "mauSac",
                bienThe.getMaMauSacId());
        addLegacyIdentitySelection(selectedByAttributeId, bienThe, catalog, "kichThuoc",
                bienThe.getMaKichThuocId());

        List<SkuIdentity.AttributeValue> selections = selectedByAttributeId.entrySet().stream()
                .map(entry -> new SkuIdentity.AttributeValue(entry.getKey(), entry.getValue()))
                .toList();
        return SkuIdentity.sha256(SkuIdentity.canonical(bienThe.getMaSanPhamId(), selections));
    }

    private void addLegacyIdentitySelection(Map<Long, Long> selectedByAttributeId,
                                            BienTheSanPham bienThe,
                                            CatalogContext catalog,
                                            String code,
                                            Long legacyLookupId) {
        ThuocTinhBienThe definition = catalog.definitionsByCode().get(code.toLowerCase(Locale.ROOT));
        if (definition == null || definition.getId() == null) {
            throw new IllegalStateException("SKU identity requires the migrated " + code + " attribute definition.");
        }
        Long optionId = findSelection(bienThe.getGiaTriThuocTinhOptionIds(), code);
        if (optionId == null) {
            ThuocTinhBienTheGiaTri option = taoHoacTimLegacyOption(definition, code, legacyLookupId);
            optionId = option.getId();
            catalog.valuesById().put(optionId, option);
            Map<String, Long> selections = bienThe.getGiaTriThuocTinhOptionIds() == null
                    ? new LinkedHashMap<>()
                    : new LinkedHashMap<>(bienThe.getGiaTriThuocTinhOptionIds());
            bienThe.setGiaTriThuocTinhOptionIds(selections);
            bienThe.getGiaTriThuocTinhOptionIds().put(code, optionId);
        } else {
            ThuocTinhBienTheGiaTri option = catalog.valuesById().get(optionId);
            if (option == null || option.getThuocTinhBienThe() == null
                    || !Objects.equals(definition.getId(), option.getThuocTinhBienThe().getId())) {
                throw new IllegalArgumentException("Giá trị " + code + " không hợp lệ.");
            }
        }
        putIdentitySelection(selectedByAttributeId, definition.getId(), optionId);
    }

    private ThuocTinhBienTheGiaTri taoHoacTimLegacyOption(
            ThuocTinhBienThe definition, String code, Long lookupId) {
        if (lookupId == null) {
            throw new IllegalArgumentException("A legacy SKU attribute needs a linked catalog value.");
        }
        List<MauSac> colors = mauSacRepository.findAll();
        List<KichThuoc> sizes = kichThuocRepository.findAll();
        List<ThuocTinhBienTheGiaTri> linkedOptions =
                thuocTinhGiaTriRepository.findByThuocTinhBienThe_IdOrderByThuTuAscIdAsc(definition.getId());
        List<ThuocTinhBienTheGiaTri> matches = linkedOptions.stream()
                .filter(option -> Objects.equals(legacyLookupId(code, option, colors, sizes), lookupId))
                .toList();
        if (matches.size() == 1) return matches.get(0);
        if (matches.size() > 1 || !legacyLookupIsUnambiguous(code, lookupId, colors, sizes)) {
            throw new IllegalArgumentException("Giá trị legacy đã chọn không ánh xạ duy nhất tới catalog SKU.");
        }

        if ("mauSac".equalsIgnoreCase(code)) {
            MauSac color = mauSacRepository.findById(lookupId)
                    .orElseThrow(() -> new IllegalArgumentException("Màu sắc được chọn không tồn tại trên hệ thống!"));
            String hex = laMaHexHopLe(color.getMaMau()) ? color.getMaMau().trim().toUpperCase(Locale.ROOT) : null;
            return layHoacTaoGiaTriCatalog(definition, color.getTenMau(), hex);
        }
        KichThuoc size = kichThuocRepository.findById(lookupId)
                .orElseThrow(() -> new IllegalArgumentException("Kích thước (Size) được chọn không tồn tại trên hệ thống!"));
        return layHoacTaoGiaTriCatalog(definition, size.getTenKichThuoc(), null);
    }

    private boolean legacyLookupIsUnambiguous(String code,
                                              Long lookupId,
                                              List<MauSac> colors,
                                              List<KichThuoc> sizes) {
        if ("mauSac".equalsIgnoreCase(code)) {
            MauSac selected = mauSacRepository.findById(lookupId).orElse(null);
            if (selected == null) return false;
            String normalizedName = ThuocTinhBienTheGiaTriNormalizer.chuanHoa(selected.getTenMau());
            Set<Long> matches = colors.stream().filter(color -> !Boolean.FALSE.equals(color.getKichHoat()))
                    .filter(color -> normalizedName.equals(
                            ThuocTinhBienTheGiaTriNormalizer.chuanHoa(color.getTenMau()))
                            || (laMaHexHopLe(selected.getMaMau())
                            && selected.getMaMau().equalsIgnoreCase(color.getMaMau())))
                    .map(MauSac::getId).filter(Objects::nonNull).collect(Collectors.toSet());
            return matches.size() == 1 && matches.contains(lookupId);
        }

        KichThuoc selected = kichThuocRepository.findById(lookupId).orElse(null);
        if (selected == null) return false;
        String normalizedValue = ThuocTinhBienTheGiaTriNormalizer.chuanHoa(selected.getTenKichThuoc());
        Set<Long> matches = sizes.stream().filter(size -> !Boolean.FALSE.equals(size.getKichHoat()))
                .filter(size -> normalizedValue.equals(
                        ThuocTinhBienTheGiaTriNormalizer.chuanHoa(size.getMaKichThuoc()))
                        || normalizedValue.equals(
                        ThuocTinhBienTheGiaTriNormalizer.chuanHoa(size.getTenKichThuoc())))
                .map(KichThuoc::getId).filter(Objects::nonNull).collect(Collectors.toSet());
        return matches.size() == 1 && matches.contains(lookupId);
    }

    private static void putIdentitySelection(Map<Long, Long> selections, Long attributeId, Long valueId) {
        if (attributeId == null || valueId == null) {
            throw new IllegalArgumentException("Every selected SKU attribute needs a linked catalog value.");
        }
        Long previous = selections.putIfAbsent(attributeId, valueId);
        if (previous != null && !Objects.equals(previous, valueId)) {
            throw new IllegalArgumentException("A SKU can have only one value per attribute.");
        }
    }

    private String sinhMaSku(String identityKey, SanPham product, Long idBoQua) {
        String productCode = product.getMaSanPham();
        if (productCode == null || productCode.isBlank()) productCode = "SP" + product.getId();
        return SkuIdentity.generatedSku(productCode, identityKey, candidate ->
                bienTheRepository.findByMaSkuIgnoreCase(candidate)
                        .map(existing -> Objects.equals(existing.getId(), idBoQua)
                                || Objects.equals(existing.getSkuIdentityKey(), identityKey))
                        .orElse(true));
    }

    private ThuocTinhBienTheGiaTri layHoacTaoGiaTriCatalog(
            ThuocTinhBienThe definition, String displayValue, String maMauHex) {
        String canonical = ThuocTinhBienTheGiaTriNormalizer.chuanHoa(displayValue);
        if (definition.getId() == null || displayValue == null
                || canonical.isBlank() || displayValue.length() > 120) {
            throw new IllegalArgumentException("Legacy SKU attribute value must be 1 to 120 characters.");
        }

        jdbcTemplate.update("""
                IF NOT EXISTS (
                    SELECT 1
                    FROM dbo.thuoc_tinh_bien_the_gia_tri WITH (UPDLOCK, HOLDLOCK)
                    WHERE thuoc_tinh_bien_the_id = ? AND gia_tri_chuan = ?
                )
                BEGIN
                    INSERT INTO dbo.thuoc_tinh_bien_the_gia_tri
                        (thuoc_tinh_bien_the_id, gia_tri, gia_tri_chuan, ma_mau_hex, thu_tu, kich_hoat)
                    VALUES (?, ?, ?, ?, 0, 1)
                END
                """,
                definition.getId(), canonical, definition.getId(), displayValue, canonical, maMauHex);

        List<Long> matchingIds = jdbcTemplate.queryForList(
                """
                SELECT id
                FROM dbo.thuoc_tinh_bien_the_gia_tri
                WHERE thuoc_tinh_bien_the_id = ? AND gia_tri_chuan = ?
                """,
                Long.class,
                definition.getId(), canonical);
        if (matchingIds.size() != 1) {
            throw new IllegalStateException("Legacy SKU attribute value does not resolve to one catalog option.");
        }
        return entityManager.getReference(ThuocTinhBienTheGiaTri.class, matchingIds.get(0));
    }

    private static boolean laThuocTinhLegacy(String maThuocTinh) {
        return "mauSac".equalsIgnoreCase(maThuocTinh) || "kichThuoc".equalsIgnoreCase(maThuocTinh);
    }

    private static boolean laMaHexHopLe(String value) {
        return value != null && value.trim().matches(
                "^#(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{4}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$");
    }

    private void chuanHoaVaValidateCoBan(BienTheSanPham bt) {
        if (bt == null) {
            throw new IllegalArgumentException("Dữ liệu biến thể sản phẩm không được để trống!");
        }

        validateLegacyFields(bt);

        String sku = bt.getMaSku() != null ? bt.getMaSku().trim().toUpperCase() : "";
        if (sku.isEmpty()) {
            throw new IllegalArgumentException("Mã SKU không được để trống!");
        }
        if (sku.length() < 3 || sku.length() > 100) {
            throw new IllegalArgumentException("Mã SKU phải từ 3 đến 100 ký tự!");
        }
        if (!sku.matches("^[A-Z0-9_-]+$")) {
            throw new IllegalArgumentException("Mã SKU chỉ gồm chữ cái không dấu, chữ số, dấu gạch ngang (-) hoặc gạch dưới (_)!");
        }
        bt.setMaSku(sku);

        String barcode = bt.getMaVachBarcode() != null ? bt.getMaVachBarcode().trim().toUpperCase() : "";
        if (barcode.isEmpty()) {
            // Tự động sinh mã Barcode duy nhất dựa theo SKU để tránh lỗi UNIQUE NULL trên SQL Server
            barcode = sinhMaVachBarcodeTuDong(sku);
        } else {
            if (barcode.length() > 100) {
                throw new IllegalArgumentException("Mã vạch Barcode không được vượt quá 100 ký tự!");
            }
            if (!barcode.matches("^[A-Z0-9_-]+$")) {
                throw new IllegalArgumentException("Mã vạch Barcode chỉ gồm chữ cái, chữ số, dấu gạch ngang (-) hoặc gạch dưới (_)!");
            }
        }
        bt.setMaVachBarcode(barcode);

        if (bt.getSoLuong() == null) {
            throw new IllegalArgumentException("Số lượng tồn kho không được để trống!");
        }
        if (bt.getSoLuong() < 0 || bt.getSoLuong() > 999999) {
            throw new IllegalArgumentException("Số lượng tồn kho phải từ 0 đến 999.999!");
        }

        if (bt.getGiaBan() == null) {
            throw new IllegalArgumentException("Giá bán không được để trống!");
        }
        if (bt.getGiaBan().compareTo(BigDecimal.ZERO) < 0 || bt.getGiaBan().compareTo(new BigDecimal("999999999")) > 0) {
            throw new IllegalArgumentException("Giá bán phải từ 0 đến 999.999.999 VNĐ!");
        }

        if (bt.getGiaGoc() == null) {
            bt.setGiaGoc(BigDecimal.ZERO);
        } else if (bt.getGiaGoc().compareTo(BigDecimal.ZERO) < 0 || bt.getGiaGoc().compareTo(new BigDecimal("999999999")) > 0) {
            throw new IllegalArgumentException("Giá gốc phải từ 0 đến 999.999.999 VNĐ!");
        }

        if (bt.getKichHoat() == null) {
            bt.setKichHoat(true);
        }
    }

    private List<MultipartFile> locVaValidateDanhSachFileAnh(MultipartFile[] filesAnh) {
        List<MultipartFile> hopLe = new ArrayList<>();
        if (filesAnh == null || filesAnh.length == 0) {
            return hopLe;
        }

        for (MultipartFile file : filesAnh) {
            if (file == null || file.isEmpty()) {
                continue;
            }
            if (file.getSize() > DUNG_LUONG_ANH_TOI_DA) {
                throw new IllegalArgumentException("Kích thước mỗi file ảnh không được vượt quá 5MB!");
            }
            String tenGoc = file.getOriginalFilename();
            if (tenGoc == null || tenGoc.isBlank() || !tenGoc.contains(".")) {
                throw new IllegalArgumentException("Tên file ảnh tải lên không hợp lệ!");
            }
            String duoiFile = tenGoc.substring(tenGoc.lastIndexOf('.')).toLowerCase();
            if (!DUOI_ANH_HOP_LE.contains(duoiFile)) {
                throw new IllegalArgumentException(
                        "File [" + tenGoc + "] không hợp lệ! Chỉ chấp nhận định dạng hình ảnh (JPG, PNG, WEBP, GIF, SVG)!"
                );
            }
            String contentType = file.getContentType();
            if (contentType != null && !contentType.isBlank() && !contentType.toLowerCase().startsWith("image/")) {
                throw new IllegalArgumentException(
                        "Nội dung file [" + tenGoc + "] không phải là hình ảnh hợp lệ!"
                );
            }
            hopLe.add(file);
        }
        return hopLe;
    }

    private int luuDanhSachHinhAnhSauValidate(Long maSanPhamId,
                                              Long maBienTheId,
                                              List<MultipartFile> danhSachFileHopLe,
                                              String duongDanAnhUrl) {
        List<HinhAnh> hienCo = hinhAnhRepository.findByMaBienTheIdOrderByLaAnhDaiDienDescThuTuAscIdAsc(maBienTheId);
        boolean daCoAnhDaiDien = hienCo.stream().anyMatch(ha -> Boolean.TRUE.equals(ha.getLaAnhDaiDien()));
        int thuTuTiepTheo = hienCo.size() + 1;
        int soAnhDaLuu = 0;

        // 1. Lưu các file ảnh upload từ máy tính
        if (danhSachFileHopLe != null && !danhSachFileHopLe.isEmpty()) {
            try {
                Path thuMucUpload = Paths.get("uploads");
                if (!Files.exists(thuMucUpload)) {
                    Files.createDirectories(thuMucUpload);
                }

                for (MultipartFile file : danhSachFileHopLe) {
                    String tenGoc = Objects.requireNonNull(file.getOriginalFilename());
                    String duoiFile = tenGoc.substring(tenGoc.lastIndexOf('.')).toLowerCase();
                    String tenFileAnToan = "sku_" + System.currentTimeMillis() + "_" +
                            UUID.randomUUID().toString().substring(0, 6) + duoiFile;

                    Files.copy(file.getInputStream(), thuMucUpload.resolve(tenFileAnToan), StandardCopyOption.REPLACE_EXISTING);

                    boolean datLamDaiDien = !daCoAnhDaiDien;
                    if (datLamDaiDien) {
                        daCoAnhDaiDien = true;
                    }

                    HinhAnh hinhAnh = HinhAnh.builder()
                            .maSanPhamId(maSanPhamId)
                            .maBienTheId(maBienTheId)
                            .duongDanAnh("/uploads/" + tenFileAnToan)
                            .laAnhDaiDien(datLamDaiDien)
                            .thuTu(thuTuTiepTheo++)
                            .build();
                    hinhAnhRepository.save(hinhAnh);
                    soAnhDaLuu++;
                }
            } catch (IOException e) {
                throw new IllegalStateException("Lỗi khi lưu file hình ảnh biến thể lên máy chủ: " + e.getMessage());
            }
        }

        // 2. Lưu thêm đường dẫn ảnh URL (hỗ trợ nhập 1 hoặc nhiều URL phân cách bằng dấu phẩy / xuống dòng)
        if (duongDanAnhUrl != null && !duongDanAnhUrl.isBlank()) {
            String[] urls = duongDanAnhUrl.split("[,\\r\\n]+");
            for (String rawUrl : urls) {
                String cleanUrl = rawUrl.trim();
                if (!cleanUrl.isEmpty()) {
                    boolean datLamDaiDien = !daCoAnhDaiDien;
                    if (datLamDaiDien) {
                        daCoAnhDaiDien = true;
                    }
                    HinhAnh hinhAnh = HinhAnh.builder()
                            .maSanPhamId(maSanPhamId)
                            .maBienTheId(maBienTheId)
                            .duongDanAnh(cleanUrl)
                            .laAnhDaiDien(datLamDaiDien)
                            .thuTu(thuTuTiepTheo++)
                            .build();
                    hinhAnhRepository.save(hinhAnh);
                    soAnhDaLuu++;
                }
            }
        }

        return soAnhDaLuu;
    }

    private long demBanGhiThamChieu(String tenBang, String tenCot, Long bienTheId) {
        try {
            Long count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM [" + tenBang + "] WHERE [" + tenCot + "] = ?",
                    Long.class,
                    bienTheId
            );
            return count != null ? count : 0L;
        } catch (Exception ignored) {
            return 0L;
        }
    }

    /** Generates a compact SKU from the same canonical identity used by create and duplicate checks. */
    @Transactional
    public String sinhMaSkuTheoThuocTinh(Long maSanPhamId,
                                         Long maMauSacId,
                                         Long maKichThuocId,
                                         Map<String, Long> selectedOptionIds) {
        if (maSanPhamId == null || maMauSacId == null || maKichThuocId == null) {
            throw new IllegalArgumentException("Vui lòng chọn sản phẩm, màu sắc và kích thước để sinh mã SKU.");
        }
        BienTheSanPham candidate = BienTheSanPham.builder()
                .maSanPhamId(maSanPhamId)
                .maMauSacId(maMauSacId)
                .maKichThuocId(maKichThuocId)
                .giaTriThuocTinhOptionIds(selectedOptionIds == null ? new LinkedHashMap<>() : selectedOptionIds)
                .build();
        CatalogContext catalog = taoCatalogContext(List.of(candidate.getGiaTriThuocTinhOptionIds()));
        validateSkuOptionSelections(candidate, catalog, List.of());
        ganMaLegacyLookup(candidate, catalog);
        String identityKey = taoSkuIdentityKey(candidate, catalog, List.of());
        SanPham product = sanPhamRepository.findById(maSanPhamId)
                .orElseThrow(() -> new IllegalArgumentException("Sản phẩm gốc được chọn không tồn tại trên hệ thống!"));
        return sinhMaSku(identityKey, product, null);
    }

    /** Kept for callers that still submit only the legacy color and size IDs. */
    public String sinhMaSkuTuDong(Long maSanPhamId, Long maMauSacId, Long maKichThuocId) {
        return sinhMaSkuTheoThuocTinh(maSanPhamId, maMauSacId, maKichThuocId, Map.of());
    }

    /**
     * Tự động sinh mã vạch Barcode chuẩn duy nhất từ SKU.
     */
    public String sinhMaVachBarcodeTuDong(String sku) {
        if (sku == null || sku.isBlank()) {
            sku = "SKU" + System.currentTimeMillis();
        }
        String baseBarcode = "BC-" + sku.trim().toUpperCase();
        String candidateBarcode = baseBarcode;
        int count = 1;
        while (bienTheRepository.existsByMaVachBarcodeIgnoreCase(candidateBarcode)) {
            candidateBarcode = baseBarcode + "_" + count;
            count++;
        }
        return candidateBarcode;
    }

    /**
     * Bỏ dấu tiếng Việt và loại bỏ ký tự đặc biệt để tạo SKU/Barcode an toàn.
     */
    public String boDauTiengVietVaKyTuDacBiet(String text) {
        if (text == null) return "";
        return java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .replace("đ", "D").replace("Đ", "D")
                .toUpperCase()
                .replaceAll("[^A-Z0-9]", "");
    }

    /**
     * Thêm nhanh nhiều biến thể SKU cùng một lúc - SIMPLAIN Matrix (Ma trận phân loại hàng).
     * Hỗ trợ tự sinh SKU, Barcode, cập nhật tồn kho nếu đã tồn tại và lưu hàng loạt an toàn trong 1 Transaction.
     */
    @Transactional
    public List<BienTheSanPham> themHangLoat(ThemNhanhBienTheRequest request) {
        if (request == null || request.getDanhSachBienThe() == null || request.getDanhSachBienThe().isEmpty()) {
            throw new IllegalArgumentException("Danh sách biến thể phân loại không được để trống!");
        }

        CatalogContext catalog = taoCatalogContext(request.getDanhSachBienThe().stream()
                .map(BienTheHangLoatItemRequest::getGiaTriThuocTinhOptionIds)
                .toList());
        List<BienTheSanPham> ketQua = new ArrayList<>();
        Set<String> identityKeysInRequest = new HashSet<>();
        Set<Long> sanPhamIdsCanDongBo = new LinkedHashSet<>();

        for (BienTheHangLoatItemRequest item : request.getDanhSachBienThe()) {
            if (item == null || item.getMaMauSacId() == null || item.getMaKichThuocId() == null) {
                throw new IllegalArgumentException("Màu sắc và kích thước không được để trống cho từng biến thể.");
            }

            Long targetSpId = item.getMaSanPhamId() != null ? item.getMaSanPhamId() : request.getMaSanPhamId();
            if (targetSpId == null) {
                throw new IllegalArgumentException("Vui lòng chọn sản phẩm gốc cho từng biến thể!");
            }
            sanPhamIdsCanDongBo.add(targetSpId);

            SanPham sp = sanPhamRepository.findById(targetSpId)
                    .orElseThrow(() -> new IllegalArgumentException("Sản phẩm gốc không tồn tại trên hệ thống (ID: " + targetSpId + ")!"));

            BienTheSanPham identityCandidate = BienTheSanPham.builder()
                    .maSanPhamId(targetSpId)
                    .maMauSacId(item.getMaMauSacId())
                    .maKichThuocId(item.getMaKichThuocId())
                    .giaTriThuocTinhOptionIds(item.getGiaTriThuocTinhOptionIds())
                    .build();
            validateSkuOptionSelections(identityCandidate, catalog, List.of());
            ganMaLegacyLookup(identityCandidate, catalog);
            String identityKey = taoSkuIdentityKey(identityCandidate, catalog, List.of());
            if (!identityKeysInRequest.add(identityKey)) {
                throw new IllegalArgumentException("Một biến thể có cùng bộ thuộc tính đã được thêm nhiều lần trong danh sách.");
            }

            Optional<BienTheSanPham> btOpt = bienTheRepository.findBySkuIdentityKey(identityKey);

            if (btOpt.isPresent()) {
                // Keep the existing bulk upsert behavior, but only for the exact catalog identity.
                BienTheSanPham btCu = btOpt.get();
                List<BienTheSanPhamThuocTinh> existingRows =
                        bienTheThuocTinhRepository.findByBienThe_Id(btCu.getId());
                validateSkuOptionSelections(identityCandidate, catalog, existingRows);
                BigDecimal giaBanCu = btCu.getGiaBan();
                if (item.getGiaBan() != null && item.getGiaBan().compareTo(BigDecimal.ZERO) >= 0) {
                    btCu.setGiaBan(item.getGiaBan());
                }
                if (item.getGiaGoc() != null && item.getGiaGoc().compareTo(BigDecimal.ZERO) >= 0) {
                    btCu.setGiaGoc(item.getGiaGoc());
                }
                if (item.getSoLuong() != null && item.getSoLuong() >= 0) {
                    btCu.setSoLuong((btCu.getSoLuong() != null ? btCu.getSoLuong() : 0) + item.getSoLuong());
                }
                if (btCu.getSoLuong() == null || btCu.getSoLuong() == 0) {
                    btCu.setKichHoat(false);
                } else if (item.getKichHoat() != null) {
                    btCu.setKichHoat(item.getKichHoat());
                }
                btCu.setMaSanPhamId(targetSpId);
                btCu.setMaMauSacId(identityCandidate.getMaMauSacId());
                btCu.setMaKichThuocId(identityCandidate.getMaKichThuocId());
                btCu.setSkuIdentityKey(identityKey);
                btCu.setGiaTriThuocTinhOptionIds(identityCandidate.getGiaTriThuocTinhOptionIds());
                btCu.setXoaGiaTriThuocTinh(new LinkedHashSet<>());
                BienTheSanPham updated = bienTheRepository.save(btCu);
                lichSuBaoGiaService.ghiGiaBanNeuThayDoi(updated, giaBanCu);
                capNhatGiaTriThuocTinh(updated, catalog);
                ketQua.add(updated);
            } else {
                String sku = item.getMaSku();
                if (sku == null || sku.isBlank()) {
                    sku = sinhMaSku(identityKey, sp, null);
                } else {
                    sku = sku.trim().toUpperCase();
                    if (bienTheRepository.existsByMaSkuIgnoreCase(sku)) {
                        sku = sinhMaSku(identityKey, sp, null);
                    }
                }
                if (sku.length() < 3 || sku.length() > 100 || !sku.matches("^[A-Z0-9_-]+$")) {
                    throw new IllegalArgumentException("Mã SKU phải từ 3 đến 100 ký tự và chỉ gồm chữ cái không dấu, chữ số, dấu gạch ngang hoặc gạch dưới.");
                }

                String barcode = item.getMaVachBarcode();
                if (barcode == null || barcode.isBlank()) {
                    barcode = sinhMaVachBarcodeTuDong(sku);
                } else {
                    barcode = barcode.trim().toUpperCase();
                    if (bienTheRepository.existsByMaVachBarcodeIgnoreCase(barcode)) {
                        barcode = sinhMaVachBarcodeTuDong(sku);
                    }
                }

                BigDecimal giaBan = item.getGiaBan() != null ? item.getGiaBan() : (sp.getGiaCoBan() != null ? sp.getGiaCoBan() : BigDecimal.ZERO);
                BigDecimal giaGoc = item.getGiaGoc() != null ? item.getGiaGoc() : giaBan;
                Integer soLuong = item.getSoLuong() != null ? item.getSoLuong() : 0;

                BienTheSanPham btMoi = BienTheSanPham.builder()
                        .maSanPhamId(targetSpId)
                        .maMauSacId(item.getMaMauSacId())
                        .maKichThuocId(item.getMaKichThuocId())
                        .maSku(sku)
                        .skuIdentityKey(identityKey)
                        .maVachBarcode(barcode)
                        .giaBan(giaBan)
                        .giaGoc(giaGoc)
                        .soLuong(soLuong)
                        .kichHoat(soLuong > 0 ? (item.getKichHoat() != null ? item.getKichHoat() : true) : false)
                        .giaTriThuocTinhOptionIds(identityCandidate.getGiaTriThuocTinhOptionIds())
                        .build();

                BienTheSanPham saved = bienTheRepository.saveAndFlush(btMoi);
                lichSuBaoGiaService.ghiGiaBanBanDau(saved);
                capNhatGiaTriThuocTinh(saved, catalog);
                ketQua.add(saved);
            }
        }

        sanPhamIdsCanDongBo.forEach(this::dongBoGiaCoBanSanPham);
        return ketQua;
    }
}
