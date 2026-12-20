package com.jobtrack.resume.service;

public interface FileStorage {

    String store(long userId, byte[] content);

    void delete(String storageKey);

    void deleteAllForUser(long userId);
}
