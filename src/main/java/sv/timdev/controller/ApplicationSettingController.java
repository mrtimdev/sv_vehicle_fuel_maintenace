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
@PreAuthorize("hasRole('ADMIN')")
public class ApplicationSettingController {

    private final ApplicationSettingService settingService;
    private final org.springframework.context.MessageSource messages;

    public ApplicationSettingController(ApplicationSettingService settingService, org.springframework.context.MessageSource messages) {
        this.settingService = settingService;
        this.messages = messages;
    }

    @GetMapping
    public String index(Model model) {
        model.addAttribute("applicationSetting", settingService.getSetting());
        return "settings/index";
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
