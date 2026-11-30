package vn.fpoly.simplain.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import vn.fpoly.simplain.entity.ThuocTinhBienThe;
import vn.fpoly.simplain.service.ThuocTinhBienTheService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class ThuocTinhBienTheControllerTest {

    @Mock
    private ThuocTinhBienTheService service;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.standaloneSetup(new ThuocTinhBienTheController(service)).build();
    }

    @Test
    void createAcceptsBlankCodeForServiceGeneration() throws Exception {
        when(service.them(any(ThuocTinhBienThe.class))).thenAnswer(invocation -> {
            ThuocTinhBienThe request = invocation.getArgument(0);
            assertEquals("   ", request.getMaThuocTinh());
            request.setMaThuocTinh("chat_lieu");
            return request;
        });

        mockMvc.perform(post("/admin/thuoc-tinh-bien-the/api")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"maThuocTinh":"   ","tenThuocTinh":"Chất liệu","loaiThuocTinh":"GENERAL"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.maThuocTinh").value("chat_lieu"));

        verify(service).them(any(ThuocTinhBienThe.class));
    }

    @Test
    void updatePassesBlankCodeToServiceForImmutableCodeRejection() throws Exception {
        when(service.sua(eq(7L), any(ThuocTinhBienThe.class)))
                .thenThrow(new IllegalArgumentException("Mã thuộc tính không được để trống khi cập nhật."));

        mockMvc.perform(put("/admin/thuoc-tinh-bien-the/api/7")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"maThuocTinh":"","tenThuocTinh":"Chất liệu","loaiThuocTinh":"GENERAL"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message")
                        .value("Mã thuộc tính không được để trống khi cập nhật."));

        verify(service).sua(eq(7L), any(ThuocTinhBienThe.class));
    }
}
