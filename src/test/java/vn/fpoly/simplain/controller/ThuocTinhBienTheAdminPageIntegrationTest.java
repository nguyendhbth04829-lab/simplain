package vn.fpoly.simplain.controller;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import vn.fpoly.simplain.config.AdminMockMvcTestConfiguration;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = "spring.jpa.hibernate.ddl-auto=none")
@AutoConfigureMockMvc
@Import(AdminMockMvcTestConfiguration.class)
class ThuocTinhBienTheAdminPageIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void definitionTabAndValuesTabRenderInTheAdminCenterShell() throws Exception {
        String definitionPage = mockMvc.perform(get("/admin/thuoc-tinh-bien-the"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/thuoc-tinh-bien-the/index"))
                .andReturn().getResponse().getContentAsString();
        assertTrue(definitionPage.contains("Thuộc tính biến thể"));
        assertTrue(definitionPage.contains("Lưu thứ tự"));
        assertFalse(definitionPage.contains("id=\"attributeListTitle\""));
        assertFalse(definitionPage.contains(">Danh sách thuộc tính <span"));
        assertTrue(definitionPage.contains(
                "data-values-link href=\"/admin/thuoc-tinh-bien-the?tab=values&amp;thuocTinhId="));
        assertTrue(definitionPage.contains("class=\"attribute-drag-indicator\" aria-hidden=\"true\">⠿</span>"));
        assertFalse(definitionPage.contains("draggable=\"true\""));
        assertTrue(definitionPage.contains(".attribute-sort-row{cursor:pointer}"));
        assertTrue(definitionPage.contains("list.addEventListener(\"pointerdown\""));
        assertTrue(definitionPage.contains("list.addEventListener(\"pointermove\""));
        assertTrue(definitionPage.contains(".attribute-name{display:block;font-weight:650}"));
        assertTrue(definitionPage.contains(".attribute-code{display:block;"));
        assertTrue(definitionPage.contains("data-collapsible-nav=\"suppliers\""));
        assertTrue(definitionPage.contains("aria-controls=\"supplierNavItems\""));
        assertTrue(definitionPage.contains("id=\"supplierNavItems\" hidden"));
        assertTrue(definitionPage.contains("data-collapsible-nav=\"goods\""));
        assertTrue(definitionPage.contains("id=\"goodsNavItems\" hidden"));
        assertTrue(definitionPage.contains("const storageKey = `simplain-admin-nav-${group.dataset.collapsibleNav}`;"));
        assertTrue(definitionPage.contains("<a href=\"/admin/nhan-vien\""));

        int supplierPanelStart = definitionPage.indexOf("id=\"supplierNavItems\" hidden");
        int supplierPanelEnd = definitionPage.indexOf("</div>", supplierPanelStart);
        assertTrue(supplierPanelStart >= 0 && supplierPanelEnd > supplierPanelStart);
        String supplierPanel = definitionPage.substring(supplierPanelStart, supplierPanelEnd);
        assertTrue(supplierPanel.contains("/admin/nha-cung-cap"));
        assertTrue(supplierPanel.contains("/admin/lich-su-bao-gia"));
        assertFalse(supplierPanel.contains("/admin/bien-the/hien-thi"));
        assertFalse(supplierPanel.contains("/admin/thuoc-tinh-bien-the"));
        assertFalse(supplierPanel.contains("/admin/san-pham/hien-thi"));

        int goodsPanelStart = definitionPage.indexOf("id=\"goodsNavItems\" hidden");
        int goodsPanelEnd = definitionPage.indexOf("</div>", goodsPanelStart);
        assertTrue(goodsPanelStart >= 0 && goodsPanelEnd > goodsPanelStart);
        String goodsPanel = definitionPage.substring(goodsPanelStart, goodsPanelEnd);
        assertTrue(goodsPanel.contains("/admin/bien-the/hien-thi"));
        assertTrue(goodsPanel.contains("/admin/thuoc-tinh-bien-the"));
        assertTrue(goodsPanel.contains("/admin/san-pham/hien-thi"));

        mockMvc.perform(get("/admin/thuoc-tinh-bien-the").param("tab", "values"))
                .andExpect(status().isOk())
                .andExpect(view().name("admin/thuoc-tinh-bien-the/index"))
                .andExpect(content().string(containsString("Giá trị thuộc tính")))
                .andExpect(content().string(containsString("Bộ lọc giá trị")))
                .andExpect(content().string(not(containsString("id=\"valueListTitle\""))))
                .andExpect(content().string(not(containsString("Danh sách giá trị"))))
                .andExpect(content().string(containsString("type=\"color\"")))
                .andExpect(content().string(not(containsString("valueColorPreview"))))
                .andExpect(content().string(not(containsString("attribute-color-preview"))))
                .andExpect(content().string(containsString("attribute-color-swatch")))
                .andExpect(content().string(containsString("SKU đang sử dụng")))
                .andExpect(content().string(containsString("Đang hiển thị")))
                .andExpect(content().string(not(containsString("attribute-card-head"))));
    }
}
