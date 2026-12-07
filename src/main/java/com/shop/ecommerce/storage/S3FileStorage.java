package com.shop.ecommerce.storage;

import com.shop.ecommerce.storage.config.StorageProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@Component
@RequiredArgsConstructor
public class S3FileStorage implements FileStorage {

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;
    private final StorageProperties properties;

    @Override
    public void put(String key, byte[] content, String contentType) {
        try {
            s3Client.putObject(
                    request -> request.bucket(properties.bucket()).key(key).contentType(contentType),
                    RequestBody.fromBytes(content));
        } catch (SdkException ex) {
            throw new StorageUnavailableException("Could not store " + key, ex);
        }
    }

    @Override
    public void delete(String key) {
        try {
            s3Client.deleteObject(request -> request.bucket(properties.bucket()).key(key));
        } catch (SdkException ex) {
            throw new StorageUnavailableException("Could not delete " + key, ex);
        }
    }

    @Override
    public String downloadUrl(String key) {
        return s3Presigner.presignGetObject(presign -> presign
                        .signatureDuration(properties.linkLifetime())
                        .getObjectRequest(request -> request.bucket(properties.bucket()).key(key)))
                .url()
                .toString();
    }
}
