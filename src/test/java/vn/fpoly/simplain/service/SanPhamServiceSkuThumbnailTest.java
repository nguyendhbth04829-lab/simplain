package vn.fpoly.simplain.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import vn.fpoly.simplain.entity.HinhAnh;
import vn.fpoly.simplain.entity.SanPham;
import vn.fpoly.simplain.repository.HinhAnhRepository;
import vn.fpoly.simplain.repository.SanPhamRepository;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SanPhamServiceSkuThumbnailTest {

    @Mock private SanPhamRepository sanPhamRepository;
    @Mock private HinhAnhRepository hinhAnhRepository;
    @InjectMocks private SanPhamService sanPhamService;

    @Test
    void productListUsesProductCoverThenSkuFallbackAndDefaultImage() {
        SanPham withCover = SanPham.builder().id(1L).build();
        SanPham withOnlySkuImage = SanPham.builder().id(2L).build();
        SanPham withoutImages = SanPham.builder().id(3L).build();

        when(sanPhamRepository.findAll()).thenReturn(List.of(withCover, withOnlySkuImage, withoutImages));
        when(hinhAnhRepository.findByMaSanPhamIdInOrderByLaAnhDaiDienDescThuTuAscIdAsc(List.of(1L, 2L, 3L)))
                .thenReturn(List.of(
                        HinhAnh.builder().maSanPhamId(1L).maBienTheId(11L).duongDanAnh("/sku-1.webp").build(),
                        HinhAnh.builder().maSanPhamId(1L).duongDanAnh("/product-1.webp").build(),
                        HinhAnh.builder().maSanPhamId(2L).maBienTheId(22L).duongDanAnh("/sku-2.webp").build()
                ));

        List<SanPham> products = sanPhamService.layTatCaKemAnhDaiDien();

        assertEquals("/product-1.webp", products.get(0).getAnhDaiDienUrl());
        assertEquals("/sku-2.webp", products.get(1).getAnhDaiDienUrl());
        assertEquals(SanPhamService.ANH_MAC_DINH_STOREFRONT, products.get(2).getAnhDaiDienUrl());
    }
}
