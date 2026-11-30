package vn.fpoly.simplain.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.NoArgsConstructor;
import vn.fpoly.simplain.entity.ThuocTinhBienTheGiaTri;

@Data
@NoArgsConstructor
public class ThuocTinhBienTheGiaTriForm {

    @NotBlank(message = "Tên giá trị không được để trống.")
    @Size(max = 120, message = "Tên giá trị tối đa 120 ký tự.")
    private String giaTri;

    @Size(max = 9, message = "Mã màu tối đa 9 ký tự.")
    @Pattern(regexp = "^(?:\\s*|#(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{4}|[0-9a-fA-F]{6}|[0-9a-fA-F]{8}))$",
            message = "Mã màu phải là mã hex #RGB, #RGBA, #RRGGBB hoặc #RRGGBBAA.")
    private String maMauHex;

    @NotNull(message = "Thứ tự không được để trống.")
    @Min(value = 0, message = "Thứ tự phải từ 0 trở lên.")
    private Integer thuTu = 0;

    private Boolean kichHoat = true;

    public static ThuocTinhBienTheGiaTriForm from(ThuocTinhBienTheGiaTri value) {
        ThuocTinhBienTheGiaTriForm form = new ThuocTinhBienTheGiaTriForm();
        form.setGiaTri(value.getGiaTri());
        form.setMaMauHex(value.getMaMauHex());
        form.setThuTu(value.getThuTu());
        form.setKichHoat(value.getKichHoat());
        return form;
    }
}
