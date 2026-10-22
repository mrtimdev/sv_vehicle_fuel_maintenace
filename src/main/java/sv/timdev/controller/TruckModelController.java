package sv.timdev.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import sv.timdev.service.TruckModelService;

@Controller @RequestMapping("/admin/truck-models") @PreAuthorize("hasAuthority('TRUCK_MANAGE')") @RequiredArgsConstructor
public class TruckModelController {
    private final TruckModelService service;
    @GetMapping public String index(Model model) {model.addAttribute("models",service.getAll());return "trucks/models";}
    @PostMapping("/save") public String save(@RequestParam(required=false) Long id,@RequestParam String name,RedirectAttributes flash) {
        try {service.save(id,name);flash.addFlashAttribute("success","Model saved.");}
        catch(IllegalArgumentException e) {flash.addFlashAttribute("error",e.getMessage());}
        return "redirect:/admin/truck-models";
    }
    public record NewModelRequest(String name) {}
    @PostMapping("/quick-add") @ResponseBody
    public org.springframework.http.ResponseEntity<?> quickAdd(@RequestBody NewModelRequest request) {
        try {var model=service.save(null,request.name());return org.springframework.http.ResponseEntity.ok(java.util.Map.of("id",model.getId(),"name",model.getName()));}
        catch(IllegalArgumentException e) {return org.springframework.http.ResponseEntity.badRequest().body(java.util.Map.of("message",e.getMessage()));}
    }
}
