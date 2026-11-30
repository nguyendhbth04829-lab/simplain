package vn.fpoly.simplain.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import vn.fpoly.simplain.service.BienTheSanPhamService;
import vn.fpoly.simplain.service.KichThuocService;
import vn.fpoly.simplain.service.MauSacService;
import vn.fpoly.simplain.service.SanPhamService;

import java.util.Map;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class BienTheSkuGenerationControllerTest {

    private final BienTheSanPhamService bienTheService = mock(BienTheSanPhamService.class);
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new BienTheSanPhamController(
                bienTheService, mock(SanPhamService.class), mock(MauSacService.class),
                mock(KichThuocService.class))).build();
    }

    @Test
    void generationApiPassesSelectedCatalogValueIdsToCanonicalService() throws Exception {
        when(bienTheService.sinhMaSkuTheoThuocTinh(
                1L, 2L, 3L, Map.of("fabric", 301L))).thenReturn("SP01-0123456789");
        when(bienTheService.sinhMaVachBarcodeTuDong("SP01-0123456789"))
                .thenReturn("BC-SP01-0123456789");

        mockMvc.perform(get("/admin/bien-the/api/sinh-ma")
                        .param("maSanPhamId", "1")
                        .param("maMauSacId", "2")
                        .param("maKichThuocId", "3")
                        .param("giaTriThuocTinhOptionIds[fabric]", "301"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sku").value("SP01-0123456789"))
                .andExpect(jsonPath("$.barcode").value("BC-SP01-0123456789"));

        verify(bienTheService).sinhMaSkuTheoThuocTinh(1L, 2L, 3L, Map.of("fabric", 301L));
    }
}
