package vn.fpoly.simplain.entity;

import jakarta.persistence.*;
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
@Table(name = "thuoc_tinh_bien_the_gia_tri",
        uniqueConstraints = @UniqueConstraint(name = "UQ_thuoc_tinh_bien_the_gia_tri_chuan",
                columnNames = {"thuoc_tinh_bien_the_id", "gia_tri_chuan"}))
public class ThuocTinhBienTheGiaTri {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "thuoc_tinh_bien_the_id", nullable = false)
    private ThuocTinhBienThe thuocTinhBienThe;

    @Nationalized
    @Column(name = "gia_tri", nullable = false, length = 120)
    private String giaTri;

    @Nationalized
    @Column(name = "gia_tri_chuan", nullable = false, length = 120)
    private String giaTriChuan;

    @Column(name = "ma_mau_hex", length = 9)
    private String maMauHex;

    @Builder.Default
    @Column(name = "thu_tu", nullable = false)
    private Integer thuTu = 0;

    @Builder.Default
    @Column(name = "kich_hoat", nullable = false)
    private Boolean kichHoat = true;
}
