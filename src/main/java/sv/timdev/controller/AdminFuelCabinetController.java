package sv.timdev.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import sv.timdev.dto.CustomUserDetails;
import sv.timdev.service.FuelCabinetService;

@Controller
@RequestMapping("/admin/fuel-shifts/cabinets")
@PreAuthorize("hasAuthority('FUEL_SHIFT_MANAGE')")
@RequiredArgsConstructor
public class AdminFuelCabinetController {
    private final FuelCabinetService cabinets;
    private final MessageSource messages;

    @GetMapping
    public String index(@RequestParam(required = false) Integer edit, Model model) {
        model.addAttribute("cabinets", cabinets.all());
        model.addAttribute("editing", edit == null ? null : cabinets.find(edit));
        model.addAttribute("maxPhotoBytes", cabinets.maxPhotoBytes());
        return "fuel-shifts/cabinets";
    }

    @PostMapping
    public String save(@RequestParam(required = false) Integer id, @RequestParam String name,
            @RequestParam(required = false) MultipartFile image,
            @RequestParam(defaultValue = "false") boolean removeImage,
            @AuthenticationPrincipal CustomUserDetails admin, RedirectAttributes redirect) {
        try {
            cabinets.save(id, name, image, removeImage, admin.getUser());
            redirect.addFlashAttribute("success",
                    messages.getMessage("fuel_cabinet.saved", null, LocaleContextHolder.getLocale()));
            return "redirect:/admin/fuel-shifts/cabinets";
        } catch (IllegalArgumentException error) {
            redirect.addFlashAttribute("error", error.getMessage());
            redirect.addFlashAttribute("draftName", name);
            return "redirect:/admin/fuel-shifts/cabinets" + (id == null ? "" : "?edit=" + id);
        }
    }
}
