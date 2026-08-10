package sv.timdev.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import sv.timdev.entity.ApplicationSetting;
import sv.timdev.entity.User;
import sv.timdev.repository.ApplicationSettingRepository;

@Service
public class ApplicationSettingService {

    private final ApplicationSettingRepository repository;
    private volatile Boolean maintenanceVisibility;

    public ApplicationSettingService(ApplicationSettingRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public ApplicationSetting getSetting() {
        return repository.findFirstByOrderByIdAsc().orElseGet(ApplicationSetting::new);
    }

    @Transactional(readOnly = true)
    public boolean showFatsAndOilMaintenance() {
        Boolean cachedValue = maintenanceVisibility;
        if (cachedValue == null) {
            cachedValue = repository.findFirstByOrderByIdAsc()
                    .map(ApplicationSetting::isShowFatsAndOilMaintenance)
                    .orElse(true);
            maintenanceVisibility = cachedValue;
        }
        return cachedValue;
    }

    @Transactional
    public ApplicationSetting updateShowFatsAndOilMaintenance(boolean show, User admin) {
        ApplicationSetting setting = repository.findFirstByOrderByIdAsc()
                .orElseGet(ApplicationSetting::new);
        setting.setShowFatsAndOilMaintenance(show);
        setting.setUpdatedBy(admin);
        ApplicationSetting savedSetting = repository.save(setting);
        maintenanceVisibility = show;
        return savedSetting;
    }
}
