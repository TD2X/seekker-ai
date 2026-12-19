package gr.hua.td2x.seekkerai.document_worker.processing.service;

import gr.hua.td2x.seekkerai.document_worker.storage.port.ObjectStoragePort;

import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;

@Service
public class DocumentDownloadService {

    private final ObjectStoragePort storage;

    public DocumentDownloadService(ObjectStoragePort storage) {
        this.storage = storage;
    }

    public byte[] download(String objectKey) {

        try (InputStream input = storage.get(objectKey)) {

            return input.readAllBytes();

        } catch (IOException e) {

            throw new IllegalStateException(
                    "Could not read PDF from storage: " + objectKey,
                    e
            );
        }
    }
}