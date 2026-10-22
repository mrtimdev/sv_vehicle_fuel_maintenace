package sv.timdev.controller;

import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import sv.timdev.dto.*;
import sv.timdev.service.*;

@Controller @RequestMapping("/account") @PreAuthorize("isAuthenticated()") @RequiredArgsConstructor
public class AccountController {
    private final AccountProfileService profiles;
    private final AccountAvatarStorage avatars;
    @GetMapping
    public String edit(@AuthenticationPrincipal CustomUserDetails principal,Model model) {
        model.addAttribute("profile",profiles.form(principal.getUser().getId())); return page(principal,model);
    }
    private String page(CustomUserDetails principal,Model model) {
        model.addAttribute("hasAvatar",avatars.exists(principal.getUser().getId()));model.addAttribute("avatarVersion",System.currentTimeMillis());return "account/profile";
    }
    @PostMapping
    public String save(@AuthenticationPrincipal CustomUserDetails principal,@Valid @ModelAttribute("profile") AccountProfileForm form,BindingResult errors,
            Model model,HttpServletRequest request,HttpServletResponse response,RedirectAttributes flash) {
        if(errors.hasErrors()) { clearSecrets(form);return page(principal,model); }
        boolean credentialsChanged;
        try { credentialsChanged=profiles.update(principal.getUser().getId(),form,errors); }
        catch(org.springframework.dao.DataIntegrityViolationException ex) { errors.reject("accountConflict","Username or email is already in use. Please reload and try again.");clearSecrets(form);return page(principal,model); }
        clearSecrets(form);
        if(errors.hasErrors()) return page(principal,model);
        if(credentialsChanged) {
            new SecurityContextLogoutHandler().logout(request,response,SecurityContextHolder.getContext().getAuthentication());
            return "redirect:/auth/login?accountUpdated=true";
        }
        var updated=new CustomUserDetails(profiles.find(principal.getUser().getId()));
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(updated,null,updated.getAuthorities()));
        new org.springframework.security.web.context.HttpSessionSecurityContextRepository().saveContext(SecurityContextHolder.getContext(),request,response);
        flash.addFlashAttribute("success","Your account information has been updated.");return "redirect:/account";
    }
    private void clearSecrets(AccountProfileForm form) { form.setCurrentPassword(null);form.setNewPassword(null);form.setConfirmPassword(null); }
    @GetMapping("/avatar")
    @ResponseBody
    public ResponseEntity<byte[]> avatar(@AuthenticationPrincipal CustomUserDetails principal) throws java.io.IOException {
        if(!avatars.exists(principal.getUser().getId())) return ResponseEntity.notFound().build();
        var bytes=avatars.read(principal.getUser().getId());
        var type=bytes.length>1 && (bytes[0]&255)==255 && (bytes[1]&255)==216 ? MediaType.IMAGE_JPEG : MediaType.IMAGE_PNG;
        return ResponseEntity.ok().contentType(type).cacheControl(CacheControl.noStore()).body(bytes);
    }
    @PostMapping("/avatar")
    public String upload(@AuthenticationPrincipal CustomUserDetails principal,@RequestParam MultipartFile avatar,RedirectAttributes flash) {
        try { avatars.save(principal.getUser().getId(),avatar);flash.addFlashAttribute("success","Your avatar has been updated."); }
        catch(IllegalArgumentException ex) { flash.addFlashAttribute("error",ex.getMessage()); }
        catch(java.io.IOException ex) { flash.addFlashAttribute("error","Unable to save your avatar. Please try again."); }
        return "redirect:/account";
    }
    @PostMapping("/avatar/remove")
    public String remove(@AuthenticationPrincipal CustomUserDetails principal,RedirectAttributes flash) throws java.io.IOException {
        avatars.remove(principal.getUser().getId());flash.addFlashAttribute("success","Your avatar has been removed.");return "redirect:/account";
    }
}
