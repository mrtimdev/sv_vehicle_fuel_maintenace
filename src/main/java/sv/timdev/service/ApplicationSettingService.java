package sv.timdev.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import sv.timdev.entity.ApplicationSetting;
import sv.timdev.entity.User;
import sv.timdev.repository.ApplicationSettingRepository;

@Service
public class ApplicationSettingService {

    private final ApplicationSettingRepository repository;
    @org.springframework.beans.factory.annotation.Autowired
    private AuditLogService auditLogService;

    public ApplicationSettingService(ApplicationSettingRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public ApplicationSetting getSetting() {
        return repository.findFirstByOrderByIdAsc().orElseGet(ApplicationSetting::new);
    }

    @Transactional(readOnly = true)
    public int arrivalReminderMinutes() {
        return Math.max(1, getSetting().getArrivalReminderMinutes());
    }

    @Transactional(readOnly = true)
    public boolean showFatsAndOilMaintenance() {
        return repository.findFirstByOrderByIdAsc().map(ApplicationSetting::isShowFatsAndOilMaintenance).orElse(true);
    }

    @Transactional(readOnly=true)
    public boolean allowTruckMaintenanceStatus(){return getSetting().isAllowTruckMaintenanceStatus();}
    @Transactional
    public void updateTruckMaintenanceStatus(boolean allowed,User admin){
        var setting=getSetting();
        if(setting.getId()==null){setting.setAllowTruckMaintenanceStatus(allowed);setting.setUpdatedBy(admin);repository.save(setting);}
        else requireUpdated(repository.updateTruckMaintenanceStatus(setting.getId(),allowed,admin,now()));
    }

    @Transactional
    public ApplicationSetting updateShowFatsAndOilMaintenance(boolean show, User admin) {
        ApplicationSetting setting = repository.findFirstByOrderByIdAsc()
                .orElseGet(ApplicationSetting::new);
        if(setting.getId()==null){setting.setShowFatsAndOilMaintenance(show);setting.setUpdatedBy(admin);return repository.save(setting);}
        requireUpdated(repository.updateMaintenanceVisibility(setting.getId(),show,admin,now()));
        return repository.findById(setting.getId()).orElseThrow();
    }
    @Transactional(readOnly=true)
    public boolean checkTruckMaintenanceDuplicates(){return getSetting().isCheckTruckMaintenanceDuplicates();}
    @Transactional
    public java.util.Set<sv.timdev.enums.TruckMaintenanceDuplicateField> maintenanceDuplicateFields(){
        var locked=repository.lockSettings();
        return (locked.isEmpty() ? getSetting() : locked.get(0)).getDuplicateFields();
    }
    @Transactional
    public void updateSettings(boolean show,boolean allowed,boolean cabinet,boolean shift,boolean duplicates,User admin){
        updateSettings(show,allowed,cabinet,shift,duplicates ? java.util.EnumSet.allOf(sv.timdev.enums.TruckMaintenanceDuplicateField.class) : java.util.Set.of(),admin);
    }
    @Transactional
    public void updateSettings(boolean show,boolean allowed,boolean cabinet,boolean shift,java.util.Set<sv.timdev.enums.TruckMaintenanceDuplicateField> selectedFields,User admin){
        updateSettings(show,allowed,cabinet,shift,selectedFields,getSetting().isFuelDistanceSync(),admin);
    }
    @Transactional
    public void updateSettings(boolean show,boolean allowed,boolean cabinet,boolean shift,
            java.util.Set<sv.timdev.enums.TruckMaintenanceDuplicateField> selectedFields,boolean fuelDistanceSync,User admin){
        updateSettings(show,allowed,cabinet,shift,selectedFields,fuelDistanceSync,getSetting().isArrivalAutoReply(),admin);
    }
    @Transactional
    public void updateSettings(boolean show,boolean allowed,boolean cabinet,boolean shift,
            java.util.Set<sv.timdev.enums.TruckMaintenanceDuplicateField> selectedFields,boolean fuelDistanceSync,
            boolean arrivalAutoReply,User admin){
        updateSettings(show,allowed,cabinet,shift,selectedFields,fuelDistanceSync,arrivalAutoReply,null,admin);
    }

    @Transactional
    public void updateSettings(boolean show,boolean allowed,boolean cabinet,boolean shift,
            java.util.Set<sv.timdev.enums.TruckMaintenanceDuplicateField> selectedFields,boolean fuelDistanceSync,
            boolean arrivalAutoReply,Integer minutes,User admin){
        updateSettings(show,allowed,cabinet,shift,selectedFields,fuelDistanceSync,getSetting().isFuelTripSync(),
                arrivalAutoReply,minutes,admin);
    }

    @Transactional
    public void updateSettings(boolean show,boolean allowed,boolean cabinet,boolean shift,
            java.util.Set<sv.timdev.enums.TruckMaintenanceDuplicateField> selectedFields,boolean fuelDistanceSync,
            boolean fuelTripSync,boolean arrivalAutoReply,Integer minutes,User admin){
        if (minutes != null && minutes < 1) throw new IllegalArgumentException("Minimum interval is one minute.");
        var selected=java.util.EnumSet.noneOf(sv.timdev.enums.TruckMaintenanceDuplicateField.class);selected.addAll(selectedFields);
        String fields=selected.stream().map(Enum::name).collect(java.util.stream.Collectors.joining(","));
        boolean duplicates=!selected.isEmpty();
        var setting=getSetting();
        if(setting.getId()==null){
            setting.setFuelDistanceSync(fuelDistanceSync);
            setting.setFuelTripSync(fuelTripSync);
            setting.setArrivalAutoReply(arrivalAutoReply);
            if (minutes != null) setting.setArrivalReminderMinutes(minutes);
            setting.setTruckMaintenanceDuplicateFields(fields);setting.setCheckTruckMaintenanceDuplicates(duplicates);setting.setShowFatsAndOilMaintenance(show);setting.setAllowTruckMaintenanceStatus(allowed);setting.setRequireFuelCabinetSetup(cabinet);setting.setRequireFuelShift(shift);setting.setUpdatedBy(admin);repository.saveAndFlush(setting);
        }else requireUpdated(repository.updateAllSettings(setting.getId(),show,allowed,cabinet,shift,duplicates,fields,fuelDistanceSync,fuelTripSync,arrivalAutoReply,minutes == null ? setting.getArrivalReminderMinutes() : minutes,admin,now()));
    }

    @Transactional
    public void updateFuelCabinetSetupRequirement(boolean required, User admin) {
        ApplicationSetting setting = getSetting();
        boolean old = setting.isRequireFuelCabinetSetup();
        if(setting.getId()==null){setting.setRequireFuelCabinetSetup(required);setting.setUpdatedBy(admin);repository.save(setting);}
        else requireUpdated(repository.updateFuelCabinetSetup(setting.getId(),required,admin,now()));
        auditLogService.log("UPDATE", "ApplicationSetting", setting.getId(),
                "{\"requireFuelCabinetSetup\":" + old + "}", "{\"requireFuelCabinetSetup\":" + required + "}",
                admin.getUsername(), null, null, "Fuel cabinet setup access requirement changed");
    }

    @Transactional
    public void updateFuelShiftRequirement(boolean required, User admin) {
        ApplicationSetting setting = getSetting();
        boolean old = setting.isRequireFuelShift();
        if(setting.getId()==null){setting.setRequireFuelShift(required);setting.setUpdatedBy(admin);repository.save(setting);}
        else requireUpdated(repository.updateFuelShift(setting.getId(),required,admin,now()));
        auditLogService.log("UPDATE", "ApplicationSetting", setting.getId(),
                "{\"requireFuelShift\":" + old + "}", "{\"requireFuelShift\":" + required + "}",
                admin.getUsername(), null, null, "Fuel shift access requirement changed");
    }

    private java.time.LocalDateTime now(){return java.time.LocalDateTime.now(java.time.ZoneId.of("Asia/Phnom_Penh"));}
    private void requireUpdated(int count){if(count!=1)throw new IllegalStateException("Setting was not saved. Reload the settings page and try again.");}
}
