package vn.fpoly.simplain.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.fpoly.simplain.entity.DanhMuc;
import vn.fpoly.simplain.repository.DanhMucRepository;

import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Dịch vụ xử lý nghiệp vụ và Validate chuyên nghiệp cho Quản lý Danh mục sản phẩm (US06).
 *
 * <p>Đáp ứng tiêu chí US06:
 * 1. CRUD danh_muc đầy đủ (Thêm, Sửa, Xóa, Đổi trạng thái, Tìm kiếm & Phân trang).
 * 2. Hỗ trợ phân cấp Danh mục Cha / Con (Validate chống tự nhận chính mình làm cha & chống vòng lặp cha-con).
 * 3. Bảo vệ toàn vẹn dữ liệu khi xóa: Không cho xóa danh mục đang có danh mục con hoặc đang có sản phẩm.
 */
@Service
public class DanhMucService {

    public static final int CAP_DO_TOI_DA = 3;

    private final DanhMucRepository danhMucRepository;
    private final JdbcTemplate jdbcTemplate;

    @Autowired
    public DanhMucService(DanhMucRepository danhMucRepository, JdbcTemplate jdbcTemplate) {
        this.danhMucRepository = danhMucRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * Lấy danh sách danh mục có phân trang, tìm kiếm theo từ khóa, lọc theo danh mục cha và trạng thái.
     */
    @Transactional(readOnly = true)
    public Page<DanhMuc> layDanhSachPhanTrang(String tuKhoa, Long maDanhMucCha, Boolean kichHoat, Pageable pageable) {
        return layDanhSachPhanTrang(tuKhoa, maDanhMucCha, kichHoat, null, pageable);
    }

    @Transactional(readOnly = true)
    public Page<DanhMuc> layDanhSachPhanTrang(String tuKhoa, Long maDanhMucCha, Boolean kichHoat,
                                               Integer capDo, Pageable pageable) {
        String tuKhoaChuan = (tuKhoa != null && !tuKhoa.isBlank()) ? tuKhoa.trim() : null;
        Page<DanhMuc> pageData;
        List<DanhMuc> tatCa;
        Map<Long, DanhMuc> mapTatCa;
        if (capDo == null) {
            pageData = danhMucRepository.timKiemPhanTrang(tuKhoaChuan, maDanhMucCha, kichHoat, pageable);
            tatCa = danhMucRepository.findAll();
            mapTatCa = indexDanhMuc(tatCa);
        } else {
            tatCa = danhMucRepository.findAll(pageable.getSort());
            mapTatCa = indexDanhMuc(tatCa);
            String tuKhoaLower = tuKhoaChuan == null ? null : tuKhoaChuan.toLowerCase(Locale.ROOT);
            List<DanhMuc> ketQua = tatCa.stream()
                    .filter(dm -> tuKhoaLower == null
                            || (dm.getTenDanhMuc() != null && dm.getTenDanhMuc().toLowerCase(Locale.ROOT).contains(tuKhoaLower))
                            || (dm.getDuongDanSlug() != null && dm.getDuongDanSlug().toLowerCase(Locale.ROOT).contains(tuKhoaLower)))
                    .filter(dm -> maDanhMucCha == null || Objects.equals(dm.getMaDanhMucCha(), maDanhMucCha))
                    .filter(dm -> kichHoat == null || Objects.equals(dm.getKichHoat(), kichHoat))
                    .filter(dm -> dm.getCapDo() == capDo)
                    .toList();
            int start = (int) Math.min(pageable.getOffset(), ketQua.size());
            int end = Math.min(start + pageable.getPageSize(), ketQua.size());
            pageData = new PageImpl<>(ketQua.subList(start, end), pageable, ketQua.size());
        }
        Map<Long, Long> soSanPhamMap = demSoSanPhamTheoDanhMuc();

        pageData.getContent().forEach(dm -> {
            if (dm.getMaDanhMucCha() != null) {
                DanhMuc cha = mapTatCa.get(dm.getMaDanhMucCha());
                dm.setTenDanhMucCha(cha == null ? "Danh mục #" + dm.getMaDanhMucCha() : cha.getTenDanhMuc());
            } else {
                dm.setTenDanhMucCha(null);
            }
            dm.setCapDo(Optional.ofNullable(mapTatCa.get(dm.getId())).map(DanhMuc::getCapDo).orElse(0));
            dm.setDuongDanPhanCap(Optional.ofNullable(mapTatCa.get(dm.getId()))
                    .map(DanhMuc::getDuongDanPhanCap).orElse(dm.getTenDanhMuc()));
            dm.setDuongDanSlugPhanCap(Optional.ofNullable(mapTatCa.get(dm.getId()))
                    .map(DanhMuc::getDuongDanSlugPhanCap).orElseGet(() -> layNhanSlug(dm)));
            dm.setSoDanhMucCon(danhMucRepository.countByMaDanhMucCha(dm.getId()));
            dm.setSoSanPham(soSanPhamMap.getOrDefault(dm.getId(), 0L));
        });

        return pageData;
    }

    private Map<Long, DanhMuc> indexDanhMuc(List<DanhMuc> tatCa) {
        Map<Long, DanhMuc> mapTatCa = tatCa.stream()
                .filter(dm -> dm.getId() != null)
                .collect(Collectors.toMap(DanhMuc::getId, dm -> dm, (a, b) -> a));
        ganThongTinPhanCap(tatCa, mapTatCa);
        return mapTatCa;
    }

    /**
     * Lấy toàn bộ cây phân cấp Danh mục Cha - Con (Hierarchy Tree).
     * Phục vụ hiển thị trực quan dạng cây thư mục, gom nhóm danh mục con dưới danh mục cha.
     */
    @Transactional(readOnly = true)
    public List<DanhMuc> layCayDanhMuc(String tuKhoa, Boolean kichHoat) {
        List<DanhMuc> tatCa = danhMucRepository.findAll(Sort.by("thuTuHienThi").ascending().and(Sort.by("id").descending()));
        Map<Long, Long> soSanPhamMap = demSoSanPhamTheoDanhMuc();
        Map<Long, DanhMuc> mapTatCa = tatCa.stream().collect(Collectors.toMap(DanhMuc::getId, dm -> dm, (a, b) -> a));
        tatCa.forEach(dm -> {
            dm.setSoSanPham(soSanPhamMap.getOrDefault(dm.getId(), 0L));
        });
        ganThongTinPhanCap(tatCa, mapTatCa);
        Map<Long, List<DanhMuc>> conTheoChaMap = lapDanhSachCon(tatCa);
        Set<Long> daHienThi = new HashSet<>();

        String kw = (tuKhoa != null && !tuKhoa.isBlank()) ? tuKhoa.trim().toLowerCase() : null;
        List<DanhMuc> ketQua = new ArrayList<>();
        for (DanhMuc dm : tatCa) {
            if (dm.getMaDanhMucCha() == null || !mapTatCa.containsKey(dm.getMaDanhMucCha())) {
                if (daHienThi.add(dm.getId())) {
                    dm.setCapDo(1);
                    dm.setDuongDanPhanCap(dm.getTenDanhMuc());
                    dm.setDuongDanSlugPhanCap(layNhanSlug(dm));
                    ganCayDanhMuc(dm, 1, conTheoChaMap, daHienThi, new HashSet<>(Set.of(dm.getId())));
                    ketQua.add(dm);
                }
            }
        }

        List<DanhMuc> chuaGom = new ArrayList<>();
        for (DanhMuc dm : tatCa) {
            if (dm.getId() != null && !daHienThi.contains(dm.getId())) {
                daHienThi.add(dm.getId());
                dm.setCapDo(1);
                dm.setDuongDanPhanCap(dm.getTenDanhMuc());
                dm.setDuongDanSlugPhanCap(layNhanSlug(dm));
                ganCayDanhMuc(dm, 1, conTheoChaMap, daHienThi, new HashSet<>(Set.of(dm.getId())));
                chuaGom.add(dm);
            }
        }
        if (!chuaGom.isEmpty()) {
            DanhMuc nhomMoCoi = DanhMuc.builder()
                    .id(-1L)
                    .tenDanhMuc("Danh mục chưa phân nhóm cha (dữ liệu cần kiểm tra)")
                    .duongDanSlug("chua-phan-nhom")
                    .danhMucConList(chuaGom)
                    .soDanhMucCon(chuaGom.size())
                    .kichHoat(true)
                    .thuTuHienThi(9999)
                    .capDo(0)
                    .build();
            ketQua.add(nhomMoCoi);
        }

        return locCayDanhMuc(ketQua, kw, kichHoat, false);
    }

    /**
     * Thống kê số lượng theo từng cấp bậc phân cấp phục vụ hiển thị KPI Cards.
     */
    @Transactional(readOnly = true)
    public Map<String, Long> demThongKePhanCap() {
        List<DanhMuc> tatCa = danhMucRepository.findAll();
        Map<String, Long> stats = new HashMap<>();
        long tongSo = tatCa.size();
        long soGoc = tatCa.stream().filter(dm -> dm.getMaDanhMucCha() == null).count();
        long soCon = tatCa.stream().filter(dm -> dm.getMaDanhMucCha() != null).count();
        long soDangHoatDong = tatCa.stream().filter(dm -> Boolean.TRUE.equals(dm.getKichHoat())).count();
        Map<Long, DanhMuc> mapTatCa = tatCa.stream().filter(dm -> dm.getId() != null)
                .collect(Collectors.toMap(DanhMuc::getId, dm -> dm, (a, b) -> a));
        long soChau = tatCa.stream().filter(dm -> capDoAnToan(dm, mapTatCa) == 3).count();

        stats.put("tongSo", tongSo);
        stats.put("soGoc", soGoc);
        stats.put("soCon", soCon);
        stats.put("soChau", soChau);
        stats.put("soDangHoatDong", soDangHoatDong);
        return stats;
    }

    /**
     * Lấy danh sách các danh mục gốc (Cấp 1).
     */
    @Transactional(readOnly = true)
    public List<DanhMuc> layDanhSachDanhMucGoc() {
        return danhMucRepository.findByMaDanhMucChaIsNullOrderByThuTuHienThiAsc();
    }

    /**
     * Đếm số sản phẩm gán cho từng danh mục qua 1 truy vấn tổng hợp.
     */
    public Map<Long, Long> demSoSanPhamTheoDanhMuc() {
        Map<Long, Long> map = new HashMap<>();
        try {
            jdbcTemplate.query(
                    "SELECT [ma_danh_muc_id], COUNT(*) AS cnt FROM [san_pham] WHERE [ma_danh_muc_id] IS NOT NULL GROUP BY [ma_danh_muc_id]",
                    rs -> {
                        map.put(rs.getLong("ma_danh_muc_id"), rs.getLong("cnt"));
                    }
            );
        } catch (Exception ignored) {
        }
        return map;
    }

    /**
     * Lấy tất cả danh mục để hiển thị trong dropdown chọn Danh mục cha.
     */
    @Transactional(readOnly = true)
    public List<DanhMuc> layTatCa() {
        List<DanhMuc> tatCa = danhMucRepository.findAll(Sort.by("thuTuHienThi").ascending().and(Sort.by("id").descending()));
        Map<Long, DanhMuc> mapTatCa = tatCa.stream().filter(dm -> dm.getId() != null)
                .collect(Collectors.toMap(DanhMuc::getId, dm -> dm, (a, b) -> a));
        ganThongTinPhanCap(tatCa, mapTatCa);
        Map<Long, List<DanhMuc>> conTheoChaMap = lapDanhSachCon(tatCa);
        tatCa.forEach(dm -> dm.setSoDanhMucCon(conTheoChaMap.getOrDefault(dm.getId(), List.of()).size()));

        List<DanhMuc> theoCay = new ArrayList<>(tatCa.size());
        Set<Long> daDuyet = new HashSet<>();
        for (DanhMuc dm : tatCa) {
            if (dm.getMaDanhMucCha() == null || !mapTatCa.containsKey(dm.getMaDanhMucCha())) {
                themDanhMucTheoCay(dm, conTheoChaMap, daDuyet, theoCay);
            }
        }
        for (DanhMuc dm : tatCa) {
            if (dm.getId() == null || !daDuyet.contains(dm.getId())) {
                themDanhMucTheoCay(dm, conTheoChaMap, daDuyet, theoCay);
            }
        }
        return theoCay;
    }

    private void themDanhMucTheoCay(DanhMuc dm,
                                    Map<Long, List<DanhMuc>> conTheoChaMap,
                                    Set<Long> daDuyet,
                                    List<DanhMuc> ketQua) {
        if (dm == null) {
            return;
        }
        if (dm.getId() != null && !daDuyet.add(dm.getId())) {
            return;
        }
        ketQua.add(dm);
        if (dm.getId() == null) {
            return;
        }
        for (DanhMuc con : conTheoChaMap.getOrDefault(dm.getId(), List.of())) {
            themDanhMucTheoCay(con, conTheoChaMap, daDuyet, ketQua);
        }
    }

    @Transactional(readOnly = true)
    public List<DanhMuc> layDanhSachHienThiStorefront() {
        List<DanhMuc> tatCa = layTatCa();
        Map<Long, DanhMuc> mapTatCa = tatCa.stream().filter(dm -> dm.getId() != null)
                .collect(Collectors.toMap(DanhMuc::getId, dm -> dm, (a, b) -> a));
        return tatCa.stream().filter(dm -> laHienThiStorefront(dm, mapTatCa)).toList();
    }

    @Transactional(readOnly = true)
    public boolean coDanhMucTamNgungCoHauDue() {
        List<DanhMuc> tatCa = danhMucRepository.findAll();
        Set<Long> danhMucCoCon = tatCa.stream()
                .map(DanhMuc::getMaDanhMucCha)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        return tatCa.stream().anyMatch(dm ->
                !Boolean.TRUE.equals(dm.getKichHoat()) && danhMucCoCon.contains(dm.getId()));
    }

    @Transactional(readOnly = true)
    public List<DanhMuc> layDanhSachChaCoTheThem() {
        return layTatCa().stream().filter(dm -> dm.getCapDo() > 0 && dm.getCapDo() < CAP_DO_TOI_DA).toList();
    }

    @Transactional(readOnly = true)
    public List<DanhMuc> layDanhSachChaHopLe(Long danhMucId) {
        List<DanhMuc> tatCa = layTatCa();
        Map<Long, DanhMuc> mapTatCa = tatCa.stream().filter(dm -> dm.getId() != null)
                .collect(Collectors.toMap(DanhMuc::getId, dm -> dm, (a, b) -> a));
        Set<Long> hauDue = layMaDanhMucHauDue(danhMucId, lapDanhSachCon(tatCa));
        int doSauSubtree = chieuCaoSubtree(danhMucId, lapDanhSachCon(tatCa), new HashSet<>());
        Long chaHienTai = mapTatCa.containsKey(danhMucId) ? mapTatCa.get(danhMucId).getMaDanhMucCha() : null;
        return tatCa.stream()
                .filter(dm -> dm.getId() != null && !dm.getId().equals(danhMucId) && !hauDue.contains(dm.getId()))
                .filter(dm -> Objects.equals(dm.getId(), chaHienTai)
                        || (dm.getCapDo() > 0 && dm.getCapDo() + doSauSubtree <= CAP_DO_TOI_DA))
                .toList();
    }

    /**
     * Lấy chi tiết một danh mục theo ID.
     */
    @Transactional(readOnly = true)
    public DanhMuc layTheoId(Long id) {
        if (id == null) {
            throw new IllegalArgumentException("ID danh mục không được để trống!");
        }
        List<DanhMuc> tatCa = danhMucRepository.findAll(Sort.by("thuTuHienThi").ascending().and(Sort.by("id").descending()));
        Map<Long, DanhMuc> mapTatCa = tatCa.stream().filter(dm -> dm.getId() != null)
                .collect(Collectors.toMap(DanhMuc::getId, dm -> dm, (a, b) -> a));
        DanhMuc dm = mapTatCa.get(id);
        if (dm == null) {
            throw new IllegalArgumentException("Không tìm thấy danh mục với ID: " + id);
        }
        ganThongTinPhanCap(tatCa, mapTatCa);
        Map<Long, List<DanhMuc>> conTheoCha = lapDanhSachCon(tatCa);
        Set<Long> daHienThi = new HashSet<>(Set.of(id));
        ganCayDanhMuc(dm, dm.getCapDo(), conTheoCha, daHienThi, new HashSet<>(Set.of(id)));
        dm.setSoDanhMucCon(conTheoCha.getOrDefault(id, Collections.emptyList()).size());
        dm.setSoSanPham(demSoSanPhamThuocDanhMuc(dm.getId()));
        return dm;
    }

    /**
     * Thêm mới danh mục sản phẩm (Hỗ trợ gán danh mục cha).
     */
    @Transactional
    public DanhMuc them(DanhMuc danhMuc) {
        chuanHoaVaValidateCoBan(danhMuc);

        // 1. Kiểm tra trùng tên danh mục
        if (danhMucRepository.existsByTenDanhMucIgnoreCase(danhMuc.getTenDanhMuc())) {
            throw new IllegalArgumentException("Tên danh mục [" + danhMuc.getTenDanhMuc() + "] đã tồn tại trên hệ thống!");
        }

        // 2. Kiểm tra trùng đường dẫn slug
        if (danhMucRepository.existsByDuongDanSlugIgnoreCase(danhMuc.getDuongDanSlug())) {
            throw new IllegalArgumentException("Đường dẫn slug [" + danhMuc.getDuongDanSlug() + "] đã được sử dụng!");
        }

        // 3. Validate độ sâu danh mục cha ở server, không phụ thuộc vào lựa chọn trên giao diện.
        if (danhMuc.getMaDanhMucCha() != null) {
            List<DanhMuc> tatCa = danhMucRepository.findAll();
            Map<Long, DanhMuc> mapTatCa = tatCa.stream().filter(dm -> dm.getId() != null)
                    .collect(Collectors.toMap(DanhMuc::getId, dm -> dm, (a, b) -> a));
            if (!mapTatCa.containsKey(danhMuc.getMaDanhMucCha())) {
                throw new IllegalArgumentException("Danh mục cha được chọn không tồn tại trên hệ thống!");
            }
            int doSauCha = tinhDoSau(danhMuc.getMaDanhMucCha(), mapTatCa, null);
            if (doSauCha + 1 > CAP_DO_TOI_DA) {
                throw new IllegalArgumentException("Không thể tạo danh mục vượt quá cấp 3 (tối đa Gốc → Con → Cháu).");
            }
        }

        return danhMucRepository.save(danhMuc);
    }

    /**
     * Cập nhật thông tin danh mục sản phẩm và kiểm tra chặt chẽ phân cấp Cha / Con.
     */
    @Transactional
    public DanhMuc sua(Long id, DanhMuc duLieuMoi) {
        DanhMuc hienTai = layTheoId(id);
        chuanHoaVaValidateCoBan(duLieuMoi);

        // 1. Kiểm tra trùng tên danh mục (loại trừ chính nó)
        if (danhMucRepository.existsByTenDanhMucIgnoreCaseAndIdNot(duLieuMoi.getTenDanhMuc(), id)) {
            throw new IllegalArgumentException("Tên danh mục [" + duLieuMoi.getTenDanhMuc() + "] đã tồn tại ở danh mục khác!");
        }

        // 2. Kiểm tra trùng đường dẫn slug (loại trừ chính nó)
        if (danhMucRepository.existsByDuongDanSlugIgnoreCaseAndIdNot(duLieuMoi.getDuongDanSlug(), id)) {
            throw new IllegalArgumentException("Đường dẫn slug [" + duLieuMoi.getDuongDanSlug() + "] đã được sử dụng ở danh mục khác!");
        }

        // 3. Validate quan hệ và độ sâu của toàn bộ nhánh sau khi di chuyển.
        Long maChaMoi = duLieuMoi.getMaDanhMucCha();
        List<DanhMuc> tatCa = danhMucRepository.findAll();
        Map<Long, DanhMuc> mapTatCa = tatCa.stream().filter(dm -> dm.getId() != null)
                .collect(Collectors.toMap(DanhMuc::getId, dm -> dm, (a, b) -> a));
        DanhMuc currentInTree = mapTatCa.get(id);
        if (currentInTree == null) {
            throw new IllegalArgumentException("Không tìm thấy danh mục cần cập nhật.");
        }
        if (maChaMoi != null) {
            if (!mapTatCa.containsKey(maChaMoi)) {
                throw new IllegalArgumentException("Danh mục cha được chọn không tồn tại trên hệ thống!");
            }
        }
        Map<Long, List<DanhMuc>> conTheoCha = lapDanhSachCon(tatCa);
        int doSauChaMoi = maChaMoi == null ? 0 : tinhDoSau(maChaMoi, mapTatCa, id);
        boolean dangDiChuyen = !Objects.equals(currentInTree.getMaDanhMucCha(), maChaMoi);
        if (dangDiChuyen) {
            int chieuCaoSubtree = chieuCaoSubtree(id, conTheoCha, new HashSet<>());
            if (doSauChaMoi + chieuCaoSubtree > CAP_DO_TOI_DA) {
                throw new IllegalArgumentException("Không thể di chuyển danh mục: nhánh con sẽ vượt quá cấp 3.");
            }
        }

        hienTai.setTenDanhMuc(duLieuMoi.getTenDanhMuc());
        hienTai.setDuongDanSlug(duLieuMoi.getDuongDanSlug());
        hienTai.setMaDanhMucCha(maChaMoi);
        hienTai.setThuTuHienThi(duLieuMoi.getThuTuHienThi());
        hienTai.setKichHoat(duLieuMoi.getKichHoat());

        return danhMucRepository.save(hienTai);
    }

    /**
     * Đổi nhanh trạng thái Kích hoạt / Đã ẩn của danh mục.
     */
    @Transactional
    public DanhMuc doiTrangThai(Long id) {
        DanhMuc dm = layTheoId(id);
        boolean trangThaiMoi = (dm.getKichHoat() == null || !dm.getKichHoat());
        dm.setKichHoat(trangThaiMoi);
        return danhMucRepository.save(dm);
    }

    /**
     * Xóa danh mục sản phẩm có kiểm tra ràng buộc danh mục con và sản phẩm.
     */
    @Transactional
    public void xoa(Long id) {
        DanhMuc dm = layTheoId(id);

        // 1. Chặn xóa nếu danh mục đang có danh mục con trực thuộc
        long soDanhMucCon = danhMucRepository.countByMaDanhMucCha(id);
        if (soDanhMucCon > 0) {
            throw new IllegalStateException(
                    "Không thể xóa danh mục [" + dm.getTenDanhMuc() + "] vì đang chứa " + soDanhMucCon + " danh mục con trực thuộc! Vui lòng xóa hoặc chuyển danh mục con trước."
            );
        }

        // 2. Chặn xóa nếu đang có sản phẩm thuộc danh mục này
        long soSanPham = demSoSanPhamThuocDanhMuc(id);
        if (soSanPham > 0) {
            throw new IllegalStateException(
                    "Không thể xóa danh mục [" + dm.getTenDanhMuc() + "] vì đang có " + soSanPham + " sản phẩm thuộc danh mục này!"
            );
        }

        try {
            danhMucRepository.delete(dm);
            danhMucRepository.flush();
        } catch (DataIntegrityViolationException e) {
            throw new IllegalStateException(
                    "Không thể xóa danh mục [" + dm.getTenDanhMuc() + "] do đang được tham chiếu bởi dữ liệu sản phẩm trên hệ thống!"
            );
        }
    }

    private void chuanHoaVaValidateCoBan(DanhMuc dm) {
        if (dm == null) {
            throw new IllegalArgumentException("Dữ liệu danh mục không được để trống!");
        }

        String ten = dm.getTenDanhMuc() != null ? dm.getTenDanhMuc().trim() : "";
        if (ten.isEmpty()) {
            throw new IllegalArgumentException("Tên danh mục không được để trống!");
        }
        if (ten.length() < 2 || ten.length() > 150) {
            throw new IllegalArgumentException("Tên danh mục phải từ 2 đến 150 ký tự!");
        }
        dm.setTenDanhMuc(ten);

        String slug = dm.getDuongDanSlug() != null ? dm.getDuongDanSlug().trim().toLowerCase() : "";
        if (slug.isEmpty()) {
            throw new IllegalArgumentException("Đường dẫn slug không được để trống!");
        }
        if (!slug.matches("^[a-z0-9]+(-[a-z0-9]+)*$")) {
            throw new IllegalArgumentException("Slug chỉ gồm chữ thường không dấu, chữ số và dấu gạch ngang (VD: ao-polo-nam)!");
        }
        dm.setDuongDanSlug(slug);

        if (dm.getThuTuHienThi() == null) {
            dm.setThuTuHienThi(0);
        } else if (dm.getThuTuHienThi() < 0 || dm.getThuTuHienThi() > 9999) {
            throw new IllegalArgumentException("Thứ tự hiển thị phải từ 0 đến 9999!");
        }

        if (dm.getKichHoat() == null) {
            dm.setKichHoat(true);
        }
    }

    private void ganThongTinPhanCap(List<DanhMuc> tatCa, Map<Long, DanhMuc> mapTatCa) {
        for (DanhMuc dm : tatCa) {
            Long chaId = dm.getMaDanhMucCha();
            dm.setTenDanhMucCha(chaId == null ? null
                    : Optional.ofNullable(mapTatCa.get(chaId)).map(DanhMuc::getTenDanhMuc).orElse("Danh mục #" + chaId));
            dm.setCapDo(capDoAnToan(dm, mapTatCa));
            dm.setDuongDanPhanCap(taoDuongDan(dm, mapTatCa, DanhMuc::getTenDanhMuc));
            dm.setDuongDanSlugPhanCap(taoDuongDan(dm, mapTatCa, this::layNhanSlug));
        }
    }

    private int capDoAnToan(DanhMuc dm, Map<Long, DanhMuc> mapTatCa) {
        try {
            return tinhDoSau(dm.getId(), mapTatCa, null);
        } catch (IllegalArgumentException e) {
            return 0;
        }
    }

    private boolean laHienThiStorefront(DanhMuc dm, Map<Long, DanhMuc> mapTatCa) {
        Set<Long> daDuyet = new HashSet<>();
        DanhMuc cursor = dm;
        while (cursor != null) {
            if (cursor.getId() == null || !daDuyet.add(cursor.getId())
                    || !Boolean.TRUE.equals(cursor.getKichHoat())) {
                return false;
            }
            Long chaId = cursor.getMaDanhMucCha();
            if (chaId == null) return true;
            cursor = mapTatCa.get(chaId);
        }
        return false;
    }

    private int tinhDoSau(Long id, Map<Long, DanhMuc> mapTatCa, Long idCanTranh) {
        Set<Long> daDuyet = new HashSet<>();
        int doSau = 0;
        DanhMuc cursor = mapTatCa.get(id);
        while (cursor != null) {
            if (Objects.equals(cursor.getId(), idCanTranh)) {
                throw new IllegalArgumentException("Không thể chọn danh mục con/cháu làm cha vì sẽ tạo vòng lặp phân cấp.");
            }
            if (!daDuyet.add(cursor.getId())) {
                throw new IllegalArgumentException("Dữ liệu danh mục hiện tại có vòng lặp phân cấp.");
            }
            doSau++;
            cursor = cursor.getMaDanhMucCha() == null ? null : mapTatCa.get(cursor.getMaDanhMucCha());
        }
        return doSau;
    }

    private String layNhanSlug(DanhMuc dm) {
        if (dm == null) {
            return "";
        }
        String slug = dm.getDuongDanSlug();
        return (slug != null && !slug.isBlank()) ? slug : dm.getTenDanhMuc();
    }

    private String taoDuongDan(DanhMuc dm, Map<Long, DanhMuc> mapTatCa, Function<DanhMuc, String> labelExtractor) {
        List<String> cacCap = new ArrayList<>();
        Set<Long> daDuyet = new HashSet<>();
        DanhMuc cursor = dm;
        while (cursor != null) {
            if (!daDuyet.add(cursor.getId())) {
                cacCap.add("Vòng lặp");
                break;
            }
            cacCap.add(labelExtractor.apply(cursor));
            Long chaId = cursor.getMaDanhMucCha();
            if (chaId != null && !mapTatCa.containsKey(chaId)) {
                cacCap.add("Danh mục #" + chaId);
                break;
            }
            cursor = chaId == null ? null : mapTatCa.get(chaId);
        }
        Collections.reverse(cacCap);
        return String.join(" › ", cacCap);
    }

    private Map<Long, List<DanhMuc>> lapDanhSachCon(List<DanhMuc> tatCa) {
        return tatCa.stream().filter(dm -> dm.getMaDanhMucCha() != null)
                .collect(Collectors.groupingBy(DanhMuc::getMaDanhMucCha));
    }

    private void ganCayDanhMuc(DanhMuc dm,
                               int capDo,
                               Map<Long, List<DanhMuc>> conTheoCha,
                               Set<Long> daHienThi,
                               Set<Long> dangDuyet) {
        List<DanhMuc> conList = new ArrayList<>();
        for (DanhMuc con : conTheoCha.getOrDefault(dm.getId(), Collections.emptyList())) {
            if (con.getId() == null || dangDuyet.contains(con.getId()) || !daHienThi.add(con.getId())) {
                continue;
            }
            con.setCapDo(capDo + 1);
            con.setDuongDanPhanCap(dm.getDuongDanPhanCap() + " › " + con.getTenDanhMuc());
            con.setDuongDanSlugPhanCap(dm.getDuongDanSlugPhanCap() + " › " + layNhanSlug(con));
            Set<Long> path = new HashSet<>(dangDuyet);
            path.add(con.getId());
            ganCayDanhMuc(con, capDo + 1, conTheoCha, daHienThi, path);
            conList.add(con);
        }
        dm.setDanhMucConList(conList);
        dm.setSoDanhMucCon(conList.size());
    }

    private List<DanhMuc> locCayDanhMuc(List<DanhMuc> nodes, String tuKhoa, Boolean kichHoat, boolean theoNhanhKhop) {
        List<DanhMuc> ketQua = new ArrayList<>();
        for (DanhMuc node : nodes) {
            if (Objects.equals(node.getId(), -1L)) {
                List<DanhMuc> con = locCayDanhMuc(node.getDanhMucConList(), tuKhoa, kichHoat, theoNhanhKhop);
                node.setDanhMucConList(con);
                node.setSoDanhMucCon(con.size());
                if (!con.isEmpty()) ketQua.add(node);
                continue;
            }
            String ten = node.getTenDanhMuc() == null ? "" : node.getTenDanhMuc().toLowerCase();
            String slug = node.getDuongDanSlug() == null ? "" : node.getDuongDanSlug().toLowerCase();
            boolean khopTuKhoa = tuKhoa == null || ten.contains(tuKhoa) || slug.contains(tuKhoa);
            boolean khopTrangThai = kichHoat == null || Objects.equals(node.getKichHoat(), kichHoat);
            List<DanhMuc> con = locCayDanhMuc(node.getDanhMucConList(), tuKhoa, kichHoat, theoNhanhKhop || khopTuKhoa);
            node.setDanhMucConList(con);
            node.setSoDanhMucCon(con.size());
            if ((khopTuKhoa || theoNhanhKhop) && khopTrangThai || !con.isEmpty()) {
                ketQua.add(node);
            }
        }
        return ketQua;
    }

    private Set<Long> layMaDanhMucHauDue(Long id, Map<Long, List<DanhMuc>> conTheoCha) {
        Set<Long> hauDue = new HashSet<>();
        Deque<Long> canDuyet = new ArrayDeque<>();
        canDuyet.add(id);
        while (!canDuyet.isEmpty()) {
            Long chaId = canDuyet.removeFirst();
            for (DanhMuc con : conTheoCha.getOrDefault(chaId, Collections.emptyList())) {
                if (con.getId() != null && hauDue.add(con.getId())) {
                    canDuyet.addLast(con.getId());
                }
            }
        }
        return hauDue;
    }

    private int chieuCaoSubtree(Long id, Map<Long, List<DanhMuc>> conTheoCha, Set<Long> dangDuyet) {
        if (!dangDuyet.add(id)) {
            throw new IllegalArgumentException("Dữ liệu danh mục hiện tại có vòng lặp phân cấp.");
        }
        int chieuCao = 1;
        for (DanhMuc con : conTheoCha.getOrDefault(id, Collections.emptyList())) {
            if (con.getId() != null) {
                chieuCao = Math.max(chieuCao, 1 + chieuCaoSubtree(con.getId(), conTheoCha, new HashSet<>(dangDuyet)));
            }
        }
        return chieuCao;
    }

    private long demSoSanPhamThuocDanhMuc(Long danhMucId) {
        try {
            Long count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM [san_pham] WHERE [ma_danh_muc_id] = ?",
                    Long.class,
                    danhMucId
            );
            return count != null ? count : 0L;
        } catch (Exception ignored) {
            return 0L;
        }
    }
}
