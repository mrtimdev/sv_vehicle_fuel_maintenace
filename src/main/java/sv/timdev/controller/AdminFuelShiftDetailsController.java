package sv.timdev.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import sv.timdev.dto.CustomUserDetails;
import sv.timdev.service.FuelShiftDetailReportService;

@Controller @RequestMapping("/admin/fuel-shifts") @PreAuthorize("hasAuthority('FUEL_SHIFT_MANAGE')") @RequiredArgsConstructor
public class AdminFuelShiftDetailsController {
    private final FuelShiftDetailReportService reports;
    @GetMapping("/reports/{id}")
    public String details(@PathVariable Long id, @AuthenticationPrincipal CustomUserDetails admin, Model model) {
        var report = reports.details(id, admin.getUser());
        model.addAttribute("report", report);
        model.addAttribute("shift", report.shift());
        return "fuel-shifts/admin-details";
    }
}
