package com.shop.ecommerce.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.shop.ecommerce.storage.config.StorageConfig;
import com.shop.ecommerce.storage.config.StorageProperties;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers(disabledWithoutDocker = true)
class S3FileStorageTest {

    private static final String BUCKET = "product-images";
    private static final String ACCESS_KEY = UUID.randomUUID().toString();
    private static final String SECRET_KEY = UUID.randomUUID().toString();

    @Container
    static final GenericContainer<?> SEAWEEDFS = new GenericContainer<>("chrislusf/seaweedfs:4.56")
            .withEnv("AWS_ACCESS_KEY_ID", ACCESS_KEY)
            .withEnv("AWS_SECRET_ACCESS_KEY", SECRET_KEY)
            .withEnv("S3_BUCKET", BUCKET)
            .withExposedPorts(8333)
            .waitingFor(Wait.forLogMessage(".*Press Ctrl\\+C to stop all components.*", 1));

    private FileStorage storageAt(String endpoint) {
        URI uri = URI.create(endpoint);
        StorageProperties properties = new StorageProperties(
                uri, uri, "us-east-1", BUCKET, ACCESS_KEY, SECRET_KEY, true, Duration.ofMinutes(15));
        StorageConfig config = new StorageConfig();

        return new S3FileStorage(config.s3Client(properties), config.s3Presigner(properties), properties);
    }

    private HttpResponse<byte[]> open(String url) throws Exception {
        return HttpClient.newHttpClient()
                .send(HttpRequest.newBuilder(URI.create(url)).build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    @Test
    void storedFile_opensThroughSignedLink_untilDeleted() throws Exception {
        FileStorage storage = storageAt("http://" + SEAWEEDFS.getHost() + ":" + SEAWEEDFS.getMappedPort(8333));
        String key = "products/1/" + UUID.randomUUID() + ".png";
        byte[] content = {1, 2, 3, 4};

        storage.put(key, content, "image/png");
        String url = storage.downloadUrl(key);
        HttpResponse<byte[]> stored = open(url);

        assertThat(stored.statusCode()).isEqualTo(200);
        assertThat(stored.body()).isEqualTo(content);
        assertThat(stored.headers().firstValue("Content-Type")).hasValue("image/png");

        storage.delete(key);

        assertThat(open(url).statusCode()).isEqualTo(404);
        assertThatCode(() -> storage.delete(key)).doesNotThrowAnyException();
    }

    @Test
    void unsignedLink_isRefused() throws Exception {
        FileStorage storage = storageAt("http://" + SEAWEEDFS.getHost() + ":" + SEAWEEDFS.getMappedPort(8333));
        String key = "products/1/" + UUID.randomUUID() + ".png";

        storage.put(key, new byte[] {1}, "image/png");
        String unsignedUrl = storage.downloadUrl(key).split("\\?")[0];

        assertThat(open(unsignedUrl).statusCode()).isEqualTo(403);
    }

    @Test
    void unreachableStorage_throwsStorageUnavailable() {
        FileStorage storage = storageAt("http://localhost:1");

        assertThatThrownBy(() -> storage.put("products/1/a.png", new byte[] {1}, "image/png"))
                .isInstanceOf(StorageUnavailableException.class);
    }
}
