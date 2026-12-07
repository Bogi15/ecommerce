package com.shop.ecommerce.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.shop.ecommerce.catalog.service.ImageType;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class ImageTypeTest {

    @ParameterizedTest
    @CsvSource({
            "JPEG, ffd8ffe000104a4649460001",
            "PNG, 89504e470d0a1a0a0000000d",
            "WEBP, 524946462400000057454250"})
    void knownSignature_isDetected(ImageType expected, String start) {
        byte[] content = HexFormat.of().parseHex(start + "0102030405");

        assertThat(ImageType.detect(content)).contains(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"just some text in fake.jpg", "%PDF-1.7 document", "RIFF1234WAVEfmt ", "x", ""})
    void otherContent_isNotDetected(String text) {
        assertThat(ImageType.detect(text.getBytes(StandardCharsets.ISO_8859_1))).isEmpty();
    }

    @Test
    void cutOffSignature_isNotDetected() {
        assertThat(ImageType.detect(HexFormat.of().parseHex("ffd8"))).isEmpty();
    }
}
