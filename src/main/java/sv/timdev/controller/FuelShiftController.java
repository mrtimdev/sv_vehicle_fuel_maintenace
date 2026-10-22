package sv.timdev.controller;

import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import sv.timdev.dto.*;
import sv.timdev.entity.FuelShift;
import sv.timdev.service.FuelShiftService;

@org.springframework.security.access.prepost.PreAuthorize("hasAnyAuthority('COMPANY_TRUCK_VIEW','FUEL_SHIFT_MANAGE')")
@Controller
@RequestMapping("/fuel-shifts")
@RequiredArgsConstructor
public class FuelShiftController {
    private final FuelShiftService service;
    private final org.springframework.context.MessageSource messages;

    private String message(String key) {
        return messages.getMessage(key, null, org.springframework.context.i18n.LocaleContextHolder.getLocale());
    }

    private String safeReturn(String value) {
        return Set.of("/company-trucks/user-record", "/company-small-trucks/user-record")
                .contains(value == null ? "" : value) ? value : "/company-trucks/user-record";
    }

    @GetMapping
    public String index(@AuthenticationPrincipal CustomUserDetails principal, Model model,
            @RequestParam(defaultValue = "false") boolean required, @RequestParam(required = false) String returnTo) {
        var user = principal.getUser();
        var assigned = service.assignedCabinets(user);
        var active = assigned.isEmpty() ? null : service.activeForUser(user).orElse(null);
        var starts = assigned.isEmpty() ? List.<FuelShiftMeterStart>of() : service.openingMeters(user);
        var activeShifts = assigned.isEmpty() ? List.<FuelShift>of() : service.activeShifts();
        var busy = activeShifts.stream().filter(s -> active == null || !s.getId().equals(active.getId()))
                .flatMap(s -> s.getCabinetNos().stream()).filter(assigned::contains).distinct()
                .toList();
        model.addAttribute("cabinetCatalog", service.cabinetCatalog());
        model.addAttribute("activeShift", active);
        model.addAttribute("activeShifts", activeShifts);
        model.addAttribute("busyCabinets", busy);
        model.addAttribute("canViewHistory", service.canViewHistory(user));
        model.addAttribute("canOpen", active == null && !assigned.isEmpty() && !starts.isEmpty() && busy.isEmpty());
        model.addAttribute("admin", user.getPermissions().stream().anyMatch(p -> "FUEL_SHIFT_MANAGE".equals(p.getName())));
        model.addAttribute("openingMeters", starts);
        model.addAttribute("assignedCabinets", assigned);
        model.addAttribute("allowPhotos", service.photosAllowed(user));
        model.addAttribute("maxPhotoBytes", service.maxPhotoBytes());
        model.addAttribute("required", required);
        model.addAttribute("cabinetSetupRequired", service.cabinetSetupRequired(user));
        model.addAttribute("returnTo", safeReturn(returnTo));
        model.addAttribute("supervisor", service.supervisor(user));
        model.addAttribute("canOperate", active != null && service.canOperate(active, user));
        if (!model.containsAttribute("shiftForm")) {
            FuelShiftRequest form = new FuelShiftRequest();
            form.setReadings(new ArrayList<>(starts.stream().map(s -> s.reading()).toList()));
            form.setCabinetNos(assigned);
            model.addAttribute("shiftForm", form);
        }
        var form = (FuelShiftRequest) model.getAttribute("shiftForm");
        form.setCabinetNos(assigned);
        var readings = new ArrayList<>(form.getReadings());
        while (readings.size() < starts.size())
            readings.add(null);
        if (!service.supervisor(user))
            for (int i = 0; i < starts.size(); i++)
                if (starts.get(i).reading() != null)
                    readings.set(i, starts.get(i).reading());
        form.setReadings(readings);
        return "fuel-shifts/index";
    }

    @InitBinder("shiftForm")
    public void bind(org.springframework.web.bind.WebDataBinder binder) {
        binder.setAutoGrowCollectionLimit(FuelShiftSetupRequest.MAX_CABINETS * 2);
        binder.setAllowedFields("readings[*]", "overrideReason", "cabinetNos[*]", "photos[*]");
    }

    @PostMapping("/open")
    public String open(@ModelAttribute("shiftForm") FuelShiftRequest form,
            org.springframework.validation.BindingResult binding,
            @AuthenticationPrincipal CustomUserDetails principal, @RequestParam(required = false) String returnTo,
            RedirectAttributes redirect) {
        if (binding.hasErrors()) {
            redirect.addFlashAttribute("error", message("fuel_shift.error.numeric"));
            return "redirect:/fuel-shifts?returnTo=" + safeReturn(returnTo);
        }
        try {
            service.open(form, principal.getUser());
            redirect.addFlashAttribute("success", message("fuel_shift.success.open"));
            return "redirect:" + safeReturn(returnTo);
        } catch (IllegalArgumentException | AccessDeniedException exception) {
            form.setPhotos(new ArrayList<>());
            redirect.addFlashAttribute("error", exception.getMessage());
            redirect.addFlashAttribute("shiftForm", form);
            return "redirect:/fuel-shifts?returnTo=" + safeReturn(returnTo);
        }
    }

    @GetMapping("/history")
    public String history(@AuthenticationPrincipal CustomUserDetails principal,
            @RequestParam(defaultValue = "0") int page, Model model) {
        if (!service.canViewHistory(principal.getUser())) return "redirect:/fuel-shifts?setupRequired=true";
        model.addAttribute("history", service.history(principal.getUser(), page));
        return "fuel-shifts/history";
    }

    @GetMapping("/{id}")
    public String details(@PathVariable Long id, @AuthenticationPrincipal CustomUserDetails principal, Model model) {
        FuelShift shift = service.details(id, principal.getUser());
        model.addAttribute("shift", shift);
        model.addAttribute("supervisor", service.supervisor(principal.getUser()));
        model.addAttribute("allowPhotos", service.photosAllowed(principal.getUser()));
        model.addAttribute("maxPhotoBytes", service.maxPhotoBytes());
        if (!model.containsAttribute("shiftForm")) {
            FuelShiftRequest form = new FuelShiftRequest();
            form.setReadings(new ArrayList<>(Collections.nCopies(shift.getMeters().size(), null)));
            model.addAttribute("shiftForm", form);
        }
        return "fuel-shifts/details";
    }

    @PostMapping("/{id}/close")
    public String close(@PathVariable Long id, @ModelAttribute("shiftForm") FuelShiftRequest form,
            org.springframework.validation.BindingResult binding,
            @AuthenticationPrincipal CustomUserDetails principal, RedirectAttributes redirect) {
        if (binding.hasErrors()) {
            redirect.addFlashAttribute("error", message("fuel_shift.error.numeric"));
            return "redirect:/fuel-shifts/" + id;
        }
        try {
            service.close(id, form, principal.getUser());
            redirect.addFlashAttribute("success", message("fuel_shift.success.close"));
        } catch (IllegalArgumentException | AccessDeniedException exception) {
            form.setPhotos(new ArrayList<>());
            redirect.addFlashAttribute("error", exception.getMessage());
            redirect.addFlashAttribute("shiftForm", form);
        }
        return "redirect:/fuel-shifts/" + id;
    }

    @PostMapping("/{id}/verify")
    public String verify(@PathVariable Long id, @AuthenticationPrincipal CustomUserDetails principal,
            RedirectAttributes redirect) {
        try {
            service.verify(id, principal.getUser());
            redirect.addFlashAttribute("success", message("fuel_shift.success.verify"));
        } catch (IllegalArgumentException | AccessDeniedException exception) {
            redirect.addFlashAttribute("error", exception.getMessage());
        }
        return "redirect:/fuel-shifts/" + id;
    }

    @GetMapping("/{id}/meters/{meterId}/photo/{phase}")
    public org.springframework.http.ResponseEntity<byte[]> photo(@PathVariable Long id, @PathVariable Long meterId,
            @PathVariable String phase, @AuthenticationPrincipal CustomUserDetails principal)
            throws java.io.IOException {
        var shift = service.details(id, principal.getUser());
        var meter = shift.getMeters().stream().filter(m -> m.getId().equals(meterId)).findFirst()
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND));
        String key, name;
        if (phase.equals("opening")) {
            key = meter.getOpeningPhotoKey();
            name = meter.getOpeningPhotoName();
        } else if (phase.equals("closing")) {
            key = meter.getClosingPhotoKey();
            name = meter.getClosingPhotoName();
        } else
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND);
        if (key == null)
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND);
        byte[] bytes;
        try {
            bytes = service.photo(key);
        } catch (java.nio.file.NoSuchFileException missing) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.NOT_FOUND);
        }
        return org.springframework.http.ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType
                        .parseMediaType(sv.timdev.util.DeliveryOrderImage.mediaType(name)))
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(org.springframework.http.CacheControl.noStore()).body(bytes);
    }

}
