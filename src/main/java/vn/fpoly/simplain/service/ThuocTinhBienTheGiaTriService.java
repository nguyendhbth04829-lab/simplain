package vn.fpoly.simplain.service;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.hibernate.exception.ConstraintViolationException;
import vn.fpoly.simplain.dto.ThuocTinhBienTheGiaTriForm;
import vn.fpoly.simplain.entity.ThuocTinhBienThe;
import vn.fpoly.simplain.entity.ThuocTinhBienTheGiaTri;
import vn.fpoly.simplain.repository.ThuocTinhBienTheGiaTriRepository;
import vn.fpoly.simplain.repository.ThuocTinhBienTheRepository;
import vn.fpoly.simplain.repository.BienTheSanPhamRepository;
import vn.fpoly.simplain.repository.BienTheSanPhamRepository.SkuUsageCount;

import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

@Service
public class ThuocTinhBienTheGiaTriService {

    private static final Pattern HEX_COLOR =
            Pattern.compile("^#(?:[0-9A-Fa-f]{3}|[0-9A-Fa-f]{4}|[0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$");
    private static final String DUPLICATE_MESSAGE = "Giá trị này đã tồn tại trong thuộc tính đã chọn.";

    private final ThuocTinhBienTheGiaTriRepository valueRepository;
    private final ThuocTinhBienTheRepository definitionRepository;
    private final BienTheSanPhamRepository skuRepository;

    public ThuocTinhBienTheGiaTriService(ThuocTinhBienTheGiaTriRepository valueRepository,
                                         ThuocTinhBienTheRepository definitionRepository,
                                         BienTheSanPhamRepository skuRepository) {
        this.valueRepository = valueRepository;
        this.definitionRepository = definitionRepository;
        this.skuRepository = skuRepository;
    }

    @Transactional(readOnly = true)
    public Page<ThuocTinhBienTheGiaTri> layDanhSachPhanTrang(
            Long thuocTinhBienTheId, String trangThai, String tuKhoa, Pageable pageable) {
        if (thuocTinhBienTheId == null) return Page.empty(pageable);
        Boolean active = switch (trangThai == null ? "all" : trangThai) {
            case "active" -> true;
            case "inactive" -> false;
            default -> null;
        };
        return valueRepository.timKiemPhanTrang(
                thuocTinhBienTheId, active, chuanHoaGiaTri(tuKhoa), pageable);
    }

    @Transactional(readOnly = true)
    public Map<Long, Long> demSoSkuSuDung(List<ThuocTinhBienTheGiaTri> values) {
        List<Long> valueIds = values.stream().map(ThuocTinhBienTheGiaTri::getId).toList();
        if (valueIds.isEmpty()) return Map.of();

        Map<Long, Long> counts = new HashMap<>();
        for (SkuUsageCount count : skuRepository.countSkuUsageByValueIds(valueIds)) {
            counts.put(count.getValueId(), count.getSkuCount());
        }
        return counts;
    }

    @Transactional(readOnly = true)
    public ThuocTinhBienTheGiaTri layTheoId(Long id) {
        return valueRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy giá trị thuộc tính ID " + id));
    }

    @Transactional
    public ThuocTinhBienTheGiaTri them(Long thuocTinhBienTheId, ThuocTinhBienTheGiaTriForm form) {
        ThuocTinhBienThe definition = layThuocTinh(thuocTinhBienTheId);
        chuanHoaVaKiemTra(form);
        String key = taoKhoaChuan(form.getGiaTri());
        if (valueRepository.existsByThuocTinhBienThe_IdAndGiaTriChuan(thuocTinhBienTheId, key)) {
            throw new IllegalArgumentException(DUPLICATE_MESSAGE);
        }

        ThuocTinhBienTheGiaTri value = ThuocTinhBienTheGiaTri.builder()
                .thuocTinhBienThe(definition)
                .giaTri(form.getGiaTri())
                .giaTriChuan(key)
                .maMauHex(form.getMaMauHex())
                .thuTu(form.getThuTu())
                .kichHoat(form.getKichHoat())
                .build();
        return luu(value);
    }

    @Transactional
    public ThuocTinhBienTheGiaTri sua(Long thuocTinhBienTheId, Long id, ThuocTinhBienTheGiaTriForm form) {
        ThuocTinhBienTheGiaTri current = valueRepository.findByIdAndThuocTinhBienThe_Id(id, thuocTinhBienTheId)
                .orElseThrow(() -> new IllegalArgumentException("Giá trị không thuộc thuộc tính đã chọn."));
        chuanHoaVaKiemTra(form);
        String key = taoKhoaChuan(form.getGiaTri());
        if (valueRepository.existsByThuocTinhBienThe_IdAndGiaTriChuanAndIdNot(thuocTinhBienTheId, key, id)) {
            throw new IllegalArgumentException(DUPLICATE_MESSAGE);
        }

        current.setGiaTri(form.getGiaTri());
        current.setGiaTriChuan(key);
        current.setMaMauHex(form.getMaMauHex());
        current.setThuTu(form.getThuTu());
        current.setKichHoat(form.getKichHoat());
        return luu(current);
    }

    @Transactional
    public ThuocTinhBienTheGiaTri ngungSuDung(Long thuocTinhBienTheId, Long id) {
        ThuocTinhBienTheGiaTri value = timTheoThuocTinh(thuocTinhBienTheId, id);
        value.setKichHoat(false);
        return valueRepository.save(value);
    }

    @Transactional
    public ThuocTinhBienTheGiaTri kichHoatLai(Long thuocTinhBienTheId, Long id) {
        ThuocTinhBienTheGiaTri value = timTheoThuocTinh(thuocTinhBienTheId, id);
        value.setKichHoat(true);
        return valueRepository.save(value);
    }

    private ThuocTinhBienTheGiaTri luu(ThuocTinhBienTheGiaTri value) {
        try {
            return valueRepository.saveAndFlush(value);
        } catch (DataIntegrityViolationException e) {
            if (laTrungGiaTri(e)) throw new IllegalArgumentException(DUPLICATE_MESSAGE, e);
            throw e;
        }
    }

    private boolean laTrungGiaTri(DataIntegrityViolationException exception) {
        String constraintName = "UQ_thuoc_tinh_bien_the_gia_tri_chuan";
        for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
            if (cause instanceof ConstraintViolationException violation
                    && constraintName.equalsIgnoreCase(violation.getConstraintName())) return true;
            if (cause.getMessage() != null && cause.getMessage().contains(constraintName)) return true;
        }
        return false;
    }

    private ThuocTinhBienTheGiaTri timTheoThuocTinh(Long thuocTinhBienTheId, Long id) {
        return valueRepository.findByIdAndThuocTinhBienThe_Id(id, thuocTinhBienTheId)
                .orElseThrow(() -> new IllegalArgumentException("Giá trị không thuộc thuộc tính đã chọn."));
    }

    private ThuocTinhBienThe layThuocTinh(Long id) {
        if (id == null) throw new IllegalArgumentException("Hãy chọn thuộc tính trước khi quản lý giá trị.");
        return definitionRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Không tìm thấy thuộc tính đã chọn."));
    }

    private void chuanHoaVaKiemTra(ThuocTinhBienTheGiaTriForm form) {
        if (form == null) throw new IllegalArgumentException("Dữ liệu giá trị không được để trống.");
        String value = form.getGiaTri() == null ? "" : form.getGiaTri().trim().replaceAll("\\s+", " ");
        if (value.isBlank()) throw new IllegalArgumentException("Tên giá trị không được để trống.");
        if (value.length() > 120) throw new IllegalArgumentException("Tên giá trị tối đa 120 ký tự.");
        form.setGiaTri(value);

        String hex = form.getMaMauHex() == null ? "" : form.getMaMauHex().trim();
        if (!hex.isEmpty() && !HEX_COLOR.matcher(hex).matches()) {
            throw new IllegalArgumentException("Mã màu phải là mã hex #RGB, #RGBA, #RRGGBB hoặc #RRGGBBAA.");
        }
        form.setMaMauHex(hex.isEmpty() ? null : hex.toUpperCase(Locale.ROOT));

        if (form.getThuTu() == null || form.getThuTu() < 0) {
            throw new IllegalArgumentException("Thứ tự phải từ 0 trở lên.");
        }
        if (form.getKichHoat() == null) form.setKichHoat(true);
    }

    private String taoKhoaChuan(String value) {
        return chuanHoaGiaTri(value);
    }

    private String chuanHoaGiaTri(String value) {
        return ThuocTinhBienTheGiaTriNormalizer.chuanHoa(value);
    }
}
