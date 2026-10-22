package sv.timdev.controller;

import org.springframework.stereotype.Controller;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import sv.timdev.dto.CustomUserDetails;
import sv.timdev.service.TruckReportClearService;

@Controller
public class TruckReportClearController {
    private final TruckReportClearService service;
    public TruckReportClearController(TruckReportClearService service) { this.service = service; }

    @PostMapping("/company-trucks/user-record/{id}/clear")
    public String clearBig(@PathVariable Long id, @AuthenticationPrincipal CustomUserDetails user, RedirectAttributes flash) {
        try { service.clearBig(id, user.getUser()); flash.addFlashAttribute("success", "Record cleared from report."); }
        catch (IllegalArgumentException failure) { flash.addFlashAttribute("error", failure.getMessage()); }
        return "redirect:/company-trucks/user-record";
    }

    @PostMapping("/company-small-trucks/user-record/{id}/clear")
    public String clearSmall(@PathVariable Long id, @AuthenticationPrincipal CustomUserDetails user, RedirectAttributes flash) {
        try { service.clearSmall(id, user.getUser()); flash.addFlashAttribute("success", "Record cleared from report."); }
        catch (IllegalArgumentException failure) { flash.addFlashAttribute("error", failure.getMessage()); }
        return "redirect:/company-small-trucks/user-record";
    }
    @org.springframework.security.access.prepost.PreAuthorize("hasAuthority('COMPANY_TRUCK_STATUS_UPDATE')")
    @PostMapping("/company-small-trucks/{id}/clear")
    public String clearSmallFromIndex(@PathVariable Long id, @AuthenticationPrincipal CustomUserDetails user, RedirectAttributes flash) {
        try { service.clearSmall(id, user.getUser()); flash.addFlashAttribute("success", "Record cleared from report."); }
        catch (IllegalArgumentException failure) { flash.addFlashAttribute("error", failure.getMessage()); }
        return "redirect:/company-small-trucks";
    }
}
