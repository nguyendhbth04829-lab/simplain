package vn.fpoly.simplain.service;

import java.text.Normalizer;
import java.util.Locale;

public final class ThuocTinhBienTheGiaTriNormalizer {

    private ThuocTinhBienTheGiaTriNormalizer() {
    }

    public static String chuanHoa(String value) {
        return Normalizer.normalize(value == null ? "" : value, Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replace('đ', 'd')
                .replace('Đ', 'D')
                .replaceAll("\\s+", " ")
                .trim()
                .toLowerCase(Locale.ROOT);
    }
}
