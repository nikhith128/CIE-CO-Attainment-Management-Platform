package com.cie.attainment.storage;

/** Abstraction over object/file storage outside the web root (`AGENTS.md` §6.1, §14). */
public interface ObjectStorage {

    record StoredObject(String storageKey, String sha256Hex, long sizeBytes) {
    }

    StoredObject store(String storageKey, byte[] content);

    byte[] load(String storageKey);

    boolean exists(String storageKey);

    void delete(String storageKey);
}
