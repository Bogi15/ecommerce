package com.shop.ecommerce.catalog.dto;

import com.shop.ecommerce.catalog.entity.ProductImage;
import java.time.Instant;

public record ProductImageResponse(
        Long id,
        String url,
        String contentType,
        long sizeBytes,
        int position,
        boolean main,
        Instant createdAt) {

    public static ProductImageResponse from(ProductImage image, String url) {
        return new ProductImageResponse(
                image.getId(),
                url,
                image.getContentType(),
                image.getSizeBytes(),
                image.getPosition(),
                image.getPosition() == 1,
                image.getCreatedAt());
    }
}
