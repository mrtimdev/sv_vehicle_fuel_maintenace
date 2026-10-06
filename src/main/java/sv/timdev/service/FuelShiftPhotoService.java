package sv.timdev.service;

import java.io.IOException;
import java.util.*;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.*;
import org.springframework.web.multipart.MultipartFile;
import lombok.RequiredArgsConstructor;
import sv.timdev.entity.FuelShiftMeter;

/** Validated private reference photos with transaction-aware file cleanup. */
@Service
@RequiredArgsConstructor
public class FuelShiftPhotoService {
    private final DeliveryOrderAttachmentStorage storage;
    private final MessageSource messages;

    public long maxFileSize() {
        return storage.maxFileSize();
    }

    public void attach(List<FuelShiftMeter> meters, List<MultipartFile> photos, boolean opening, boolean allowed) {
        if (photos == null || photos.stream().allMatch(p -> p == null || p.isEmpty()))
            return;
        if (!allowed)
            throw error("fuel_shift.photo.not_allowed");
        if (photos.size() > meters.size())
            throw error("fuel_shift.photo.too_many");
        for (int i = 0; i < photos.size(); i++) {
            var photo = photos.get(i);
            if (photo == null || photo.isEmpty())
                continue;
            var file = storeReference(photo);
            var meter = meters.get(i);
            if (opening) {
                meter.setOpeningPhotoKey(file.key());
                meter.setOpeningPhotoName(file.name());
            } else {
                meter.setClosingPhotoKey(file.key());
                meter.setClosingPhotoName(file.name());
            }
        }
    }

    public DeliveryOrderAttachmentStorage.StoredFile storeReference(MultipartFile photo) {
        String name = photo.getOriginalFilename();
        if (name == null || !name.toLowerCase(Locale.ROOT).matches(".*\\.(jpe?g|png)$"))
            throw error("fuel_shift.photo.formats");
        if (photo.getSize() > maxFileSize())
            throw error("fuel_shift.photo.size", maxFileSize() / 1024 / 1024);
        DeliveryOrderAttachmentStorage.StoredFile file;
        try {
            file = storage.store(photo);
        } catch (IllegalArgumentException invalid) {
            throw error("fuel_shift.photo.invalid");
        } catch (IOException failed) {
            throw error("fuel_shift.photo.failed");
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED)
                    storage.delete(file.key());
            }
        });
        return file;
    }

    public void deleteAfterCommit(String key) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                storage.delete(key);
            }
        });
    }

    private IllegalArgumentException error(String key, Object... args) {
        return new IllegalArgumentException(messages.getMessage(key, args, LocaleContextHolder.getLocale()));
    }

    public byte[] read(String key) throws IOException {
        return storage.read(key);
    }
}
