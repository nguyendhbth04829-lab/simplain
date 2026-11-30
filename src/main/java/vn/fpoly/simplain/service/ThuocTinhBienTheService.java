package vn.fpoly.simplain.service;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.fpoly.simplain.dto.ThuocTinhBienTheAdminView;
import vn.fpoly.simplain.entity.ThuocTinhBienThe;
import vn.fpoly.simplain.repository.ThuocTinhBienTheRepository;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class ThuocTinhBienTheService {

    private static final List<String> LEGACY_REQUIRED_TYPES = List.of("mauSac", "kichThuoc");
    private static final int MAX_ATTRIBUTE_CODE_LENGTH = 80;
    private static final Pattern ATTRIBUTE_CODE_PATTERN =
            Pattern.compile("^[A-Za-z][A-Za-z0-9_-]{0,79}$");

    private final ThuocTinhBienTheRepository definitionRepository;

    public ThuocTinhBienTheService(ThuocTinhBienTheRepository definitionRepository) {
        this.definitionRepository = definitionRepository;
    }

    @Transactional(readOnly = true)
    public List<ThuocTinhBienThe> layTatCa() {
        return definitionRepository.findAll(Sort.by("thuTu").ascending().and(Sort.by("id").ascending()));
    }

    @Transactional(readOnly = true)
    public List<ThuocTinhBienTheAdminView> layDanhSachAdmin() {
        Map<Long, Long> productCounts = new HashMap<>();
        definitionRepository.countDistinctProductsUsingAttributeWithAtLeastTwoDefinitions()
                .forEach(count -> productCounts.put(count.getAttributeId(), count.getProductCount()));
        return layTatCa().stream()
                .map(definition -> new ThuocTinhBienTheAdminView(
                        definition, productCounts.getOrDefault(definition.getId(), 0L)))
                .toList();
    }

    @Transactional
    public void sapXep(List<Long> orderedIds) {
        if (orderedIds == null || orderedIds.stream().anyMatch(id -> id == null)) {
            throw new IllegalArgumentException("Danh sách thứ tự không hợp lệ.");
        }
        Set<Long> submittedIds = new HashSet<>(orderedIds);
        if (submittedIds.size() != orderedIds.size()) {
            throw new IllegalArgumentException("Danh sách thứ tự không được có ID trùng lặp.");
        }

        List<ThuocTinhBienThe> definitions =
                definitionRepository.findAll(Sort.by("thuTu").ascending().and(Sort.by("id").ascending()));
        Map<Long, ThuocTinhBienThe> definitionsById = new HashMap<>();
        for (ThuocTinhBienThe definition : definitions) {
            if (definition.getId() == null || definitionsById.put(definition.getId(), definition) != null) {
                throw new IllegalArgumentException("Danh sách thuộc tính hiện tại không hợp lệ.");
            }
        }
        if (!definitionsById.keySet().equals(submittedIds)) {
            throw new IllegalArgumentException("Danh sách thuộc tính đã thay đổi hoặc không đầy đủ. Hãy tải lại trang.");
        }

        for (int index = 0; index < orderedIds.size(); index++) {
            definitionsById.get(orderedIds.get(index)).setThuTu((index + 1) * 10);
        }
    }

    @Transactional
    public ThuocTinhBienThe them(ThuocTinhBienThe request) {
        chuanHoa(request);
        kiemTraMaThuocTinh(request.getMaThuocTinh(), true);
        if (request.getMaThuocTinh() == null || request.getMaThuocTinh().isBlank()) {
            request.setMaThuocTinh(taoMaTuTen(request.getTenThuocTinh()));
        } else if (definitionRepository.existsByMaThuocTinhIgnoreCase(request.getMaThuocTinh())) {
            throw new IllegalArgumentException("Mã thuộc tính đã tồn tại: " + request.getMaThuocTinh());
        }
        enforceLegacyMetadata(request);
        return definitionRepository.save(request);
    }

    @Transactional
    public ThuocTinhBienThe sua(Long id, ThuocTinhBienThe request) {
        ThuocTinhBienThe current = definitionRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy thuộc tính ID " + id));
        chuanHoa(request);
        kiemTraMaThuocTinh(request.getMaThuocTinh(), false);
        if (!current.getMaThuocTinh().equalsIgnoreCase(request.getMaThuocTinh())) {
            throw new IllegalArgumentException("Mã thuộc tính là khóa ổn định và không thể thay đổi.");
        }
        boolean legacy = laThuocTinhLegacy(current.getMaThuocTinh());

        current.setTenThuocTinh(request.getTenThuocTinh());
        current.setAnhHuongHinhAnh(request.getAnhHuongHinhAnh());
        if (legacy) {
            current.setBatBuoc(true);
            current.setKichHoat(true);
        } else {
            current.setKichHoat(request.getKichHoat());
        }
        return definitionRepository.save(current);
    }

    private String taoMaTuTen(String name) {
        String base = Normalizer.normalize(name == null ? "" : name, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replace('đ', 'd')
                .replace('Đ', 'D')
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "_")
                .replaceAll("^_+|_+$", "");
        if (base.isEmpty()) base = "attribute";
        if (!Character.isLetter(base.charAt(0))) base = "attribute_" + base;
        base = base.substring(0, Math.min(base.length(), MAX_ATTRIBUTE_CODE_LENGTH));

        String candidate = base;
        for (int suffix = 2; definitionRepository.existsByMaThuocTinhIgnoreCase(candidate); suffix++) {
            String ending = "_" + suffix;
            candidate = base.substring(0, Math.min(base.length(), MAX_ATTRIBUTE_CODE_LENGTH - ending.length()))
                    + ending;
        }
        return candidate;
    }

    @Transactional
    public ThuocTinhBienThe ngungSuDung(Long id) {
        ThuocTinhBienThe definition = definitionRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy thuộc tính ID " + id));
        if (laThuocTinhLegacy(definition.getMaThuocTinh())) {
            throw new IllegalArgumentException("Thuộc tính màu sắc/kích thước vẫn được các luồng cũ sử dụng.");
        }
        definition.setKichHoat(false);
        return definitionRepository.save(definition);
    }

    @Transactional
    public ThuocTinhBienThe kichHoatLai(Long id) {
        ThuocTinhBienThe definition = definitionRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy thuộc tính ID " + id));
        definition.setKichHoat(true);
        return definitionRepository.save(definition);
    }

    private void chuanHoa(ThuocTinhBienThe definition) {
        if (definition == null) {
            throw new IllegalArgumentException("Dữ liệu thuộc tính không được để trống.");
        }
        definition.setTenThuocTinh(definition.getTenThuocTinh() == null ? null : definition.getTenThuocTinh().trim());
        if (definition.getTenThuocTinh() == null || definition.getTenThuocTinh().isBlank()) {
            throw new IllegalArgumentException("Tên thuộc tính không được để trống.");
        }
        String type = definition.getLoaiThuocTinh();
        definition.setLoaiThuocTinh(type == null || type.isBlank() ? "GENERAL" : type.trim().toUpperCase(Locale.ROOT));
        if (definition.getBatBuoc() == null) definition.setBatBuoc(false);
        if (definition.getAnhHuongHinhAnh() == null) definition.setAnhHuongHinhAnh(false);
        if (definition.getKichHoat() == null) definition.setKichHoat(true);
        if (definition.getThuTu() == null) definition.setThuTu(0);
    }

    private void kiemTraMaThuocTinh(String code, boolean choPhepTrong) {
        if (code == null || code.isBlank()) {
            if (choPhepTrong) return;
            throw new IllegalArgumentException("Mã thuộc tính không được để trống khi cập nhật.");
        }
        if (!ATTRIBUTE_CODE_PATTERN.matcher(code).matches()) {
            throw new IllegalArgumentException(
                    "Mã thuộc tính chỉ gồm chữ cái, chữ số, gạch ngang hoặc gạch dưới");
        }
    }

    private void enforceLegacyMetadata(ThuocTinhBienThe definition) {
        if (!laThuocTinhLegacy(definition.getMaThuocTinh())) return;
        definition.setBatBuoc(true);
        definition.setKichHoat(true);
    }

    private boolean laThuocTinhLegacy(String code) {
        return code != null && LEGACY_REQUIRED_TYPES.stream().anyMatch(code::equalsIgnoreCase);
    }
}
