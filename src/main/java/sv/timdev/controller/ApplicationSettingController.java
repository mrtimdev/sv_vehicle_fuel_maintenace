package sv.timdev.controller;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import sv.timdev.dto.CustomUserDetails;
import sv.timdev.service.ApplicationSettingService;

@Controller
@RequestMapping("/settings")
@PreAuthorize("hasAuthority('SETTING_UPDATE')")
public class ApplicationSettingController {

    private final ApplicationSettingService settingService;
    private final org.springframework.context.MessageSource messages;

    public ApplicationSettingController(ApplicationSettingService settingService, org.springframework.context.MessageSource messages) {
        this.settingService = settingService;
        this.messages = messages;
    }

    @GetMapping
    @PreAuthorize("hasAnyAuthority('SETTING_VIEW','SETTING_UPDATE')")
    public String index(Model model) {
        model.addAttribute("applicationSetting", settingService.getSetting());
        model.addAttribute("duplicateFieldOptions",sv.timdev.enums.TruckMaintenanceDuplicateField.values());
        return "settings/index";
    }

    @PostMapping
    public String updateSettings(@RequestParam(defaultValue="false") boolean showFatsAndOilMaintenance,
            @RequestParam(defaultValue="false") boolean allowTruckMaintenanceStatus,
            @RequestParam(defaultValue="false") boolean requireFuelCabinetSetup,
            @RequestParam(defaultValue="false") boolean requireFuelShift,
            @RequestParam(defaultValue="false") boolean fuelDistanceSync,
            @RequestParam(defaultValue="false") boolean fuelTripSync,
            @RequestParam(defaultValue="false") boolean arrivalAutoReply,
            @RequestParam(required=false) Integer arrivalReminderMinutes,
            @RequestParam(name="duplicateFields",required=false) java.util.Set<sv.timdev.enums.TruckMaintenanceDuplicateField> duplicateFields,
            @AuthenticationPrincipal CustomUserDetails user,RedirectAttributes redirect){
        if (arrivalReminderMinutes != null && arrivalReminderMinutes < 1) {
            redirect.addFlashAttribute("error","សូមកំណត់ចន្លោះពេលយ៉ាងតិច ១ នាទី");
            return "redirect:/settings";
        }
        try {
            settingService.updateSettings(showFatsAndOilMaintenance,allowTruckMaintenanceStatus,requireFuelCabinetSetup,requireFuelShift,duplicateFields==null ? java.util.Set.of() : duplicateFields,fuelDistanceSync,fuelTripSync,arrivalAutoReply,arrivalReminderMinutes,user.getUser());
            redirect.addFlashAttribute("success",messages.getMessage("application_settings.saved",null,org.springframework.context.i18n.LocaleContextHolder.getLocale()));
        }catch(IllegalStateException failure){redirect.addFlashAttribute("error",messages.getMessage("application_settings.failed",null,org.springframework.context.i18n.LocaleContextHolder.getLocale()));}
        return "redirect:/settings";
    }

    @PostMapping("/truck-maintenance-status")
    public String updateTruckMaintenanceStatus(@RequestParam(defaultValue="false") boolean allowTruckMaintenanceStatus,
            @AuthenticationPrincipal CustomUserDetails user,RedirectAttributes redirect){
        settingService.updateTruckMaintenanceStatus(allowTruckMaintenanceStatus,user.getUser());
        redirect.addFlashAttribute("success",messages.getMessage("maintenance.gate.setting_updated",null,org.springframework.context.i18n.LocaleContextHolder.getLocale()));return "redirect:/settings";
    }

    @PostMapping("/maintenance-visibility")
    public String updateMaintenanceVisibility(
            @RequestParam(defaultValue = "false") boolean showFatsAndOilMaintenance,
            @AuthenticationPrincipal CustomUserDetails currentUser,
            RedirectAttributes redirectAttributes) {
        settingService.updateShowFatsAndOilMaintenance(
                showFatsAndOilMaintenance,
                currentUser.getUser());
        redirectAttributes.addFlashAttribute("success", "Maintenance visibility setting updated successfully.");
        return "redirect:/settings";
    }
    @PostMapping("/fuel-cabinet-setup")
    public String updateFuelCabinetSetup(@RequestParam(defaultValue="false") boolean requireFuelCabinetSetup,
            @AuthenticationPrincipal CustomUserDetails user, RedirectAttributes redirect) {
        settingService.updateFuelCabinetSetupRequirement(requireFuelCabinetSetup, user.getUser());
        redirect.addFlashAttribute("success", messages.getMessage("fuel_shift.setting.updated", null, org.springframework.context.i18n.LocaleContextHolder.getLocale()));
        return "redirect:/settings";
    }

    @PostMapping("/fuel-shift")
    public String updateFuelShift(@RequestParam(defaultValue="false") boolean requireFuelShift,
            @AuthenticationPrincipal CustomUserDetails user, RedirectAttributes redirect) {
        settingService.updateFuelShiftRequirement(requireFuelShift, user.getUser());
        redirect.addFlashAttribute("success", messages.getMessage("fuel_shift.setting.updated", null, org.springframework.context.i18n.LocaleContextHolder.getLocale()));
        return "redirect:/settings";
    }

}
