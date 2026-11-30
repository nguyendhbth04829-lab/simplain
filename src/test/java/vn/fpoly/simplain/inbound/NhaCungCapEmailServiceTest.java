package vn.fpoly.simplain.inbound;

import jakarta.mail.Message;
import jakarta.mail.Multipart;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import vn.fpoly.simplain.entity.BienTheSanPham;
import vn.fpoly.simplain.entity.BienTheSanPhamThuocTinh;
import vn.fpoly.simplain.entity.KichThuoc;
import vn.fpoly.simplain.entity.MauSac;
import vn.fpoly.simplain.entity.ThuocTinhBienThe;
import vn.fpoly.simplain.repository.BienTheSanPhamThuocTinhRepository;
import vn.fpoly.simplain.repository.KichThuocRepository;
import vn.fpoly.simplain.repository.MauSacRepository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Properties;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NhaCungCapEmailServiceTest {
    @Mock private JavaMailSender mailSender;
    @Mock private BienTheSanPhamThuocTinhRepository thuocTinhRepository;
    @Mock private MauSacRepository mauSacRepository;
    @Mock private KichThuocRepository kichThuocRepository;

    private NhaCungCapEmailService service;
    private DonMuaHang order;
    private MimeMessage message;

    @BeforeEach
    void setUp() throws Exception {
        service = new NhaCungCapEmailService(mailSender, thuocTinhRepository, mauSacRepository,
                kichThuocRepository, "smtp.example.com", 587, "buyer@example.com", "not-a-real-secret",
                "buyer@example.com", "reply@example.com");
        message = new MimeMessage(Session.getInstance(new Properties()));

        BienTheSanPham variant = BienTheSanPham.builder().id(12L).maMauSacId(3L).maKichThuocId(4L).build();
        ChiTietDonMuaHang line = ChiTietDonMuaHang.builder().bienThe(variant).maSku("SKU-12")
                .tenSanPhamChot("Áo <Classic>").soLuongDat(5)
                .donGiaChot(new BigDecimal("987654.32")).thanhTien(new BigDecimal("4938271.60")).build();
        order = DonMuaHang.builder().id(42L).maDon("DMH-20261117-42")
                .nhaCungCap(NhaCungCap.builder().tenNcc("Xưởng & May").email("supplier@example.com").build())
                .ngayTao(LocalDateTime.of(2026, 11, 17, 9, 30)).ghiChu("Giao trước thứ Sáu")
                .chiTietList(List.of(line)).build();
    }

    private void stubEmailDependencies() {
        BienTheSanPham variant = order.getChiTietList().get(0).getBienThe();
        var material = ThuocTinhBienThe.builder().id(8L).tenThuocTinh("Chất liệu").build();
        stubEmailDependencies(List.of(
                BienTheSanPhamThuocTinh.builder().bienThe(variant).thuocTinh(material).giaTri("Cotton <soft>").build()));
    }

    private void stubEmailDependencies(List<BienTheSanPhamThuocTinh> attributes) {
        when(mailSender.createMimeMessage()).thenReturn(message);
        when(thuocTinhRepository.findByBienThe_IdIn(List.of(12L))).thenReturn(attributes);
        when(mauSacRepository.findAllById(List.of(3L))).thenReturn(List.of(MauSac.builder().id(3L).tenMau("Đỏ").build()));
        when(kichThuocRepository.findAllById(List.of(4L))).thenReturn(List.of(KichThuoc.builder().id(4L).tenKichThuoc("M").build()));
    }

    @Test
    void guiEmailHtmlVaTextCoThongTinDonVaKhongCoGia() throws Exception {
        stubEmailDependencies();
        service.guiYeuCau(order);

        verify(mailSender).send(message);
        assertEquals("Yêu cầu báo giá DMH-20261117-42", message.getSubject());
        assertEquals("buyer@example.com", message.getFrom()[0].toString());
        assertEquals("reply@example.com", message.getReplyTo()[0].toString());
        assertEquals("supplier@example.com", message.getRecipients(Message.RecipientType.TO)[0].toString());

        message.saveChanges();
        String plain = findBody(message, "text/plain");
        String html = findBody(message, "text/html");
        assertNotNull(plain);
        assertNotNull(html);
        for (String body : List.of(plain, html)) {
            assertTrue(body.contains("DMH-20261117-42"));
            assertTrue(body.contains("17/11/2026 09:30"));
            assertTrue(body.contains("SKU-12"));
            assertTrue(body.contains("5"));
            assertFalse(body.contains("987654.32"));
        }
        assertTrue(plain.contains("Đỏ"));
        assertTrue(plain.contains("Kích thước: M"));
        assertTrue(plain.contains("Giao trước thứ Sáu"));
        assertTrue(html.contains("Xưởng &amp; May"));
        assertTrue(html.contains("Áo &lt;Classic&gt;"));
        assertTrue(html.contains("Cotton &lt;soft&gt;"));
        assertFalse(html.contains("Cotton <soft>"));
    }

    @Test
    void dynamicColorAndSizeReplaceLegacyFallbackInsteadOfDuplicatingThem() throws Exception {
        BienTheSanPham variant = order.getChiTietList().get(0).getBienThe();
        var color = ThuocTinhBienThe.builder().maThuocTinh("mauSac").tenThuocTinh("Màu").build();
        var size = ThuocTinhBienThe.builder().maThuocTinh("kichThuoc").tenThuocTinh("Kích thước").build();
        stubEmailDependencies(List.of(
                BienTheSanPhamThuocTinh.builder().bienThe(variant).thuocTinh(color).giaTri("Đỏ").build(),
                BienTheSanPhamThuocTinh.builder().bienThe(variant).thuocTinh(size).giaTri("M").build()));

        service.guiYeuCau(order);

        message.saveChanges();
        String plain = findBody(message, "text/plain");
        assertEquals(1, plain.split("Đỏ", -1).length - 1);
        assertEquals(1, plain.split("Kích thước: M", -1).length - 1);
        assertFalse(plain.contains("Màu sắc: Đỏ"));
    }

    @Test
    void emailNhaCungCapConThieuThiBaoLoiVaKhongGoiSmtp() {
        order.getNhaCungCap().setEmail(" ");

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> service.guiYeuCau(order));

        assertTrue(error.getMessage().contains("chưa có email"));
        verifyNoInteractions(mailSender);
    }

    @Test
    void smtpChuaCauHinhThiBaoLoiTruocKhiGui() {
        NhaCungCapEmailService unconfigured = new NhaCungCapEmailService(mailSender,
                thuocTinhRepository, mauSacRepository, kichThuocRepository,
                "", 587, "", "", "", "");

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> unconfigured.guiYeuCau(order));

        assertTrue(error.getMessage().contains("SMTP_HOST"));
        verifyNoInteractions(mailSender);
    }

    @Test
    void loiSmtpDuocBaoLoiRoRangDeDonKhongDuocChuyenTrangThai() throws Exception {
        stubEmailDependencies();
        doThrow(new MailSendException("connection refused")).when(mailSender).send(message);

        IllegalStateException error = assertThrows(IllegalStateException.class, () -> service.guiYeuCau(order));

        assertTrue(error.getMessage().contains("Không gửi được email"));
        assertTrue(error.getMessage().contains("Nháp"));
    }

    private String findBody(jakarta.mail.Part part, String contentType) throws Exception {
        if (part.isMimeType(contentType)) return part.getContent().toString();
        Object content = part.getContent();
        if (content instanceof Multipart multipart) {
            for (int i = 0; i < multipart.getCount(); i++) {
                String body = findBody(multipart.getBodyPart(i), contentType);
                if (body != null) return body;
            }
        }
        return null;
    }
}
