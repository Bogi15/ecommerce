package com.shop.ecommerce.catalog.repository;

import com.shop.ecommerce.catalog.entity.ProductImage;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductImageRepository extends JpaRepository<ProductImage, Long> {

    int countByProductId(Long productId);

    List<ProductImage> findByProductIdOrderByPosition(Long productId);

    List<ProductImage> findByProductIdInAndPosition(Collection<Long> productIds, int position);
}
