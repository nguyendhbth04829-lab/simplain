package vn.fpoly.simplain.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import org.hibernate.annotations.Nationalized;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "bien_the_san_pham_thuoc_tinh",
        uniqueConstraints = @UniqueConstraint(name = "UQ_bien_the_thuoc_tinh", columnNames = {"ma_bien_the_id", "ma_thuoc_tinh_id"}),
        indexes = @Index(name = "IX_bien_the_san_pham_thuoc_tinh_gia_tri_id",
                columnList = "thuoc_tinh_bien_the_gia_tri_id"))
public class BienTheSanPhamThuocTinh {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ma_bien_the_id", nullable = false,
            foreignKey = @ForeignKey(name = "FK_bien_the_thuoc_tinh_bien_the"))
    private BienTheSanPham bienThe;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "ma_thuoc_tinh_id", nullable = false,
            foreignKey = @ForeignKey(name = "FK_bien_the_thuoc_tinh_thuoc_tinh"))
    private ThuocTinhBienThe thuocTinh;

    @NotBlank
    @Size(max = 500)
    @Nationalized
    @Column(name = "gia_tri", nullable = false, length = 500)
    private String giaTri;

    @Size(max = 9)
    @Pattern(regexp = "^$|^#(?:[0-9A-Fa-f]{3}|[0-9A-Fa-f]{4}|[0-9A-Fa-f]{6}|[0-9A-Fa-f]{8})$",
            message = "Mã màu phải là hex hợp lệ như #RGB hoặc #RRGGBB")
    @Column(name = "ma_mau_hex", length = 9)
    private String maMauHex;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "thuoc_tinh_bien_the_gia_tri_id", nullable = true,
            foreignKey = @ForeignKey(name = "FK_bien_the_san_pham_thuoc_tinh_gia_tri"))
    @EqualsAndHashCode.Exclude
    @ToString.Exclude
    private ThuocTinhBienTheGiaTri thuocTinhBienTheGiaTri;
}
