package com.shop.ecommerce.catalog.service;

import java.util.HexFormat;
import java.util.Optional;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ImageType {

    JPEG("image/jpeg", "jpg"),
    PNG("image/png", "png"),
    WEBP("image/webp", "webp");

    private static final int SIGNATURE_LENGTH = 12;

    private final String contentType;
    private final String extension;

    public static Optional<ImageType> detect(byte[] content) {
        String start = HexFormat.of().formatHex(content, 0, Math.min(content.length, SIGNATURE_LENGTH));

        if (start.startsWith("ffd8ff")) {
            return Optional.of(JPEG);
        }

        if (start.startsWith("89504e470d0a1a0a")) {
            return Optional.of(PNG);
        }

        if (start.startsWith("52494646") && start.startsWith("57454250", 16)) {
            return Optional.of(WEBP);
        }

        return Optional.empty();
    }
}
