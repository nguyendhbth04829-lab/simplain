package vn.fpoly.simplain.inbound;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import vn.fpoly.simplain.entity.BienTheSanPham;
import vn.fpoly.simplain.entity.BienTheSanPhamThuocTinh;
import vn.fpoly.simplain.entity.KichThuoc;
import vn.fpoly.simplain.entity.MauSac;
import vn.fpoly.simplain.repository.BienTheSanPhamThuocTinhRepository;
import vn.fpoly.simplain.repository.KichThuocRepository;
import vn.fpoly.simplain.repository.MauSacRepository;

import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class NhaCungCapEmailService {
    private static final DateTimeFormatter NGAY_TAO_FORMAT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final JavaMailSender mailSender;
    private final BienTheSanPhamThuocTinhRepository thuocTinhRepository;
    private final MauSacRepository mauSacRepository;
    private final KichThuocRepository kichThuocRepository;
    private final String smtpHost;
    private final int smtpPort;
    private final String smtpUsername;
    private final String smtpPassword;
    private final String from;
    private final String replyTo;

    public NhaCungCapEmailService(JavaMailSender mailSender,
                                  BienTheSanPhamThuocTinhRepository thuocTinhRepository,
                                  MauSacRepository mauSacRepository,
                                  KichThuocRepository kichThuocRepository,
                                  @Value("${spring.mail.host:}") String smtpHost,
                                  @Value("${spring.mail.port:587}") int smtpPort,
                                  @Value("${spring.mail.username:}") String smtpUsername,
                                  @Value("${spring.mail.password:}") String smtpPassword,
                                  @Value("${supplier.email.from:}") String from,
                                  @Value("${supplier.email.reply-to:}") String replyTo) {
        this.mailSender = mailSender;
        this.thuocTinhRepository = thuocTinhRepository;
        this.mauSacRepository = mauSacRepository;
        this.kichThuocRepository = kichThuocRepository;
        this.smtpHost = smtpHost;
        this.smtpPort = smtpPort;
        this.smtpUsername = smtpUsername;
        this.smtpPassword = smtpPassword;
        this.from = from;
        this.replyTo = replyTo;
    }

    public void guiYeuCau(DonMuaHang don) {
        String emailNcc = don.getNhaCungCap().getEmail();
        if (emailNcc == null || emailNcc.isBlank()) {
            throw new IllegalStateException("Nhà cung cấp chưa có email. Hãy cập nhật email trong hồ sơ nhà cung cấp rồi thử lại.");
        }
        if (smtpHost.isBlank() || smtpPort < 1 || smtpPort > 65535 || smtpUsername.isBlank()
                || smtpPassword.isBlank() || from.isBlank()) {
            throw new IllegalStateException("Chưa cấu hình SMTP. Hãy đặt SMTP_HOST, SMTP_PORT, SMTP_USERNAME, SMTP_PASSWORD và SMTP_FROM.");
        }

        List<EmailLine> lines = taoDongEmail(don);
        String subject = "Yêu cầu báo giá " + don.getMaDon();
        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            helper.setTo(emailNcc.trim());
            helper.setFrom(from.trim());
            if (replyTo != null && !replyTo.isBlank()) helper.setReplyTo(replyTo.trim());
            helper.setSubject(subject);
            helper.setText(taoNoiDungText(don, lines), taoNoiDungHtml(don, lines));
            mailSender.send(message);
        } catch (MessagingException | MailException e) {
            throw new IllegalStateException("Không gửi được email yêu cầu nhà cung cấp. Đơn vẫn ở trạng thái Nháp; hãy kiểm tra cấu hình SMTP rồi thử lại.", e);
        }
    }

    private List<EmailLine> taoDongEmail(DonMuaHang don) {
        List<ChiTietDonMuaHang> chiTiet = don.getChiTietList() == null ? List.of() : don.getChiTietList();
        List<Long> bienTheIds = chiTiet.stream().map(ChiTietDonMuaHang::getBienThe)
                .filter(Objects::nonNull).map(BienTheSanPham::getId).filter(Objects::nonNull).distinct().toList();
        if (bienTheIds.isEmpty()) {
            return chiTiet.stream().map(this::taoDongEmail).toList();
        }

        Map<Long, BienTheSanPham> bienTheTheoId = new HashMap<>();
        chiTiet.stream().map(ChiTietDonMuaHang::getBienThe).filter(Objects::nonNull)
                .filter(bt -> bt.getId() != null).forEach(bt -> bienTheTheoId.put(bt.getId(), bt));
        Map<Long, Map<String, String>> thuocTinhTheoBienThe = new HashMap<>();
        for (BienTheSanPhamThuocTinh thuocTinh : thuocTinhRepository.findByBienThe_IdIn(bienTheIds)) {
            if (thuocTinh.getThuocTinh() != null && thuocTinh.getGiaTri() != null
                    && !thuocTinh.getGiaTri().isBlank()) {
                String code = thuocTinh.getThuocTinh().getMaThuocTinh();
                String key = code == null ? "#" + thuocTinh.getThuocTinh().getId() : code.toLowerCase(Locale.ROOT);
                thuocTinhTheoBienThe.computeIfAbsent(thuocTinh.getBienThe().getId(), ignored -> new HashMap<>())
                        .put(key, thuocTinh.getThuocTinh().getTenThuocTinh() + ": " + thuocTinh.getGiaTri());
            }
        }

        List<Long> mauSacIds = bienTheTheoId.values().stream().map(BienTheSanPham::getMaMauSacId)
                .filter(Objects::nonNull).distinct().toList();
        List<Long> kichThuocIds = bienTheTheoId.values().stream().map(BienTheSanPham::getMaKichThuocId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, String> tenMauTheoId = new HashMap<>();
        for (MauSac mauSac : mauSacRepository.findAllById(mauSacIds)) {
            tenMauTheoId.put(mauSac.getId(), mauSac.getTenMau());
        }
        Map<Long, String> tenKichThuocTheoId = new HashMap<>();
        for (KichThuoc kichThuoc : kichThuocRepository.findAllById(kichThuocIds)) {
            tenKichThuocTheoId.put(kichThuoc.getId(), kichThuoc.getTenKichThuoc());
        }

        return chiTiet.stream().map(line -> {
            BienTheSanPham bienThe = line.getBienThe();
            List<String> attributes = new ArrayList<>();
            if (bienThe != null) {
                Map<String, String> dynamicAttributes = thuocTinhTheoBienThe.getOrDefault(bienThe.getId(), Map.of());
                String color = dynamicAttributes.get("mausac");
                if (color != null) attributes.add(color);
                else {
                    themThuocTinh(attributes, "Màu sắc", tenMauTheoId.get(bienThe.getMaMauSacId()));
                }
                String size = dynamicAttributes.get("kichthuoc");
                if (size != null) attributes.add(size);
                else {
                    themThuocTinh(attributes, "Kích thước", tenKichThuocTheoId.get(bienThe.getMaKichThuocId()));
                }
                attributes.addAll(dynamicAttributes.entrySet().stream()
                        .filter(attribute -> !attribute.getKey().equals("mausac")
                                && !attribute.getKey().equals("kichthuoc"))
                        .map(Map.Entry::getValue)
                        .sorted(String.CASE_INSENSITIVE_ORDER).toList());
            }
            return new EmailLine(tenSanPham(line), line.getMaSku(),
                    attributes.isEmpty() ? "—" : String.join(" · ", attributes), line.getSoLuongDat());
        }).toList();
    }

    private EmailLine taoDongEmail(ChiTietDonMuaHang line) {
        return new EmailLine(tenSanPham(line), line.getMaSku(), "—", line.getSoLuongDat());
    }

    private String tenSanPham(ChiTietDonMuaHang line) {
        return line.getTenSanPhamChot() == null || line.getTenSanPhamChot().isBlank()
                ? line.getMaSku() : line.getTenSanPhamChot();
    }

    private void themThuocTinh(List<String> attributes, String ten, String giaTri) {
        if (giaTri != null && !giaTri.isBlank()) attributes.add(ten + ": " + giaTri);
    }

    private String taoNoiDungText(DonMuaHang don, List<EmailLine> lines) {
        StringBuilder body = new StringBuilder("SIMPLAIN — YÊU CẦU BÁO GIÁ\n\n")
                .append("Mã đơn: ").append(don.getMaDon()).append('\n')
                .append("Ngày tạo: ").append(ngayTao(don)).append('\n')
                .append("Nhà cung cấp: ").append(don.getNhaCungCap().getTenNcc()).append("\n\n")
                .append("Sản phẩm yêu cầu:\n");
        for (EmailLine line : lines) {
            body.append("- ").append(line.product()).append(" | SKU: ").append(line.sku())
                    .append(" | Thuộc tính: ").append(line.attributes())
                    .append(" | Số lượng: ").append(line.quantity()).append('\n');
        }
        body.append("\nGhi chú: ").append(note(don));
        return body.toString();
    }

    private String taoNoiDungHtml(DonMuaHang don, List<EmailLine> lines) {
        StringBuilder rows = new StringBuilder();
        for (EmailLine line : lines) {
            rows.append("<tr><td style=\"padding:12px;border-bottom:1px solid #e5e7eb\">")
                    .append(escapeHtml(line.product())).append("</td><td style=\"padding:12px;border-bottom:1px solid #e5e7eb;font-family:monospace\">")
                    .append(escapeHtml(line.sku())).append("</td><td style=\"padding:12px;border-bottom:1px solid #e5e7eb\">")
                    .append(escapeHtml(line.attributes())).append("</td><td style=\"padding:12px;border-bottom:1px solid #e5e7eb;text-align:right\">")
                    .append(line.quantity()).append("</td></tr>");
        }
        return """
                <!doctype html><html><body style="margin:0;background:#f4f6f8;font-family:Arial,sans-serif;color:#172033">
                <div style="max-width:760px;margin:24px auto;background:#fff;border:1px solid #e5e7eb;border-radius:12px;overflow:hidden">
                  <div style="padding:22px 28px;background:#142d4e;color:#fff"><strong style="letter-spacing:.12em">SIMPLAIN</strong><div style="font-size:20px;font-weight:700;margin-top:8px">Yêu cầu báo giá</div></div>
                  <div style="padding:24px 28px">
                    <p>Kính gửi <strong>%s</strong>,</p>
                    <p>Chúng tôi gửi yêu cầu báo giá cho đơn mua dưới đây. Vui lòng phản hồi báo giá và thời gian giao dự kiến.</p>
                    <table role="presentation" style="border-collapse:collapse;width:100%%;margin:18px 0">
                      <tr><td style="padding:5px 0;color:#64748b">Mã đơn</td><td style="padding:5px 0;font-weight:700">%s</td></tr>
                      <tr><td style="padding:5px 0;color:#64748b">Ngày tạo</td><td style="padding:5px 0">%s</td></tr>
                    </table>
                    <table style="border-collapse:collapse;width:100%%;font-size:14px">
                      <thead><tr style="background:#f1f5f9;text-align:left"><th style="padding:12px">Sản phẩm</th><th style="padding:12px">SKU</th><th style="padding:12px">Thuộc tính</th><th style="padding:12px;text-align:right">Số lượng</th></tr></thead>
                      <tbody>%s</tbody>
                    </table>
                    <div style="margin-top:20px;padding:14px 16px;background:#f8fafc;border-radius:8px;white-space:pre-wrap"><strong>Ghi chú</strong><br>%s</div>
                    <p style="margin:24px 0 0">Trân trọng,<br><strong>SIMPLAIN</strong></p>
                  </div>
                </div></body></html>
                """.formatted(escapeHtml(don.getNhaCungCap().getTenNcc()), escapeHtml(don.getMaDon()),
                escapeHtml(ngayTao(don)), rows, escapeHtml(note(don)));
    }

    private String ngayTao(DonMuaHang don) {
        return don.getNgayTao() == null ? "—" : NGAY_TAO_FORMAT.format(don.getNgayTao());
    }

    private String note(DonMuaHang don) {
        return don.getGhiChu() == null || don.getGhiChu().isBlank() ? "Không có" : don.getGhiChu();
    }

    private String escapeHtml(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    private record EmailLine(String product, String sku, String attributes, Integer quantity) {}
}
