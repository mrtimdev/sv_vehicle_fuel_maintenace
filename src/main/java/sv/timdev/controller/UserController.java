package sv.timdev.controller;

import java.util.List;
import java.util.Arrays;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.validation.Valid;
import sv.timdev.dto.CustomUserDetails;
import sv.timdev.entity.User;
import sv.timdev.enums.ApprovalLevel;
import sv.timdev.enums.RoleType;
import sv.timdev.enums.MenuPermission;
import sv.timdev.service.PermissionService;
import sv.timdev.service.UserService;

@Controller
@RequestMapping("/admin/users")
@PreAuthorize("hasRole('ADMIN')")
public class UserController {
    
    @Autowired
    private UserService userService;

    @Autowired private PermissionService permissionService;
    @Autowired private sv.timdev.service.UserAdministrationService administration;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @ModelAttribute("menuPermissionNames")
    @PreAuthorize("isAuthenticated()")
    public List<String> menuPermissionNames() {
        return Arrays.stream(MenuPermission.values()).map(Enum::name).toList();
    }
    
    @GetMapping
    public String listUsers(Model model, @RequestParam(defaultValue = "") String query,
            @RequestParam(required = false) RoleType role, @RequestParam(defaultValue = "ALL") String status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        var result = administration.search(query, role, status, page, size);
        if (page > 0 && page >= result.getTotalPages()) {
            page = Math.max(0, result.getTotalPages() - 1);
            result = administration.search(query, role, status, page, size);
        }
        model.addAttribute("users", result.getContent()); model.addAttribute("userPage", result);
        model.addAttribute("roleTypes", RoleType.values()); model.addAttribute("query", query);
        model.addAttribute("selectedRole", role); model.addAttribute("accountStatus", status);
        model.addAttribute("currentPage", page); model.addAttribute("pageSize", size);
        model.addAttribute("paginationStart", (page / 10) * 10);
        model.addAttribute("paginationEnd", Math.min(result.getTotalPages(), (page / 10) * 10 + 10));
        return "admin/users/list";
    }

    @GetMapping("/permission-sources")
    @org.springframework.web.bind.annotation.ResponseBody
    public sv.timdev.service.UserAdministrationService.PermissionSources permissionSources(
            @RequestParam(defaultValue = "") String query, @RequestParam(defaultValue = "0") int page) {
        return administration.permissionSources(query, page);
    }

    @GetMapping("/{id}/permission-selection")
    @org.springframework.web.bind.annotation.ResponseBody
    public sv.timdev.service.UserAdministrationService.PermissionSelection permissionSelection(@PathVariable Long id) {
        return administration.permissionSelection(id);
    }

    @GetMapping("/{id}/permissions")
    public String permissionModal(@PathVariable Long id, Model model) {
        model.addAttribute("editor", administration.editor(id));
        return "admin/users/permissions :: editor";
    }

    @PostMapping("/{id}/permissions")
    @org.springframework.web.bind.annotation.ResponseBody
    public sv.timdev.service.UserAdministrationService.UserRow savePermissions(@PathVariable Long id,
            @org.springframework.web.bind.annotation.RequestBody sv.timdev.service.UserAdministrationService.PermissionChange change) {
        return administration.updatePermissions(id, change);
    }

    @GetMapping("/create")
    public String showCreateForm(Model model) {
        model.addAttribute("user", new User());
        model.addAttribute("roleTypes", RoleType.values());
        model.addAttribute("permissions", permissionService.findAll());
        return "admin/users/form";
    }
    
    @PostMapping("/create")
    public String createUser(@Valid @ModelAttribute("user") User user, BindingResult result,
                           @RequestParam(required = false) List<Long> permissionIds, Model model) {
        user.setId(null);
        user.setPermissions(permissionService.findByIds(permissionIds));
        if (result.hasErrors()) {
            model.addAttribute("roleTypes", RoleType.values());
            model.addAttribute("permissions", permissionService.findAll());
            return "admin/users/form";
        }
    
        if (userService.existsByUsername(user.getUsername())) {
            model.addAttribute("usernameError", "Username already exists");
            model.addAttribute("roleTypes", RoleType.values());
            model.addAttribute("permissions", permissionService.findAll());
            return "admin/users/form";
        }
        
        if (userService.existsByEmail(user.getEmail())) {
            model.addAttribute("emailError", "Email already exists");
            model.addAttribute("roleTypes", RoleType.values());
            model.addAttribute("permissions", permissionService.findAll());
            return "admin/users/form";
        }

        userService.saveUser(user);
        return "redirect:/admin/users?success=created";
    }

    @GetMapping("/profile")
    @PreAuthorize("isAuthenticated()")
    public String showProfileForm(@AuthenticationPrincipal CustomUserDetails userDetails, Model model) {
        User user = userDetails.getUser();
        
        model.addAttribute("user", user);
        return "admin/users/profile";
    }
    
    @GetMapping("/edit/{id}")
    public String showEditForm(@PathVariable Long id, Model model) {
        User user = userService.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Invalid user ID: " + id));
        
        model.addAttribute("user", user);
        model.addAttribute("roleTypes", RoleType.values());
        model.addAttribute("permissions", permissionService.findAll());
        return "admin/users/form";
    }

    @PostMapping("/profile/{id}")
    @PreAuthorize("isAuthenticated()")
    public String updateUserProfile(@PathVariable Long id, 
                           @Valid @ModelAttribute("user") User userDetails,
                           BindingResult result, @AuthenticationPrincipal CustomUserDetails currentUser, Model model) {
        if (result.hasErrors()) {
            return "admin/users/profile";
        }
        
        User existingUser = currentUser.getUser();
        
        // Check if username is changed and already exists
        if (!existingUser.getUsername().equals(userDetails.getUsername()) && 
            userService.existsByUsername(userDetails.getUsername())) {
            model.addAttribute("usernameError", "Username already exists");
            return "admin/users/profile";
        }
        
        // Check if email is changed and already exists
        if (!existingUser.getEmail().equals(userDetails.getEmail()) && 
            userService.existsByEmail(userDetails.getEmail())) {
            model.addAttribute("emailError", "Email already exists");
            return "admin/users/profile";
        }
        
        // Update user details
        existingUser.setFirstName(userDetails.getFirstName());
        existingUser.setLastName(userDetails.getLastName());
        existingUser.setEmail(userDetails.getEmail());
        existingUser.setUsername(userDetails.getUsername());
        existingUser.setPhoneNumber(userDetails.getPhoneNumber());
        existingUser.setActive(userDetails.isActive());
        
        // Only update password if it's not empty
        if (userDetails.getPassword() != null && !userDetails.getPassword().isEmpty()) {
            existingUser.setPassword(passwordEncoder.encode(userDetails.getPassword()));
        }
        
        userService.updateUser(existingUser);
        return "redirect:/dashboard";
    }
    
    @PostMapping("/edit/{id}")
    public String updateUser(@PathVariable Long id, 
                           @Valid @ModelAttribute("user") User userDetails, BindingResult result,
                           @RequestParam(required = false) List<Long> permissionIds, Model model) {
        userDetails.setId(id);
        userDetails.setPermissions(permissionService.findByIds(permissionIds));
        if (result.hasErrors()) {
            model.addAttribute("roleTypes", RoleType.values());
            model.addAttribute("permissions", permissionService.findAll());
            return "admin/users/form";
        }
        
        User existingUser = userService.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Invalid user ID: " + id));
        
        // Check if username is changed and already exists
        if (!existingUser.getUsername().equals(userDetails.getUsername()) && 
            userService.existsByUsername(userDetails.getUsername())) {
            model.addAttribute("usernameError", "Username already exists");
            model.addAttribute("roleTypes", RoleType.values());
            model.addAttribute("permissions", permissionService.findAll());
            return "admin/users/form";
        }
        
        // Check if email is changed and already exists
        if (!existingUser.getEmail().equals(userDetails.getEmail()) && 
            userService.existsByEmail(userDetails.getEmail())) {
            model.addAttribute("emailError", "Email already exists");
            model.addAttribute("roleTypes", RoleType.values());
            model.addAttribute("permissions", permissionService.findAll());
            return "admin/users/form";
        }
        
        // Update user details
        existingUser.setFirstName(userDetails.getFirstName());
        existingUser.setLastName(userDetails.getLastName());
        existingUser.setEmail(userDetails.getEmail());
        existingUser.setUsername(userDetails.getUsername());
        existingUser.setPhoneNumber(userDetails.getPhoneNumber());
        existingUser.setActive(userDetails.isActive());

        // Update role
        existingUser.setRole(userDetails.getRole());
        
        // Only update password if it's not empty
        if (userDetails.getPassword() != null && !userDetails.getPassword().isEmpty()) {
            existingUser.setPassword(passwordEncoder.encode(userDetails.getPassword()));
        }

        userService.updateUserWithPermissions(existingUser, userDetails.getPermissions());
        return "redirect:/admin/users?success=updated";
    }
    
    @PostMapping("/toggle-status/{id}")
    public String toggleUserStatus(@PathVariable Long id) {
        User user = userService.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Invalid user ID: " + id));
        
        user.setActive(!user.isActive());
        userService.updateUser(user);
        
        return "redirect:/admin/users?success=status_updated";
    }
    
    @GetMapping("/assign-level/{id}")
    public String showAssignLevelForm(@PathVariable Long id, @AuthenticationPrincipal CustomUserDetails userDetails, RedirectAttributes redirectAttributes, Model model) {
        User user = userService.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Invalid user ID: " + id));
        if (user.getRole() == RoleType.USER) {
            redirectAttributes.addFlashAttribute("error", "An Assign Level Is Not Allowed, Please, check the user's role!");
            return "redirect:/admin/users?error=access_denied";
        }
        model.addAttribute("user", user);
        model.addAttribute("approvalLevels", new String[]{"LEVEL_1", "LEVEL_2", "LEVEL_3"});
        return "admin/users/assign-level";
    }
    
    @PostMapping("/assign-level/{id}")
    public String assignApprovalLevel(@PathVariable Long id,
                                    @RequestParam ApprovalLevel approvalLevel,  RedirectAttributes redirectAttributes) {
        User user = userService.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Invalid user ID: " + id));
        
        // Store approval level in a custom field or extend User entity
        // For now, we'll use a placeholder approach
        userService.assignApprovalLevel(user, approvalLevel);
        redirectAttributes.addFlashAttribute("success", user.fullName()+" has assigned to -> "+ approvalLevel);
        
        return "redirect:/admin/users?success=level_assigned";
    }
}
