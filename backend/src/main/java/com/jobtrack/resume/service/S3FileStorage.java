package com.jobtrack.resume.service;

import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.ListObjectsV2Request;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.ServerSideEncryption;

/** S3 adapter for prod. ECS task credentials come from the task role; no AWS key is read from env. */
@Component
@Profile("prod")
public class S3FileStorage implements FileStorage, AutoCloseable {
    private final S3Client s3;
    private final String bucket;

    public S3FileStorage(@Value("${app.resume.storage.s3-bucket}") String bucket,
                         @Value("${app.resume.storage.region}") String region) {
        this.bucket = bucket;
        this.s3 = S3Client.builder().region(Region.of(region)).build();
    }

    @Override
    public String store(long userId, byte[] content) {
        String key = userId + "/" + UUID.randomUUID() + ".pdf";
        s3.putObject(PutObjectRequest.builder().bucket(bucket).key(key).contentType("application/pdf")
                        .serverSideEncryption(ServerSideEncryption.AES256).build(), RequestBody.fromBytes(content));
        return key;
    }

    @Override
    public void delete(String storageKey) {
        validateKey(storageKey);
        s3.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(storageKey).build());
    }

    @Override
    public void deleteAllForUser(long userId) {
        String prefix = userId + "/";
        s3.listObjectsV2Paginator(ListObjectsV2Request.builder().bucket(bucket).prefix(prefix).build())
                .contents().forEach(object -> s3.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(object.key()).build()));
    }

    private static void validateKey(String key) {
        if (key == null || !key.matches("\\d+/[0-9a-fA-F-]{36}\\.pdf")) throw new IllegalArgumentException("Invalid resume storage key");
    }

    @Override public void close() { s3.close(); }
}
