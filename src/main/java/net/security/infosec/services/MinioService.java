package net.security.infosec.services;

import io.minio.*;
import io.minio.errors.*;
import lombok.extern.slf4j.Slf4j;
import net.security.infosec.utils.InputStreamCollector;
import org.apache.commons.io.FilenameUtils;
import org.apache.commons.io.IOUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.MediaType;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.util.UUID;

@Slf4j
@Service
public class MinioService {
    private final MinioClient minioClient;
    private final String bucket;

    public MinioService(MinioClient minioClient, @Value("${minio.bucket}") String bucket) {
        this.minioClient = minioClient;
        this.bucket = bucket;
    }

    public Mono<InputStreamResource> download(String path) {
        return Mono.fromCallable(() -> {
            InputStream response = minioClient.getObject(GetObjectArgs.builder().bucket(bucket).object(path).build());
            return new InputStreamResource(response);
        }).subscribeOn(Schedulers.boundedElastic());
    }

    public Mono<byte[]> downloadBytes(String objectName) {
        return Mono.fromCallable(() -> {
            try (InputStream stream = minioClient.getObject(GetObjectArgs.builder().bucket(bucket).object(objectName).build())) {
                return IOUtils.toByteArray(stream);
            }
        }).subscribeOn(Schedulers.boundedElastic());
    }

    public Mono<Void> upload(String objectName, byte[] data, String contentType) {
        return Mono.fromCallable(() -> {
            PutObjectArgs args = PutObjectArgs.builder()
                    .bucket(bucket)
                    .object(objectName)
                    .contentType(contentType)
                    .stream(new ByteArrayInputStream(data), data.length, -1)
                    .build();
            minioClient.putObject(args);
            return true;
        }).subscribeOn(Schedulers.boundedElastic()).then();
    }

    public Mono<String> uploadStream(FilePart file, String path) {
        return file.content()
                .subscribeOn(Schedulers.boundedElastic())
                .reduce(new InputStreamCollector(), (collector, dataBuffer) -> collector.collectInputStream(dataBuffer.asInputStream()))
                .flatMap(inputStreamCollector -> {
                    long startMillis = System.currentTimeMillis();
                    String extension = FilenameUtils.getExtension(file.filename());
                    String uid = extension.isEmpty()
                            ? UUID.randomUUID().toString()
                            : UUID.randomUUID() + "." + extension;
                    try {
                        MediaType mediaType = file.headers().getContentType();
                        String type = mediaType != null ? mediaType.toString() : MediaType.APPLICATION_OCTET_STREAM_VALUE;
                        try (InputStream stream = inputStreamCollector.getStream()) {
                            PutObjectArgs args = PutObjectArgs.builder()
                                    .bucket(bucket)
                                    .object(ensureTrailingSlash(path) + uid)
                                    .contentType(type)
                                    .stream(stream, inputStreamCollector.size(), -1)
                                    .build();
                            ObjectWriteResponse response = minioClient.putObject(args);
                            log.info("upload stream execution time {} ms", System.currentTimeMillis() - startMillis);
                            return Mono.just("/" + bucket + ensureLeadingSlash(response.object()));
                        }
                    } catch (Exception e) {
                        log.error("Failed to upload file '{}' to MinIO", file.filename(), e);
                        return Mono.error(e);
                    }
                })
                .log();
    }

    private String ensureTrailingSlash(String path) {
        return path.endsWith("/") ? path : path + "/";
    }

    private String ensureLeadingSlash(String path) {
        return path.startsWith("/") ? path : "/" + path;
    }

    public void deleteFile(String objectName) {
        try {
            minioClient.removeObject(RemoveObjectArgs.builder().bucket(bucket).object(objectName).build());
            log.info("Object '{}' deleted from bucket '{}'", objectName, bucket);
        } catch (ErrorResponseException | InsufficientDataException | InternalException | InvalidKeyException |
                 InvalidResponseException | IOException | NoSuchAlgorithmException | ServerException |
                 XmlParserException e) {
            log.error("Failed to delete object '{}'", objectName, e);
        }
    }
}
