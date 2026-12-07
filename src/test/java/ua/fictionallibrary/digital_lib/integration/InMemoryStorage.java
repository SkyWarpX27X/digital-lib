package ua.fictionallibrary.digital_lib.integration;

import ua.fictionallibrary.digital_lib.filestorage.FileStorageService;
import ua.fictionallibrary.digital_lib.filestorage.StoredObject;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

class InMemoryStorage {
    static Map<String, byte[]> wire(FileStorageService storage) {
        Map<String, byte[]> files = new ConcurrentHashMap<>();
        doAnswer(inv -> {
            files.put(inv.getArgument(0), inv.<InputStream>getArgument(1).readAllBytes());
            return null;
        }).when(storage).store(anyString(), any(), anyLong(), any());
        when(storage.load(anyString())).thenAnswer(inv -> {
            byte[] data = files.get(inv.<String>getArgument(0));
            if (data == null) throw new IllegalStateException("No object " + inv.getArgument(0));
            return new ByteArrayInputStream(data);
        });
        doAnswer(inv -> files.remove(inv.<String>getArgument(0))).when(storage).delete(anyString());
        when(storage.exists(anyString())).thenAnswer(inv -> files.containsKey(inv.<String>getArgument(0)));
        when(storage.list(anyString())).thenAnswer(inv -> files.keySet().stream()
                .filter(k -> k.startsWith(inv.getArgument(0)))
                .map(k -> new StoredObject(k, Instant.now()))
                .toList());
        return files;
    }
}
