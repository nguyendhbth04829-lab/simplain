package vn.fpoly.simplain.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.Nationalized;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "thuoc_tinh_bien_the", uniqueConstraints =
        @UniqueConstraint(name = "UQ_thuoc_tinh_bien_the_ma", columnNames = "ma_thuoc_tinh"))
public class ThuocTinhBienThe {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Pattern(regexp = "^(?:\\p{javaWhitespace}*|[A-Za-z][A-Za-z0-9_-]{0,79})$",
            message = "Mã thuộc tính chỉ gồm chữ cái, chữ số, gạch ngang hoặc gạch dưới")
    @Column(name = "ma_thuoc_tinh", nullable = false, length = 80)
    private String maThuocTinh;

    @NotBlank(message = "Tên thuộc tính không được để trống.")
    @Size(max = 120)
    @Nationalized
    @Column(name = "ten_thuoc_tinh", nullable = false, length = 120)
    private String tenThuocTinh;

    @Builder.Default
    @NotBlank
    @Size(max = 40)
    @Pattern(regexp = "^[A-Za-z][A-Za-z0-9_-]{0,39}$",
            message = "Loại thuộc tính chỉ gồm chữ cái, chữ số, gạch ngang hoặc gạch dưới")
    @Column(name = "loai_thuoc_tinh", nullable = false, length = 40)
    private String loaiThuocTinh = "GENERAL";

    @Builder.Default
    @Column(name = "bat_buoc", nullable = false)
    private Boolean batBuoc = false;

    @Builder.Default
    @Column(name = "anh_huong_hinh_anh", nullable = false)
    private Boolean anhHuongHinhAnh = false;

    @Builder.Default
    @Column(name = "kich_hoat", nullable = false)
    private Boolean kichHoat = true;

    // Ascending order is also image precedence (smallest first); ID breaks ties.
    @Builder.Default
    @Column(name = "thu_tu", nullable = false)
    private Integer thuTu = 0;
}
