package com.shop.ecommerce.catalog.service;

import com.shop.ecommerce.catalog.dto.ProductImageResponse;
import com.shop.ecommerce.catalog.entity.Product;
import com.shop.ecommerce.catalog.entity.ProductImage;
import com.shop.ecommerce.catalog.repository.ProductImageRepository;
import com.shop.ecommerce.catalog.repository.ProductRepository;
import com.shop.ecommerce.common.exception.BusinessRuleException;
import com.shop.ecommerce.common.exception.NotFoundException;
import com.shop.ecommerce.storage.FileStorage;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

@Service
public class ProductImageService {

    private static final int MAIN_POSITION = 1;

    private final ProductRepository productRepository;
    private final ProductImageRepository productImageRepository;
    private final FileStorage fileStorage;
    private final long maxSizeBytes;
    private final int maxPerProduct;

    public ProductImageService(
            ProductRepository productRepository,
            ProductImageRepository productImageRepository,
            FileStorage fileStorage,
            @Value("${app.images.max-size-bytes}") long maxSizeBytes,
            @Value("${app.images.max-per-product}") int maxPerProduct) {
        this.productRepository = productRepository;
        this.productImageRepository = productImageRepository;
        this.fileStorage = fileStorage;
        this.maxSizeBytes = maxSizeBytes;
        this.maxPerProduct = maxPerProduct;
    }

    @Transactional
    public ProductImageResponse upload(Long productId, byte[] content) {
        Product product = findActiveProduct(productId);

        ImageType type = validate(content);
        int count = productImageRepository.countByProductId(productId);
        if (count >= maxPerProduct) {
            throw new BusinessRuleException("A product can have at most " + maxPerProduct + " images");
        }

        ProductImage image = new ProductImage();
        image.setProduct(product);
        image.setObjectKey("products/" + productId + "/" + UUID.randomUUID() + "." + type.getExtension());
        image.setContentType(type.getContentType());
        image.setSizeBytes(content.length);
        image.setPosition(count + 1);

        fileStorage.put(image.getObjectKey(), content, image.getContentType());
        saveOrDeleteFile(image);

        return toResponse(image);
    }

    @Transactional(readOnly = true)
    public List<ProductImageResponse> list(Long productId) {
        findActiveProduct(productId);

        return toResponses(productImageRepository.findByProductIdOrderByPosition(productId));
    }

    @Transactional
    public List<ProductImageResponse> makeMain(Long productId, Long imageId) {
        List<ProductImage> images = new ArrayList<>(productImageRepository.findByProductIdOrderByPosition(productId));
        ProductImage image = findImage(images, imageId);

        images.remove(image);
        images.addFirst(image);
        renumber(images);

        return toResponses(images);
    }

    @Transactional
    public void remove(Long productId, Long imageId) {
        List<ProductImage> images = new ArrayList<>(productImageRepository.findByProductIdOrderByPosition(productId));
        ProductImage image = findImage(images, imageId);

        images.remove(image);
        renumber(images);
        productImageRepository.delete(image);
        productImageRepository.flush();

        fileStorage.delete(image.getObjectKey());
    }

    @Transactional(readOnly = true)
    public Map<Long, String> mainImageUrls(Collection<Long> productIds) {
        return productImageRepository.findByProductIdInAndPosition(productIds, MAIN_POSITION).stream()
                .collect(Collectors.toMap(
                        image -> image.getProduct().getId(),
                        image -> fileStorage.downloadUrl(image.getObjectKey())));
    }

    private Product findActiveProduct(Long productId) {
        return productRepository.findById(productId)
                .filter(Product::isActive)
                .orElseThrow(() -> new NotFoundException("Product not found: " + productId));
    }

    private ImageType validate(byte[] content) {
        if (content.length == 0) {
            throw new BusinessRuleException("Image file is empty");
        }

        if (content.length > maxSizeBytes) {
            throw new MaxUploadSizeExceededException(maxSizeBytes);
        }

        return ImageType.detect(content)
                .orElseThrow(() -> new BusinessRuleException("Only JPEG, PNG or WebP images are allowed"));
    }

    private void saveOrDeleteFile(ProductImage image) {
        try {
            productImageRepository.saveAndFlush(image);
        } catch (RuntimeException ex) {
            fileStorage.delete(image.getObjectKey());
            throw ex;
        }
    }

    private ProductImage findImage(List<ProductImage> images, Long imageId) {
        return images.stream()
                .filter(image -> image.getId().equals(imageId))
                .findFirst()
                .orElseThrow(() -> new NotFoundException("Image not found: " + imageId));
    }

    private void renumber(List<ProductImage> images) {
        for (int i = 0; i < images.size(); i++) {
            images.get(i).setPosition(i + 1);
        }
    }

    private List<ProductImageResponse> toResponses(List<ProductImage> images) {
        return images.stream().map(this::toResponse).toList();
    }

    private ProductImageResponse toResponse(ProductImage image) {
        return ProductImageResponse.from(image, fileStorage.downloadUrl(image.getObjectKey()));
    }
}
