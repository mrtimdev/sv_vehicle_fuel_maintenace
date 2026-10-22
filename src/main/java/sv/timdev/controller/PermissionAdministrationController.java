package sv.timdev.controller;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import sv.timdev.entity.Permission;
import sv.timdev.repository.PermissionRepository;

@Controller
@RequestMapping("/admin/permissions")
@PreAuthorize("hasAuthority('PERMISSION_MANAGE')")
@RequiredArgsConstructor
public class PermissionAdministrationController {
    private final PermissionRepository permissions;
    private final sv.timdev.service.PermissionDeletionService deletion;

    @Getter @Setter
    public static class PermissionForm {
        @NotBlank @Pattern(regexp="[A-Za-z][A-Za-z0-9_]*", message="Use letters, numbers and underscores, starting with a letter.") @Size(max=100)
        private String name;
        @NotBlank @Size(max=200)
        private String displayName;
    }
    @GetMapping
    public String list(@RequestParam(defaultValue="") String query, @RequestParam(defaultValue="0") int page, Model model) {
        if (page < 0 || page > 100000 || query.length() > 200) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        var result=permissions.findByNameContainingIgnoreCaseOrDisplayNameContainingIgnoreCase(query.trim(),query.trim(),PageRequest.of(page,20,Sort.by("name")));
        if(page > 0 && page >= result.getTotalPages()) result=permissions.findByNameContainingIgnoreCaseOrDisplayNameContainingIgnoreCase(query.trim(),query.trim(),PageRequest.of(Math.max(0,result.getTotalPages()-1),20,Sort.by("name")));
        model.addAttribute("assignedPermissionIds",result.isEmpty() ? java.util.Set.of() : permissions.findAssignedIds(result.getContent().stream().map(Permission::getId).toList()));
        model.addAttribute("permissions",result); model.addAttribute("query",query);
        return "admin/permissions/list";
    }
    @GetMapping("/create")
    public String create(Model model) { model.addAttribute("permissionForm",new PermissionForm()); model.addAttribute("permissionId",null); return "admin/permissions/form"; }
    @GetMapping("/{id}/edit")
    public String edit(@PathVariable Long id, Model model) {
        var permission=find(id); var form=new PermissionForm(); form.setName(permission.getName()); form.setDisplayName(permission.getDisplayName());
        model.addAttribute("permissionForm",form); model.addAttribute("permissionId",id); return "admin/permissions/form";
    }
    @PostMapping("/create")
    public String saveNew(@Valid @ModelAttribute("permissionForm") PermissionForm form, BindingResult errors, Model model, RedirectAttributes flash) {
        if (form.getName()!=null && permissions.findFirstByName(form.getName()).isPresent()) errors.rejectValue("name","permissionCodeExists","This permission code already exists.");
        model.addAttribute("permissionId",null);
        if(errors.hasErrors()) return "admin/permissions/form";
        var permission=new Permission(); permission.setName(form.getName()); permission.setDisplayName(form.getDisplayName().trim()); permissions.save(permission);
        flash.addFlashAttribute("success","Permission created. Assign it through Manage permissions."); return "redirect:/admin/permissions";
    }
    @PostMapping("/{id}/edit")
    public String saveEdit(@PathVariable Long id, @Valid @ModelAttribute("permissionForm") PermissionForm form, BindingResult errors, Model model, RedirectAttributes flash) {
        var permission=find(id);
        // Permission codes are referenced by security rules and cannot be renamed.
        form.setName(permission.getName());
        model.addAttribute("permissionId",id);
        if(errors.hasErrors()) return "admin/permissions/form";
        permission.setDisplayName(form.getDisplayName().trim()); permissions.save(permission);
        flash.addFlashAttribute("success","Permission updated."); return "redirect:/admin/permissions";
    }
    @GetMapping("/remote/create")
    public String remoteCreate(Model model) { create(model); return "admin/permissions/form :: editor"; }
    @GetMapping("/remote/{id}/edit")
    public String remoteEdit(@PathVariable Long id, Model model) { edit(id,model); return "admin/permissions/form :: editor"; }
    @PostMapping("/remote/create")
    public String remoteSaveNew(@Valid @ModelAttribute("permissionForm") PermissionForm form, BindingResult errors, Model model) {
        var result=saveNew(form,errors,model,new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap());
        return result.startsWith("redirect:") ? "admin/permissions/form :: saved" : "admin/permissions/form :: editor";
    }
    @PostMapping("/remote/{id}/edit")
    public String remoteSaveEdit(@PathVariable Long id, @Valid @ModelAttribute("permissionForm") PermissionForm form, BindingResult errors, Model model) {
        var result=saveEdit(id,form,errors,model,new org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap());
        return result.startsWith("redirect:") ? "admin/permissions/form :: saved" : "admin/permissions/form :: editor";
    }
    @PostMapping("/{id}/delete")
    @ResponseBody
    public java.util.Map<String,String> delete(@PathVariable Long id) {
        try { deletion.deleteUnassigned(id); }
        catch(org.springframework.dao.DataIntegrityViolationException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,"This permission is in use and cannot be deleted.");
        }
        return java.util.Map.of("message","Permission deleted.");
    }
    private Permission find(Long id) { return permissions.findById(id).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND)); }
}
