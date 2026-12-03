package com.shop.ecommerce.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.shop.ecommerce.catalog.dto.ProductImageResponse;
import com.shop.ecommerce.catalog.entity.Product;
import com.shop.ecommerce.catalog.entity.ProductImage;
import com.shop.ecommerce.catalog.repository.ProductImageRepository;
import com.shop.ecommerce.catalog.repository.ProductRepository;
import com.shop.ecommerce.catalog.service.ProductImageService;
import com.shop.ecommerce.common.exception.BusinessRuleException;
import com.shop.ecommerce.common.exception.NotFoundException;
import com.shop.ecommerce.storage.FileStorage;
import com.shop.ecommerce.storage.StorageUnavailableException;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@ExtendWith(MockitoExtension.class)
class ProductImageServiceTest {

    private static final int MAX_SIZE_BYTES = 100;
    private static final int MAX_PER_PRODUCT = 8;
    private static final byte[] PNG = HexFormat.of().parseHex("89504e470d0a1a0a0000000d");

    @Mock
    ProductRepository productRepository;

    @Mock
    ProductImageRepository productImageRepository;

    @Mock
    FileStorage fileStorage;

    ProductImageService productImageService;

    @BeforeEach
    void setUp() {
        productImageService = new ProductImageService(
                productRepository, productImageRepository, fileStorage, MAX_SIZE_BYTES, MAX_PER_PRODUCT);
    }

    private void productExists(boolean active) {
        Product product = new Product();
        product.setId(1L);
        product.setActive(active);
        when(productRepository.findById(1L)).thenReturn(Optional.of(product));
    }

    private ProductImage image(Long id, int position) {
        ProductImage image = new ProductImage();
        image.setId(id);
        image.setObjectKey("key-" + id);
        image.setPosition(position);
        return image;
    }

    private void verifyNothingStored() {
        verify(fileStorage, never()).put(anyString(), any(), anyString());
        verify(productImageRepository, never()).saveAndFlush(any());
    }

    @Test
    void upload_storesFileUnderGeneratedKey_andAddsItLast() {
        productExists(true);
        when(productImageRepository.countByProductId(1L)).thenReturn(2);
        when(fileStorage.downloadUrl(anyString())).thenReturn("link");

        ProductImageResponse response = productImageService.upload(1L, PNG);

        ArgumentCaptor<ProductImage> saved = ArgumentCaptor.forClass(ProductImage.class);
        verify(productImageRepository).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getObjectKey()).matches("products/1/[0-9a-f-]{36}\\.png");
        verify(fileStorage).put(saved.getValue().getObjectKey(), PNG, "image/png");
        assertThat(response.position()).isEqualTo(3);
        assertThat(response.main()).isFalse();
        assertThat(response.sizeBytes()).isEqualTo(PNG.length);
        assertThat(response.url()).isEqualTo("link");
    }

    @Test
    void upload_unknownProduct_isNotFound() {
        when(productRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> productImageService.upload(1L, PNG)).isInstanceOf(NotFoundException.class);
        verifyNothingStored();
    }

    @Test
    void upload_inactiveProduct_isNotFound() {
        productExists(false);

        assertThatThrownBy(() -> productImageService.upload(1L, PNG)).isInstanceOf(NotFoundException.class);
        verifyNothingStored();
    }

    @Test
    void upload_emptyFile_isRejected() {
        productExists(true);

        assertThatThrownBy(() -> productImageService.upload(1L, new byte[0]))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Image file is empty");
        verifyNothingStored();
    }

    @Test
    void upload_tooLargeFile_isRejected() {
        productExists(true);

        assertThatThrownBy(() -> productImageService.upload(1L, Arrays.copyOf(PNG, MAX_SIZE_BYTES + 1)))
                .isInstanceOf(MaxUploadSizeExceededException.class);
        verifyNothingStored();
    }

    @Test
    void upload_fileThatIsNotAnImage_isRejected() {
        productExists(true);

        assertThatThrownBy(() -> productImageService.upload(1L, "not an image".getBytes()))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Only JPEG, PNG or WebP images are allowed");
        verifyNothingStored();
    }

    @Test
    void upload_aboveImageLimit_isRejected() {
        productExists(true);
        when(productImageRepository.countByProductId(1L)).thenReturn(MAX_PER_PRODUCT);

        assertThatThrownBy(() -> productImageService.upload(1L, PNG))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("A product can have at most 8 images");
        verifyNothingStored();
    }

    @Test
    void upload_storageUnavailable_savesNothing() {
        productExists(true);
        doThrow(new StorageUnavailableException("down", null)).when(fileStorage).put(anyString(), any(), anyString());

        assertThatThrownBy(() -> productImageService.upload(1L, PNG)).isInstanceOf(StorageUnavailableException.class);
        verify(productImageRepository, never()).saveAndFlush(any());
    }

    @Test
    void upload_recordNotSaved_deletesStoredFile() {
        productExists(true);
        when(productImageRepository.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("failed"));

        assertThatThrownBy(() -> productImageService.upload(1L, PNG))
                .isInstanceOf(DataIntegrityViolationException.class);

        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        verify(fileStorage).put(key.capture(), eq(PNG), eq("image/png"));
        verify(fileStorage).delete(key.getValue());
    }

    @Test
    void makeMain_movesImageFirst_andKeepsOrderOfOthers() {
        when(productImageRepository.findByProductIdOrderByPosition(1L))
                .thenReturn(List.of(image(1L, 1), image(2L, 2), image(3L, 3)));

        List<ProductImageResponse> images = productImageService.makeMain(1L, 3L);

        assertThat(images).extracting(ProductImageResponse::id).containsExactly(3L, 1L, 2L);
        assertThat(images).extracting(ProductImageResponse::position).containsExactly(1, 2, 3);
        assertThat(images).extracting(ProductImageResponse::main).containsExactly(true, false, false);
    }

    @Test
    void makeMain_imageOfAnotherProduct_isNotFound() {
        when(productImageRepository.findByProductIdOrderByPosition(1L)).thenReturn(List.of(image(1L, 1)));

        assertThatThrownBy(() -> productImageService.makeMain(1L, 9L))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Image not found: 9");
    }

    @Test
    void remove_mainImage_makesNextOneMain_andDeletesFileLast() {
        ProductImage first = image(1L, 1);
        ProductImage second = image(2L, 2);
        ProductImage third = image(3L, 3);
        when(productImageRepository.findByProductIdOrderByPosition(1L)).thenReturn(List.of(first, second, third));

        productImageService.remove(1L, 1L);

        assertThat(second.getPosition()).isEqualTo(1);
        assertThat(third.getPosition()).isEqualTo(2);
        InOrder order = inOrder(productImageRepository, fileStorage);
        order.verify(productImageRepository).delete(first);
        order.verify(productImageRepository).flush();
        order.verify(fileStorage).delete("key-1");
    }

    @Test
    void remove_storageUnavailable_passesErrorOn() {
        when(productImageRepository.findByProductIdOrderByPosition(1L)).thenReturn(List.of(image(1L, 1)));
        doThrow(new StorageUnavailableException("down", null)).when(fileStorage).delete("key-1");

        assertThatThrownBy(() -> productImageService.remove(1L, 1L)).isInstanceOf(StorageUnavailableException.class);
    }
}
