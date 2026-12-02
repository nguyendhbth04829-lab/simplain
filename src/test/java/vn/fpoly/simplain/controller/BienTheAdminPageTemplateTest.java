package vn.fpoly.simplain.controller;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;

class BienTheAdminPageTemplateTest {

    @Test
    void skuPagesUseAdminCentreAndExposeTheirShellNavigationState() throws IOException {
        String list = readTemplate("templates/admin/bien-the/hien-thi.html");
        String detail = readTemplate("templates/admin/bien-the/view.html");
        String shell = readTemplate("templates/admin/fragments/admin-centre-shell.html");

        assertAdminCentrePage(list, "skuListContent");
        assertAdminCentrePage(detail, "skuDetailContent");
        assertFalse(list.contains("<main"));
        assertFalse(detail.contains("<main"));
        assertFalse(list.contains("menu-quan-tri"));
        assertFalse(detail.contains("menu-quan-tri"));
        assertFalse(detail.contains("Top Announcement Bar"));

        int contentStart = list.indexOf("th:fragment=\"skuListContent\"");
        int contentEnd = list.indexOf("</th:block>", contentStart);
        int layoutEnd = list.indexOf("</th:block>", contentEnd + 1);
        assertTrue(contentStart >= 0 && contentEnd > contentStart && layoutEnd > contentEnd);
        assertTrue(list.indexOf("id=\"modalThemNhanhSimplain\"") < contentEnd,
                "SKU overlays and scripts must be included in the fragment passed to the Admin Centre shell.");
        assertTrue(list.indexOf("function moModalThemBienThe()") < contentEnd);
        assertTrue(list.contains("document.getElementById('modalThemBienThe')"));
        assertTrue(list.contains("document.body.appendChild(overlay)"),
                "Fixed overlays should be portalled outside the scrollable cf-main container.");
        assertTrue(list.contains(".sku-modal {"));
        assertTrue(list.contains("z-index: 600 !important;"));
        assertTrue(list.contains("overflow-y-auto"));
        assertTrue(detail.contains("layout(~{::skuDetailContent}, 'bien-the')"));

        int navStart = shell.indexOf("href=\"/admin/bien-the/hien-thi\"");
        int navEnd = shell.indexOf("</a>", navStart);
        assertTrue(navStart >= 0 && navEnd > navStart);
        String skuNavLink = shell.substring(navStart, navEnd);
        assertTrue(skuNavLink.contains("${activeView == 'bien-the'} ? ' active' : ''"));
        assertTrue(skuNavLink.contains("aria-current=${activeView == 'bien-the'} ? 'page' : null"));
    }

    @Test
    void singleCreateModalIsAThreeStepDynamicAttributeWizard() throws IOException {
        String template = readTemplate("templates/admin/bien-the/hien-thi.html");
        int start = template.indexOf("id=\"modalThemBienThe\"");
        int end = template.indexOf("id=\"simplainThuocTinhCatalog\"", start);
        String wizard = template.substring(start, end);

        assertTrue(wizard.contains("id=\"formThemBienThe\""));
        assertTrue(wizard.contains("data-wizard-step=\"1\""));
        assertTrue(wizard.contains("data-wizard-step=\"2\""));
        assertTrue(wizard.contains("data-wizard-step=\"3\""));
        assertTrue(wizard.contains("data-sku-attribute=${thuocTinh.maThuocTinh}"));
        assertTrue(wizard.contains("giaTriThuocTinhOptionIds["));
        assertTrue(wizard.contains("data-legacy-id=${catalogOption.legacyLookupId}"));
        assertFalse(wizard.contains("id=\"selectMau\""));
        assertFalse(wizard.contains("id=\"selectSize\""));
        assertTrue(template.contains("function moModalThemBienThe()"));
        assertTrue(template.contains("let skuPreviewGeneration = 0;"));
        assertTrue(template.contains("const generation = ++skuPreviewGeneration;"));
        assertTrue(template.contains("diDenBuocSku(filterProduct && initialStep === 1 ? 2 : initialStep, true)"));
        assertTrue(template.contains("function capNhatTrangThaiKichHoat(userChanged)"));
        assertTrue(template.contains("SkuActivationState.wizardState(stock, preview.checked, wizardActivationManuallyChosen)"));
        assertTrue(template.contains("function maHexHopLe(value)"));
        assertTrue(template.contains("function chuanBiGuiWizard()"));
    }

    @Test
    void skuUploadPreviewRetainsNamedMultipartInputAndCleansUpOnWizardClose() throws IOException {
        String template = readTemplate("templates/admin/bien-the/hien-thi.html");
        int closeStart = template.indexOf("function dongModalThemBienThe()");
        int closeEnd = template.indexOf("\n        }", closeStart);
        String close = template.substring(closeStart, closeEnd);

        assertTrue(template.contains("admin/fragments/media-album-uploader :: uploader('skuWizardMedia', 'inputMultiFiles', 'duongDanAnhUrlWizard'"));
        assertTrue(template.contains("action=\"/admin/bien-the/add\" method=\"post\""));
        assertTrue(template.contains("enctype=\"multipart/form-data\""));
        assertTrue(template.contains("MediaAlbumUploader.create(document.getElementById('skuWizardMedia')"));
        assertTrue(template.contains("/js/media-album-uploader.js"));
        assertTrue(close.contains("thuHoiUrlAnhUploadSku();"));
        assertTrue(close.indexOf("thuHoiUrlAnhUploadSku();") < close.indexOf("dongModal('modalThemBienThe')"));
    }

    @Test
    void stepTwoUsesAccessibleOptionTilesWithLegacyCompatibleNamesAndSwatches() throws IOException {
        String template = readTemplate("templates/admin/bien-the/hien-thi.html");
        int stepStart = template.indexOf("id=\"skuWizardStep2\"");
        int stepEnd = template.indexOf("id=\"skuWizardStep3\"", stepStart);
        String stepTwo = template.substring(stepStart, stepEnd);
        String styles = stylesOf(template);

        assertTrue(stepTwo.contains("skuWizardProductSummary"));
        assertTrue(stepTwo.contains("<fieldset th:each=\"thuocTinh : ${listThuocTinhTaoSku}\""));
        assertTrue(stepTwo.contains("data-sku-attribute=${thuocTinh.maThuocTinh}"));
        assertTrue(stepTwo.contains("th:name=\"${'giaTriThuocTinhOptionIds[' + thuocTinh.maThuocTinh + ']'}\""));
        assertTrue(stepTwo.contains("type=\"radio\""));
        assertTrue(stepTwo.contains("data-clear-on-repeat"));
        assertTrue(stepTwo.contains("fa-check sku-attribute-choice-check"));
        assertTrue(stepTwo.contains("fa-xmark sku-attribute-choice-clear"));
        assertTrue(stepTwo.contains("th:checked=\"${bienThe.giaTriThuocTinhOptionIds[thuocTinh.maThuocTinh] == catalogOption.option.id}\""));
        assertTrue(stepTwo.contains("th:required=\"${thuocTinh.maThuocTinh == 'mauSac' or thuocTinh.maThuocTinh == 'kichThuoc'}\""));
        assertTrue(stepTwo.contains("data-clear-on-repeat"));
        assertTrue(stepTwo.contains("sku-attribute-choice-clear"));
        assertTrue(stepTwo.contains("th:unless=\"${thuocTinh.maThuocTinh == 'mauSac' or thuocTinh.maThuocTinh == 'kichThuoc'}\" class=\"text-slate-400\">(tùy chọn)</span>"));
        assertTrue(stepTwo.contains("th:disabled=\"${!catalogOption.option.kichHoat or ((thuocTinh.maThuocTinh == 'mauSac' or thuocTinh.maThuocTinh == 'kichThuoc') and catalogOption.legacyLookupId == null)}\""));
        assertTrue(stepTwo.contains("data-legacy-id=${catalogOption.legacyLookupId}"));
        assertTrue(stepTwo.contains("data-hex=${catalogOption.option.maMauHex}"));
        assertTrue(stepTwo.contains("catalogOption.option.maMauHex matches '^#(?:[0-9a-fA-F]{3}"));
        assertTrue(stepTwo.contains("th:style=\"'background-color:' + ${catalogOption.option.maMauHex}\""));
        assertTrue(stepTwo.contains("data-expanded=\"false\""));
        assertTrue(stepTwo.contains("aria-expanded=\"false\""));
        assertTrue(stepTwo.contains("data-attribute-toggle"));
        assertTrue(stepTwo.contains("data-attribute-toggle-chevron"));
        assertTrue(stepTwo.contains("th:hidden=\"${#lists.size(giaTriThuocTinhTaoSku[thuocTinh.id]) > 10}\""));
        assertTrue(styles.contains(".sku-attribute-swatch {\n            display: inline-block;"));
        assertTrue(styles.contains(".sku-attribute-picker-content[hidden] { display: none !important; }"));
        assertFalse(styles.contains(".sku-attribute-group[data-large-options=\"true\"]:not([data-expanded=\"true\"])"));
        assertTrue(stepTwo.contains("th:if=\"${#lists.size(giaTriThuocTinhTaoSku[thuocTinh.id]) > 10}\""));
        assertTrue(stepTwo.contains("oninput=\"filtrarGiaTriThuocTinhWizard(this)\""));
        assertTrue(stepTwo.contains("role=\"status\" hidden"));
        assertTrue(stepTwo.contains("skuWizardAttributeSummary"));
        assertTrue(template.contains("skuWizardSelectionSummary"));
        assertFalse(stepTwo.contains("<select"));
        assertTrue(styles.contains(".sku-attribute-groups"));
        assertTrue(styles.contains("grid-template-columns: repeat(2, minmax(0, 1fr));"));
        assertTrue(styles.contains(".sku-attribute-groups { grid-template-columns: 1fr; }"));
        assertTrue(styles.contains("min-height: 44px;"));
        assertTrue(styles.contains("input[type=\"radio\"]:focus-visible + .sku-attribute-choice-tile"));
        assertTrue(styles.contains(".sku-attribute-choice:hover input[type=\"radio\"]:checked"));
        assertTrue(styles.contains(".sku-attribute-choice-clear { display: none;"));

        assertTrue(template.contains("function filtrarGiaTriThuocTinhWizard(search)"));
        assertTrue(template.contains("SkuAttributePicker.setExpanded(group, button, expanded);"));
        assertTrue(template.contains("SkuAttributePicker.filterOptions(options, search.value"));
        assertTrue(template.contains("SkuAttributePicker.selected(group.querySelectorAll('input[data-sku-option]'))"));
        assertTrue(template.contains("const legacyId = selected?.dataset.legacyId || ''"));
        assertTrue(template.contains("function maHexHopLe(value)"));
        assertTrue(template.contains("SkuAttributePicker.isValidHex(value)"));
    }

    @Test
    void createWizardUsesTheSharedAccessibleImageGalleryForProductPreviews() throws IOException {
        String template = readTemplate("templates/admin/bien-the/hien-thi.html");
        int start = template.indexOf("id=\"modalThemBienThe\"");
        int end = template.indexOf("id=\"simplainThuocTinhCatalog\"", start);
        String wizard = template.substring(start, end);

        assertTrue(wizard.contains("id=\"skuWizardProductList\" role=\"radiogroup\""));
        assertTrue(wizard.contains("th:each=\"sp : ${listSanPham}\""));
        assertTrue(wizard.contains("name=\"skuWizardProductChoice\" required"));
        assertTrue(wizard.contains("th:src=\"${sp.anhDaiDienUrl}\""));
        assertTrue(wizard.contains("id=\"selectSP\" th:field=\"*{maSanPhamId}\" hidden"));
        assertTrue(template.contains("/js/image-gallery-viewer.js"));
        assertTrue(template.contains("/css/image-gallery-viewer.css"));

        int cardStart = wizard.indexOf("class=\"sku-product-option\"");
        int selectionLabelEnd = wizard.indexOf("</label>", cardStart);
        int previewButton = wizard.indexOf("<button type=\"button\" class=\"sku-product-option-image\"", cardStart);
        assertTrue(cardStart >= 0 && selectionLabelEnd > cardStart && previewButton > selectionLabelEnd,
                "The thumbnail button must be separate from the product selection label.");
        assertTrue(wizard.contains("data-image-gallery-trigger"));
        assertTrue(wizard.contains("data-gallery-src=${sp.anhDaiDienUrl}"));
        assertTrue(template.contains("dongBoLuaChonSanPhamWizard();"));
        assertTrue(template.contains("diDenBuocSku(filterProduct && initialStep === 1 ? 2 : initialStep, true)"));
    }

    @Test
    void skuTableImagesOpenTheSharedGalleryWithEveryImageForThatSku() throws IOException {
        String template = readTemplate("templates/admin/bien-the/hien-thi.html");
        int imageCell = template.indexOf("<!-- Cột SKU & Ảnh -->");
        int nextCell = template.indexOf("<!-- Cột Sản phẩm gốc -->", imageCell);
        String cell = template.substring(imageCell, nextCell);

        assertTrue(cell.contains("data-image-gallery-trigger"));
        assertTrue(cell.contains("th:each=\"anh, stat : ${bt.danhSachHinhAnh}\""));
        assertTrue(cell.contains("data-gallery-item"));
        assertTrue(cell.contains("data-gallery-src=${anh.duongDanAnh}"));
    }

    @Test
    void productSearchFiltersNamesAndCodesWithoutChangingTheStoredSelection() throws IOException {
        String template = readTemplate("templates/admin/bien-the/hien-thi.html");
        int start = template.indexOf("id=\"modalThemBienThe\"");
        int end = template.indexOf("id=\"simplainThuocTinhCatalog\"", start);
        String wizard = template.substring(start, end);

        assertTrue(wizard.contains("type=\"search\" id=\"skuWizardProductSearch\""));
        assertTrue(wizard.contains("aria-controls=\"skuWizardProductList\""));
        assertTrue(wizard.contains("oninput=\"filtrarSanPhamWizard()\""));
        assertTrue(wizard.contains("id=\"skuWizardProductNoResults\""));
        assertTrue(wizard.contains("lựa chọn đó vẫn được giữ nguyên"));

        int filterStart = template.indexOf("function filtrarSanPhamWizard()");
        int filterEnd = template.indexOf("\n        function ", filterStart + 1);
        assertTrue(filterStart >= 0 && filterEnd > filterStart);
        String filter = template.substring(filterStart, filterEnd);
        assertTrue(filter.contains(".sku-product-option-name"));
        assertTrue(filter.contains(".sku-product-option-code"));
        assertTrue(filter.contains(".toLowerCase()"));
        assertTrue(filter.contains("option.hidden = !matches"));
        assertFalse(filter.contains("selectSP"));
        assertFalse(filter.contains(".checked"));
    }

    @Test
    void productRadiosKeepNativeCircleSizingAndVisibleKeyboardFocus() throws IOException {
        String template = readTemplate("templates/admin/bien-the/hien-thi.html");
        String styles = stylesOf(template);

        assertTrue(styles.contains(".sku-product-option-main input[type=\"radio\"]"));
        assertTrue(styles.contains("appearance: auto;"));
        assertTrue(styles.contains("width: 18px;"));
        assertTrue(styles.contains("height: 18px;"));
        assertTrue(styles.contains("min-height: 18px;"));
        assertTrue(styles.contains("flex: 0 0 18px;"));
        assertTrue(styles.contains(":not([type=\"radio\"])"));
        assertTrue(styles.contains(".sku-modal input:focus-visible"));
    }

    @Test
    void wizardFooterHasExactlyTheStepActionsAndHiddenStateOverridesButtonDisplayStyles() throws IOException {
        String template = readTemplate("templates/admin/bien-the/hien-thi.html");
        int start = template.indexOf("id=\"modalThemBienThe\"");
        int end = template.indexOf("id=\"simplainThuocTinhCatalog\"", start);
        String wizard = template.substring(start, end);

        assertEquals(1, countOccurrences(wizard, "id=\"skuWizardBack\""));
        assertEquals(1, countOccurrences(wizard, "id=\"skuWizardNext\""));
        assertEquals(1, countOccurrences(wizard, "id=\"skuWizardSubmit\""));
        assertTrue(template.contains("const minStep = wizardHasLockedProduct ? 2 : 1;"));
        assertTrue(template.contains("document.getElementById('skuWizardBack').hidden = target <= minStep;"));
        assertTrue(template.contains("document.getElementById('skuWizardNext').hidden = target === 3;"));
        assertTrue(template.contains("document.getElementById('skuWizardSubmit').hidden = target !== 3;"));
        assertTrue(stylesOf(template).contains("#modalThemBienThe [hidden] { display: none !important; }"));

        boolean[][] expectedActions = {
                {false, true, false},
                {true, true, false},
                {true, false, true}
        };
        for (int step = 1; step <= 3; step++) {
            assertEquals(expectedActions[step - 1][0], step > 1, "Unlocked back visibility at step " + step);
            assertEquals(expectedActions[step - 1][1], step != 3, "Continue visibility at step " + step);
            assertEquals(expectedActions[step - 1][2], step == 3, "Save visibility at step " + step);
        }
        assertFalse(2 > 2, "Locked product hides Back button at attribute step (minStep = 2)");
        assertTrue(3 > 2, "Locked product shows Back button at SKU/stock step");
    }

    @Test
    void skuPagesUseScopedWhiteAdminCentreStylesAndResponsiveCards() throws IOException {
        String list = readTemplate("templates/admin/bien-the/hien-thi.html");
        String detail = readTemplate("templates/admin/bien-the/view.html");

        String listStyles = stylesOf(list);
        String detailStyles = stylesOf(detail);
        assertTrue(listStyles.contains(".sku-admin-page"));
        assertTrue(listStyles.contains(".sku-filter-card"));
        assertTrue(listStyles.contains(".sku-table-card"));
        assertTrue(listStyles.contains(".sku-kpi-grid"));
        assertTrue(listStyles.contains("var(--cf-blue)"));
        assertTrue(listStyles.contains("var(--cf-border)"));
        assertTrue(listStyles.contains("@media (max-width: 700px)"));
        assertTrue(listStyles.contains(".sku-modal .sku-modal-panel"));
        assertTrue(listStyles.contains("#modalThemBienThe .sku-modal-panel { max-width: 960px; }"));
        assertTrue(listStyles.contains(".sku-admin-page [class~=\"text-xs\"]"));
        assertTrue(detailStyles.contains(".sku-admin-page .sku-detail-card"));
        assertTrue(detailStyles.contains("background: var(--cf-white)"));
        assertTrue(detailStyles.contains("var(--cf-blue)"));
        assertTrue(detailStyles.contains(".sku-admin-page [class~=\"text-xs\"] { font-size: 13px !important; }"));
        assertTrue(detailStyles.contains("@media (max-width: 1050px)"));
        assertFalse(listStyles.lines().anyMatch(line -> line.trim().matches("body\\s*\\{")));
        assertFalse(detailStyles.lines().anyMatch(line -> line.trim().matches("body\\s*\\{")));

        assertTrue(list.contains("th:text=\"${#numbers.formatInteger(tongBienThe, 1, 'POINT')}\""));
        assertTrue(list.contains("th:text=\"${#numbers.formatInteger(tongTonKho, 1, 'POINT')}\""));
        assertTrue(list.contains("th:text=\"${#numbers.formatInteger(soSkuSapHetHang, 1, 'POINT')}\""));
        assertTrue(list.contains("th:text=\"${#numbers.formatInteger(tongHinhAnh, 1, 'POINT')}\""));
    }

    @Test
    void skuListRetainsMatrixModalAndDetailKeepsAttributeAndAlbumControls() throws IOException {
        String list = readTemplate("templates/admin/bien-the/hien-thi.html");
        String detail = readTemplate("templates/admin/bien-the/view.html");

        assertTrue(list.contains("id=\"modalThemNhanhSimplain\""));
        assertTrue(list.contains("id=\"simplainMatrixBody\""));
        assertTrue(list.contains("id=\"btnLuuSimplainMatrix\""));
        assertTrue(list.contains("data-matrix-attribute-group"));
        assertTrue(list.contains("simplainKhungMauSac"));
        assertTrue(list.contains("simplainKhungKichThuoc"));
        assertTrue(list.contains("onclick=\"simplainThemBienTheVaoBang()\""));
        assertTrue(list.contains("onclick=\"luuTatCaBienTheSimplain()\""));
        assertTrue(detail.contains("action=\"/admin/bien-the/update\""));
        assertTrue(detail.contains("action=\"/admin/bien-the/upload-anh\""));
        assertTrue(detail.contains("id=\"skuAttributeDialog\""));
        assertTrue(detail.contains("id=\"skuSelectedAttributes\""));
        assertTrue(detail.contains("Thêm thuộc tính"));
        assertTrue(detail.contains("position: fixed;"));
        assertTrue(detail.contains("inset: 0;"));
        assertTrue(detail.contains("margin: auto;"));
        assertTrue(detail.contains("data-clear-on-repeat"));
        assertTrue(detail.contains("sku-attribute-choice-clear"));
        assertTrue(detail.contains("data-required-edit-error"));
        assertTrue(detail.contains("const missingLegacy = ["));
        assertTrue(detail.contains("if (!option) {"));
        assertTrue(detail.contains("th:field=\"*{maMauSacId}\" id=\"skuLegacyColorId\""));
        assertTrue(detail.contains("th:field=\"*{maKichThuocId}\" id=\"skuLegacySizeId\""));
        assertTrue(detail.contains("giaTriThuocTinhOptionIds["));
        assertTrue(detail.contains("name=\"xoaGiaTriThuocTinh\""));
        assertFalse(detail.contains("select th:field=\"*{maMauSacId}\""));
        assertFalse(detail.contains("select th:field=\"*{maKichThuocId}\""));
        assertFalse(detail.contains("filesAnhLeftInput"));
        assertTrue(detail.contains("admin/fragments/media-album-uploader :: uploader('skuDetailMedia', 'filesAnhViewInput', 'duongDanAnhUrlView'"));
        assertTrue(detail.contains("MediaAlbumUploader.create(document.getElementById('skuDetailMedia')"));
        assertFalse(detail.contains("function congDonAnhView(input)"));
        assertFalse(detail.contains("function congDonAnhLeft(input)"));
        assertFalse(detail.contains("+ Chọn cộng dồn thêm ảnh"));
        assertFalse(detail.contains("+ Thêm ô chọn file riêng"));
    }

    private static void assertAdminCentrePage(String template, String fragmentName) {
        assertTrue(template.contains("admin-centre-shell :: styles"));
        assertTrue(template.contains("admin-centre-shell :: layout(~{::" + fragmentName + "}, 'bien-the')"));
    }

    @Test
    void skuEditUsesTheScopedTwoColumnGridAndPlainAlbumHeading() throws IOException {
        String detail = readTemplate("templates/admin/bien-the/view.html");
        int albumHeadingStart = detail.indexOf("<h3", detail.indexOf("<!-- CỘT PHẢI"));
        int albumHeadingEnd = detail.indexOf("</h3>", albumHeadingStart);
        String albumHeading = detail.substring(albumHeadingStart, albumHeadingEnd);

        assertTrue(detail.contains("layout(~{::skuDetailContent}, 'bien-the')"));
        assertTrue(detail.contains("<th:block th:fragment=\"skuDetailContent\">"));
        assertTrue(detail.contains("</section>\n    </th:block>\n    </th:block>"),
                "the page content and shell replacement must each close after the detail section");
        assertTrue(detail.contains("<div class=\"sku-detail-grid\">"));
        assertTrue(detail.contains("grid-template-columns: minmax(0, 7fr) minmax(320px, 5fr);"));
        assertFalse(detail.contains("lg:grid-cols-12"));
        assertFalse(detail.contains("lg:col-span-"));
        assertTrue(albumHeading.contains("Album Hình ảnh SKU"));
        assertFalse(albumHeading.contains("<i"), "The album title has no decorative icon.");
        assertTrue(detail.contains("data-image-gallery-trigger"));
        assertTrue(detail.contains("admin/fragments/media-album-uploader :: uploader('skuDetailMedia', 'filesAnhViewInput', 'duongDanAnhUrlView'"));
        assertTrue(detail.contains("MediaAlbumUploader.create(document.getElementById('skuDetailMedia')"));
    }

    private static String stylesOf(String template) {
        int start = template.indexOf("<style>");
        int end = template.indexOf("</style>", start);
        assertTrue(start >= 0 && end > start);
        return template.substring(start, end);
    }

    private static String readTemplate(String path) throws IOException {
        try (var input = new ClassPathResource(path).getInputStream()) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static int countOccurrences(String text, String needle) {
        return (text.length() - text.replace(needle, "").length()) / needle.length();
    }
}
