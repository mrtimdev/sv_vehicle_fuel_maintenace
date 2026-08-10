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

    public ApplicationSettingController(ApplicationSettingService settingService) {
        this.settingService = settingService;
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
}
