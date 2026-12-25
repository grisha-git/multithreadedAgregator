package org.example.service;

import org.example.config.PollingProperties.Format;
import org.example.config.PollingProperties.Mode;
import org.example.model.CommonModel;
import org.example.storage.Storage;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;

public class ResultsService {
    private final Map<Format, Storage> storages;
    private final Object fileLock = new Object();

    public ResultsService(Map<Format, Storage> storages) {
        this.storages = Map.copyOf(storages);
    }

    public Writer openWriter(Format format, Path path, Mode mode) {
        return new Writer(storages.get(format), path.toAbsolutePath().normalize(), mode == Mode.CREATE);
    }

    public List<CommonModel> read(Format format, Path path, String source) throws IOException {
        List<CommonModel> records;
        synchronized (fileLock) {
            records = storages.get(format).read(path.toString());
        }
        if (source == null || source.isBlank()) {
            return records;
        }
        return records.stream().filter(record -> source.equalsIgnoreCase(record.getSource())).toList();
    }

    public final class Writer {
        private final Storage storage;
        private final Path destination;
        private boolean createPending;

        private Writer(Storage storage, Path destination, boolean createPending) {
            this.storage = storage;
            this.destination = destination;
            this.createPending = createPending;
        }

        public void save(List<CommonModel> records) throws IOException {
            synchronized (fileLock) {
                if (!createPending && records.isEmpty()) {
                    return;
                }
                Files.createDirectories(destination.getParent());
                Path temporary = Files.createTempFile(destination.getParent(), "polling-", ".tmp");
                try {
                    if (!createPending && Files.exists(destination)) {
                        Files.copy(destination, temporary, StandardCopyOption.REPLACE_EXISTING);
                    }
                    storage.save(records, temporary.toString(), !createPending);
                    try {
                        Files.move(temporary, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                    } catch (AtomicMoveNotSupportedException e) {
                        Files.move(temporary, destination, StandardCopyOption.REPLACE_EXISTING);
                    }
                    createPending = false;
                } finally {
                    Files.deleteIfExists(temporary);
                }
            }
        }
    }
}
