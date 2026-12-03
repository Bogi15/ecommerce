package com.shop.ecommerce.catalog.controller;

import com.shop.ecommerce.catalog.dto.ProductImageResponse;
import com.shop.ecommerce.catalog.service.ProductImageService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "Product images")
@RestController
@RequestMapping("/api/products/{productId}/images")
@RequiredArgsConstructor
public class ProductImageController {

    private static final String ADMIN_ONLY = "Requires the ADMIN role.";

    private final ProductImageService productImageService;

    @Operation(summary = "List a product's images in order")
    @SecurityRequirements
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "404", description = "Product not found")
    @GetMapping
    public List<ProductImageResponse> list(@PathVariable Long productId) {
        return productImageService.list(productId);
    }

    @Operation(summary = "Upload a product image",
            description = ADMIN_ONLY + " JPEG, PNG or WebP, at most 5 MB. The first image is the main one.")
    @ApiResponse(responseCode = "403", description = "Not an admin")
    @ApiResponse(responseCode = "404", description = "Product not found")
    @ApiResponse(responseCode = "413", description = "Image is larger than 5 MB")
    @ApiResponse(responseCode = "422", description = "Empty file, not an allowed image type, or too many images")
    @ApiResponse(responseCode = "503", description = "Image storage is unavailable")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ProductImageResponse upload(@PathVariable Long productId, @RequestPart("file") MultipartFile file)
            throws IOException {
        return productImageService.upload(productId, file.getBytes());
    }

    @Operation(summary = "Make an image the main one", description = ADMIN_ONLY)
    @ApiResponse(responseCode = "200", description = "OK")
    @ApiResponse(responseCode = "403", description = "Not an admin")
    @ApiResponse(responseCode = "404", description = "Image not found")
    @PutMapping("/{imageId}/main")
    public List<ProductImageResponse> makeMain(@PathVariable Long productId, @PathVariable Long imageId) {
        return productImageService.makeMain(productId, imageId);
    }

    @Operation(summary = "Remove a product image", description = ADMIN_ONLY)
    @ApiResponse(responseCode = "403", description = "Not an admin")
    @ApiResponse(responseCode = "404", description = "Image not found")
    @ApiResponse(responseCode = "503", description = "Image storage is unavailable")
    @DeleteMapping("/{imageId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable Long productId, @PathVariable Long imageId) {
        productImageService.remove(productId, imageId);
    }
}
