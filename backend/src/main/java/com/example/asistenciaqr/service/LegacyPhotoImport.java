package com.example.asistenciaqr.service;

import com.example.asistenciaqr.repository.jdbc.JdbcWorkers;
import com.example.asistenciaqr.storage.ProfilePhotos;
import java.util.UUID;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@ConditionalOnProperty(name = "PROFILE_IMPORT_LEGACY", havingValue = "true")
public class LegacyPhotoImport implements ApplicationRunner {
    private final JdbcWorkers workers;
    private final ProfilePhotos photos;

    public LegacyPhotoImport(JdbcWorkers workers, ProfilePhotos photos) {
        this.workers = workers;
        this.photos = photos;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        int imported = 0;
        for (UUID id : workers.legacyPhotoIds()) {
            byte[] jpeg = photos.normalize(photos.readLegacy(id));
            imported += workers.backfillPhoto(id, jpeg);
        }
        LoggerFactory.getLogger(LegacyPhotoImport.class).info("Fotos incorporadas a PostgreSQL: {}", imported);
    }
}
