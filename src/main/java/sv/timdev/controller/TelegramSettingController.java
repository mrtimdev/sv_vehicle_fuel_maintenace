package sv.timdev.controller;


import java.time.LocalDateTime;
import java.time.LocalTime;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import sv.timdev.entity.TelegramSetting;
import sv.timdev.service.TelegramSettingService;
import sv.timdev.service.TruckArrivalMessage;
import sv.timdev.service.GarageMessage;
import sv.timdev.enums.TelegramNotificationType;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.Map;

@Controller
@RequestMapping("/telegram-settings")
@org.springframework.security.access.prepost.PreAuthorize("hasAuthority('TELEGRAM_MANAGE')")
public class TelegramSettingController {
    

    @Autowired
    private TelegramSettingService telegramSettingService;
    
    @Autowired
    private sv.timdev.repository.DistanceSyncLogRepository distanceLogs;

    @GetMapping("/distance-log")
    public String distanceLog(@RequestParam(defaultValue = "0") int page, Model model) {
        var newest = org.springframework.data.domain.Sort.by("id").descending();
        model.addAttribute("issues", distanceLogs.findAll(org.springframework.data.domain.PageRequest.of(Math.max(0, page), 30, newest)));
        return "telegram-settings/distance-log";
    }

    @org.springframework.beans.factory.annotation.Value("${maintenance.public-url:http://127.0.0.1:8082}")
    private String maintenanceBase = "http://127.0.0.1:8082";

    private void distanceTemplates(Model model, TelegramSetting setting) {
        if (setting.getMessageLanguage() == null) setting.setMessageLanguage(TelegramSetting.Language.KM);
        model.addAttribute("garageKm", GarageMessage.KM);
        if (setting.getNotificationType() == TelegramNotificationType.TRUCK_MAINTENANCE) {
            setting.setMessageTemplateKm(GarageMessage.template(setting));
        } else if (setting.getNotificationType() == TelegramNotificationType.TRUCK_NO_PENDING) {
            setting.setMessageTemplateKm(TruckArrivalMessage.template(setting.getMessageTemplateKm(), false));
            setting.setMessageTemplateEn(TruckArrivalMessage.template(setting.getMessageTemplateEn(), true));
        } else {
            setting.setMessageTemplateKm(sv.timdev.service.DistanceMessage.template(setting, false));
            setting.setMessageTemplateEn(sv.timdev.service.DistanceMessage.template(setting, true));
        }
        model.addAttribute("replySteps", sv.timdev.service.TruckReplyMessage.Step.values());
        model.addAttribute("arrivalKm", TruckArrivalMessage.KM);
        model.addAttribute("arrivalEn", TruckArrivalMessage.EN);
        model.addAttribute("greasePreviewUrl", sv.timdev.service.DistanceMessage.maintenanceUrl(maintenanceBase, "shoot/fats", "3B-5196"));
        model.addAttribute("oilPreviewUrl", sv.timdev.service.DistanceMessage.maintenanceUrl(maintenanceBase, "change/oils", "3B-5196"));
        model.addAttribute("reminderKm", sv.timdev.service.DistanceMessage.REMINDER_KM);
        model.addAttribute("reminderEn", sv.timdev.service.DistanceMessage.REMINDER_EN);
        model.addAttribute("tripKm", sv.timdev.service.DistanceMessage.KM);
        model.addAttribute("tripEn", sv.timdev.service.DistanceMessage.EN);
        model.addAttribute("setting", setting);
    }

    @GetMapping
    public String listSettings(Model model) {
         List<TelegramSetting> settings = telegramSettingService.getAllSettings();

        long verifiedCount = telegramSettingService.countVerified();
        long notVerifiedCount = telegramSettingService.countNotVerified();
        long activedCount = telegramSettingService.countActived();
        model.addAttribute("settings", settings);
        model.addAttribute("verifiedCount", verifiedCount);
        model.addAttribute("notVerifiedCount", notVerifiedCount);
        model.addAttribute("activedCount", activedCount);
        return "telegram-settings/index";
    }
    
    @GetMapping("/create")
    public String createSettingForm(Model model) {
        distanceTemplates(model, new TelegramSetting());
        return "telegram-settings/create";
    }
    
    @PostMapping(value = {"/store", "/update/{id}"}, headers = "X-Requested-With=XMLHttpRequest")
    @ResponseBody
    public ResponseEntity<?> saveArrivalType(@PathVariable(required = false) Long id,
                                              @ModelAttribute TelegramSetting setting) {
        boolean garage = setting.getNotificationType() == TelegramNotificationType.TRUCK_MAINTENANCE;
        if (!garage && setting.getNotificationType() != TelegramNotificationType.TRUCK_NO_PENDING)
            return ResponseEntity.badRequest().body(Map.of("message","Select the truck arrival type."));
        try {
            setting.setId(id);
            var saved = id == null ? telegramSettingService.saveSetting(setting)
                                   : telegramSettingService.updateSetting(id,setting);
            return ResponseEntity.ok(Map.of("id",saved.getId(),"message",garage ? "Garage reminder settings saved." : "Truck arrival settings saved."));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message",ex.getMessage()));
        }
    }

    @PostMapping("/store")
    public String storeSetting(@ModelAttribute TelegramSetting setting,
                               RedirectAttributes redirectAttributes) {
        try {
            // Validate bot token format
            if (!telegramSettingService.validateBotToken(setting.getBotToken())) {
                redirectAttributes.addFlashAttribute("error", "Invalid bot token format");
                return "redirect:/telegram-settings/create";
            }
            
            telegramSettingService.saveSetting(setting);
            redirectAttributes.addFlashAttribute("success", "Telegram setting saved successfully");
            return "redirect:/telegram-settings";
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error", "Error saving setting: " + e.getMessage());
            return "redirect:/telegram-settings/create";
        }
    }
    
    @GetMapping("/edit/{id}")
    public String editSettingForm(@PathVariable Long id, Model model) {
        TelegramSetting setting = telegramSettingService.getSettingById(id)
                .orElseThrow(() -> new RuntimeException("Setting not found"));
        distanceTemplates(model, setting);
        return "telegram-settings/edit";
    }
    
    @PostMapping("/update/{id}")
    public String updateSetting(@PathVariable Long id,
                                @ModelAttribute TelegramSetting setting,
                                RedirectAttributes redirectAttributes) {
        try {
            telegramSettingService.updateSetting(id, setting);
            redirectAttributes.addFlashAttribute("success", "Telegram setting updated successfully");
            return "redirect:/telegram-settings";
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error", "Error updating setting: " + e.getMessage());
            return "redirect:/telegram-settings/edit/" + id;
        }
    }
    
    @PostMapping("/delete/{id}")
    public String deleteSetting(@PathVariable Long id,
                                RedirectAttributes redirectAttributes) {
        try {
            telegramSettingService.deleteSetting(id);
            redirectAttributes.addFlashAttribute("success", "Telegram setting deleted successfully");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error", "Error deleting setting: " + e.getMessage());
        }
        return "redirect:/telegram-settings";
    }
    
    @PostMapping("/activate/{id}")
    public String activateSetting(@PathVariable Long id,
        @RequestParam(value = "active") Boolean active,
                                  RedirectAttributes redirectAttributes) {
        try {
            telegramSettingService.activateSetting(id, active);
            redirectAttributes.addFlashAttribute("success", "Telegram setting activated successfully");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error", "Error activating setting: " + e.getMessage());
        }
        return "redirect:/telegram-settings";
    }

    @PostMapping("/verify/{id}")
    public String verifyBot(@PathVariable Long id, RedirectAttributes redirectAttributes) {
        try {
            TelegramSetting telegramSetting = telegramSettingService
                    .getSettingById(id)
                    .orElseThrow(() -> new RuntimeException("Telegram setting not found"));

            Map<String, Object> botInfo =
                    telegramSettingService.verifyTelegramBot(telegramSetting.getBotToken());

            // ✅ Extract username safely
            String username = botInfo.get("username") != null
                    ? botInfo.get("username").toString()
                    : null;

            // ✅ Set values correctly
            telegramSetting.setBotUsername(username);
            telegramSetting.setVerifiedAt(LocalDateTime.now());
            telegramSetting.setIsVerified(true);

            telegramSettingService.save(telegramSetting);

            redirectAttributes.addFlashAttribute(
                    "success", "Telegram bot verified successfully"
            );

        } catch (Exception e) {
            redirectAttributes.addFlashAttribute(
                    "error", "Error verifying bot token: " + e.getMessage()
            );
        }

        return "redirect:/telegram-settings";
    }

    
    @PostMapping("/test/{id}")
    public String testConnection(@PathVariable Long id,
                                 RedirectAttributes redirectAttributes) {
        try {
            TelegramSetting setting = telegramSettingService.getSettingById(id)
                    .orElseThrow(() -> new RuntimeException("Setting not found"));
            
            if (setting.getChatId() == null || setting.getChatId().isEmpty()) {
                redirectAttributes.addFlashAttribute("error", "Chat ID is required for testing");
                return "redirect:/telegram-settings";
            }
            
            boolean isConnected = telegramSettingService.testConnection(
                    setting.getBotToken(), setting.getChatId());
            
            if (isConnected) {
                redirectAttributes.addFlashAttribute("success", "Connection test successful!");
            } else {
                redirectAttributes.addFlashAttribute("error", "Connection test failed. Check bot token and chat ID.");
            }
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error", "Error testing connection: " + e.getMessage());
        }
        return "redirect:/telegram-settings";
    }
}
