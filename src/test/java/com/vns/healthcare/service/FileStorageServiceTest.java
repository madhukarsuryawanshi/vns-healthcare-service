package com.vns.healthcare.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

class FileStorageServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void storeCustomer_generatedPdfAcceptsBytes() throws Exception {
        FileStorageService storageService = new FileStorageService(
                tempDir.toString(), "database", "", "us-east-1", "", "", "");

        String stored = storageService.storeCustomer(
                17L, "Service Agreement - CUS-17.pdf", new byte[]{1, 2, 3});

        assertTrue(stored.startsWith("db:"));
    }
}
