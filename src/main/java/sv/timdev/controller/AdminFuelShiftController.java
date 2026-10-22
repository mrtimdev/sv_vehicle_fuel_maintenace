package sv.timdev.controller;

import java.io.IOException;
import java.time.LocalDate;
import java.util.*;
import sv.timdev.dto.*;
import lombok.RequiredArgsConstructor;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import sv.timdev.dto.CustomUserDetails;
import sv.timdev.enums.FuelShiftStatus;
import sv.timdev.service.*;

@Controller @RequestMapping("/admin/fuel-shifts") @PreAuthorize("hasAuthority('FUEL_SHIFT_MANAGE')") @RequiredArgsConstructor
public class AdminFuelShiftController {
    private final FuelShiftSetupService setup;
    private final FuelShiftService shifts;
    private final FuelShiftExportService exports;
    private final MessageSource messages;
    private final FuelCabinetService cabinets;
    @GetMapping("/setup")
    public String setup(@RequestParam(required=false) Long userId,@RequestParam(required=false) List<Long> userIds,Model model) {
        var users=setup.selections();var selected=new LinkedHashSet<Long>();
        if(userIds!=null) selected.addAll(userIds);if(userId!=null) selected.add(userId);
        if(!model.containsAttribute("setupForm")) {
            var form=new FuelShiftSetupRequest();
            users.stream().filter(u -> selected.contains(u.userId())).forEach(u -> {
                var row=new FuelShiftSetupRequest.Row();row.setUserId(u.userId());row.setCabinetNos(u.cabinetNos());row.setAllowPhotos(u.allowPhotos());form.getRows().add(row);
            });model.addAttribute("setupForm",form);
        }
        Map<Long,String> names=new LinkedHashMap<>();users.forEach(u -> names.put(u.userId(),u.username()));
        model.addAttribute("setupUsers",users);model.addAttribute("userNames",names);model.addAttribute("cabinets",cabinets.all());
        model.addAttribute("emptyRow",new FuelShiftSetupRequest.Row());
        return "fuel-shifts/setup";
    }
    @InitBinder("setupForm")
    public void setupBinder(org.springframework.web.bind.WebDataBinder binder) {
        binder.setAutoGrowCollectionLimit(FuelShiftSetupRequest.MAX_USERS);
        binder.setAllowedFields("rows[*].userId","rows[*].cabinetNos","rows[*].allowPhotos","_rows[*].allowPhotos");
    }
    @PostMapping(value="/setup",params="!userId")
    public String saveAll(@ModelAttribute("setupForm") FuelShiftSetupRequest form,org.springframework.validation.BindingResult binding,
            @AuthenticationPrincipal CustomUserDetails admin,RedirectAttributes redirect) {
        try {
            if(binding.hasErrors()) throw new IllegalArgumentException(messages.getMessage("fuel_shift.setup.invalid_users",null,LocaleContextHolder.getLocale()));
            setup.updateAll(form,admin.getUser());
            redirect.addFlashAttribute("success",messages.getMessage("fuel_shift.setup.saved",null,LocaleContextHolder.getLocale()));
        } catch(IllegalArgumentException error) { redirect.addFlashAttribute("error",error.getMessage()); }
        redirect.addFlashAttribute("setupForm",form);
        return "redirect:/admin/fuel-shifts/setup";
    }
    // Accept a previously opened single-user form during an application upgrade.
    @PostMapping(value="/setup",params="userId")
    public String save(@RequestParam Long userId,@RequestParam(required=false) List<Integer> cabinets,
        @RequestParam(defaultValue="false") boolean allowPhotos,@AuthenticationPrincipal CustomUserDetails admin,RedirectAttributes redirect) {
        try {setup.update(userId,cabinets,allowPhotos,admin.getUser());redirect.addFlashAttribute("success",messages.getMessage("fuel_shift.setup.saved",null,LocaleContextHolder.getLocale()));}
        catch(IllegalArgumentException exception){redirect.addFlashAttribute("error",exception.getMessage());}
        return "redirect:/admin/fuel-shifts/setup?userId="+userId;
    }
    @PostMapping("/{id}/delete")
    public String delete(@PathVariable Long id, @AuthenticationPrincipal CustomUserDetails admin, RedirectAttributes redirect) {
        try {
            shifts.delete(id, admin.getUser());
            redirect.addFlashAttribute("success", messages.getMessage("fuel_shift.delete.success", null, LocaleContextHolder.getLocale()));
        } catch (IllegalArgumentException error) {
            redirect.addFlashAttribute("error", error.getMessage());
        }
        return "redirect:/admin/fuel-shifts/reports";
    }

    @PostMapping("/reports/{id}/verify")
    public String verify(@PathVariable Long id, @AuthenticationPrincipal CustomUserDetails admin, RedirectAttributes redirect) {
        try {
            shifts.verify(id, admin.getUser());
            redirect.addFlashAttribute("success", messages.getMessage("fuel_shift.success.verify", null, LocaleContextHolder.getLocale()));
        } catch (IllegalArgumentException error) {
            redirect.addFlashAttribute("error", error.getMessage());
        }
        return "redirect:/admin/fuel-shifts/reports/" + id;
    }

    @GetMapping("/reports")
    public Object reports(@RequestParam(required=false) Long operatorId,@RequestParam(required=false) FuelShiftStatus status,
        @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,
        @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate until,
        @RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="false") boolean export,Model model,RedirectAttributes redirect) throws IOException {
        try {
            var report=shifts.report(operatorId,status,from,until,export?0:page,export?201:20);
            if(export) {
                if(report.getTotalElements()>200)throw new IllegalArgumentException(messages.getMessage("fuel_shift.report.export_limit",null,LocaleContextHolder.getLocale()));
                return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=fuel-shifts-with-images.xlsx")
                    .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .body(exports.workbook(report.getContent()));
            }
            model.addAttribute("history",report);model.addAttribute("statuses",FuelShiftStatus.values());model.addAttribute("users",setup.users());model.addAttribute("operatorId",operatorId);
            model.addAttribute("status",status);model.addAttribute("from",from);model.addAttribute("until",until);
            return "fuel-shifts/reports";
        }catch(IllegalArgumentException exception){redirect.addFlashAttribute("error",exception.getMessage());return "redirect:/admin/fuel-shifts/reports";}
    }
}
