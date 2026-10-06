package sv.timdev.service;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import sv.timdev.entity.*;
import sv.timdev.repository.*;

@Service
@RequiredArgsConstructor
public class FuelCabinetService {
    private final FuelCabinetRepository cabinets;
    private final FuelShiftStationRepository stations;
    private final FuelShiftCabinetLeaseRepository leases;
    private final FuelShiftPhotoService photos;
    private final AuditLogService audit;
    private final MessageSource messages;

    @Transactional(readOnly = true)
    public List<FuelCabinet> all() {
        return cabinets.findAllByOrderByIdAsc();
    }

    @Transactional(readOnly = true)
    public FuelCabinet find(Integer id) {
        return cabinets.findById(id).orElseThrow(() -> error("fuel_cabinet.not_found"));
    }

    public long maxPhotoBytes() {
        return photos.maxFileSize();
    }

    @Transactional
    public FuelCabinet save(Integer id, String name, MultipartFile image, boolean removeImage, User admin) {
        stations.lockStation().orElseThrow();
        String clean = name == null ? "" : name.strip();
        if (clean.isEmpty() || clean.length() > 120)
            throw error("fuel_cabinet.invalid_name");
        if (cabinets.existsByNameIgnoreCaseAndIdNot(clean, id == null ? 0 : id))
            throw error("fuel_cabinet.duplicate");
        FuelCabinet cabinet = id == null ? new FuelCabinet() : find(id);
        String before = id == null ? null : snapshot(cabinet);
        if (id == null)
            cabinet.setId(cabinets.findFirstByOrderByIdDesc().map(c -> Math.addExact(c.getId(), 1)).orElse(1));
        String oldKey = cabinet.getImageKey();
        cabinet.setName(clean);
        if (image != null && !image.isEmpty()) {
            var stored = photos.storeReference(image);
            cabinet.setImageKey(stored.key());
            cabinet.setImageName(stored.name());
        } else if (removeImage) {
            cabinet.setImageKey(null);
            cabinet.setImageName(null);
        }
        cabinets.saveAndFlush(cabinet);
        if (!leases.existsById(cabinet.getId())) {
            var lease = new FuelShiftCabinetLease();
            lease.setCabinetNo(cabinet.getId());
            leases.save(lease);
        }
        if (oldKey != null && !oldKey.equals(cabinet.getImageKey()))
            photos.deleteAfterCommit(oldKey);
        audit.log(id == null ? "CREATE" : "UPDATE", "FuelCabinet", cabinet.getId().longValue(), before,
                snapshot(cabinet), admin.getUsername(), null, null, "Fuel cabinet name and image saved");
        return cabinet;
    }

    private String snapshot(FuelCabinet cabinet) {
        return "name=" + cabinet.getName() + ",image=" + cabinet.getImageKey();
    }

    private IllegalArgumentException error(String key) {
        return new IllegalArgumentException(messages.getMessage(key, null, LocaleContextHolder.getLocale()));
    }
}
