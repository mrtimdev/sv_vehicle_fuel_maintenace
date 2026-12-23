package sv.timdev.controller;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import lombok.RequiredArgsConstructor;
import sv.timdev.service.FuelDistanceBackfill;
import sv.timdev.service.FuelDistanceBackfill.Fleet;
import sv.timdev.service.FuelDistanceSync;
import sv.timdev.service.FuelTripSync;
import sv.timdev.repository.FuelDistanceDeliveryRepository;

@Controller
@RequestMapping("/settings/distance-sync")
@PreAuthorize("hasAuthority('SETTING_UPDATE')")
@RequiredArgsConstructor
public class FuelDistanceBackfillController {
    private final FuelDistanceBackfill backfill;
    private final FuelDistanceSync sync;

    private final FuelTripSync trips;
    private final FuelDistanceDeliveryRepository deliveries;

    @PostMapping("/remove/{key:BIG-[0-9]+|SMALL-[0-9]+}")
    public String retryRemoval(@PathVariable String key, RedirectAttributes redirect) {
        var result = trips.retryDeletion(new FuelTripSync.Change(key.startsWith("SMALL-"),
                Long.valueOf(key.substring(key.indexOf('-') + 1))));
        if (result == FuelDistanceSync.Result.SYNCED)
            redirect.addFlashAttribute("success", "Distance removed for " + key + ".");
        else
            redirect.addFlashAttribute("error", "Removal not confirmed. Check Fuel Trips settings and the distance sync log.");
        return "redirect:/settings/distance-sync";
    }

    @GetMapping
    public String preview(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                          @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                          @RequestParam(defaultValue = "BOTH") Fleet fleet, Model model) {
        model.addAttribute("from", from);
        model.addAttribute("to", to);
        model.addAttribute("fleet", fleet.name());
        model.addAttribute("active", sync.active());
        if (sync.tripsActive()) model.addAttribute("failedDeletions", deliveries.failedDeletions());
        if (from != null || to != null) {
            try {
                var rows = backfill.preview(from, to, fleet);
                model.addAttribute("rows", rows);
                model.addAttribute("eligible", rows.stream().mapToInt(FuelDistanceBackfill.Summary::eligible).sum());
            } catch (IllegalArgumentException e) {
                model.addAttribute("error", e.getMessage());
            }
        }
        return "settings/distance-sync";
    }

    @PostMapping
    public String syncNow(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                          @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                          @RequestParam Fleet fleet, RedirectAttributes redirect) {
        try {
            var report = backfill.syncNow(from, to, fleet);
            String message = "Synced " + report.synced() + " trips. Failed " + report.failed()
                    + ". Not sent " + report.remaining() + ".";
            redirect.addFlashAttribute(report.failed() + report.remaining() == 0 ? "success" : "error", message);
        } catch (IllegalArgumentException | IllegalStateException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        redirect.addAttribute("from", from.toString()).addAttribute("to", to.toString()).addAttribute("fleet", fleet.name());
        return "redirect:/settings/distance-sync";
    }
}
