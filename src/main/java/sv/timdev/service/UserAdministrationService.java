package sv.timdev.service;

import java.util.*;
import java.util.stream.Collectors;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import sv.timdev.entity.*;
import sv.timdev.enums.RoleType;
import sv.timdev.repository.*;

@Service
@Transactional(readOnly = true)
public class UserAdministrationService {
    private final UserRepository users;
    private final PermissionRepository permissions;
    private final org.springframework.context.ApplicationEventPublisher events;
    public UserAdministrationService(UserRepository users, PermissionRepository permissions, org.springframework.context.ApplicationEventPublisher events) { this.users = users; this.permissions = permissions; this.events = events; }
    public record UserRow(Long id, String name, String username, String email, String phone, RoleType role,
            boolean active, String approvalLevel, int permissionCount, List<PermissionOption> permissions) {
        public UserRow(Long id, String name, String username, String email, String phone, RoleType role,
                boolean active, String approvalLevel, int permissionCount) {
            this(id,name,username,email,phone,role,active,approvalLevel,permissionCount,List.of());
        }
        /** Assigned entry/edit permissions, separate from read-only and status actions. */
        public List<String> getDataEntryModules() {
            Set<String> codes = permissions.stream().map(PermissionOption::name).collect(Collectors.toSet());
            Set<String> modules = new TreeSet<>();
            Map<String,String> entries = Map.of("COMPANY_TRUCK", "Big / small trucks", "DESTINATION", "Destinations",
                    "DESTINATION_SETTINGS", "Destination settings", "FUEL_REQUEST", "Fuel requests",
                    "SUB_TRUCK", "Sub trucks", "SETTING", "Settings", "USER", "Users");
            entries.forEach((prefix, label) -> {
                if (codes.contains(prefix + "_CREATE") || codes.contains(prefix + "_UPDATE")) modules.add(label);
            });
            if (codes.contains("SUB_TRUCK_EDIT_AFTER_APPROVED")) modules.add("Sub trucks");
            if (codes.contains("FUEL_REQUEST_USER_RECORD")) modules.add("Fuel requests");
            if (codes.contains("TEMPORARY_COMPANY_TRUCK_ACCESS")) modules.add("Temporary big trucks");
            if (codes.contains("TEMPORARY_COMPANY_SMALL_TRUCK_ACCESS")) modules.add("Temporary small trucks");
            if (codes.contains("TRUCK_MAINTENANCE_MANAGE")) modules.add("Truck maintenance");
            return List.copyOf(modules);
        }
    }
    public record PermissionOption(Long id, String name, String label, boolean selected) {}
    public record PermissionEditor(UserRow user, List<PermissionOption> options, Set<Long> selectedIds) {}
    public record PermissionChange(List<Long> permissionIds, List<Long> expectedPermissionIds) {}

    public record PermissionSource(Long id, String text) {}
    public record PermissionSources(List<PermissionSource> results, boolean more) {}
    public record PermissionSelection(Long id, String username, Set<Long> permissionIds) {}

    public PermissionSources permissionSources(String query, int page) {
        var result = search(query, null, "ALL", page, 20);
        return new PermissionSources(result.map(user -> new PermissionSource(user.id(),
                user.name() + " (@" + user.username() + ") · " + (user.role() == null ? "Unassigned" : user.role().getLabel())
                + " · " + user.permissionCount() + (user.permissionCount() == 1 ? " permission" : " permissions"))).getContent(), result.hasNext());
    }
    public PermissionSelection permissionSelection(Long id) {
        User user = users.findById(id).orElseThrow(() -> missing());
        return new PermissionSelection(user.getId(), user.getUsername(), ids(user));
    }

    public Page<UserRow> search(String query, RoleType role, String status, int page, int size) {
        if (page < 0 || page > 1_000_000 || !List.of(10, 20, 50, 100).contains(size)) throw bad("Invalid page or page size.");
        if (query != null && query.length() > 200) throw bad("Search must be 200 characters or fewer.");
        if (!List.of("ALL", "ACTIVE", "INACTIVE").contains(status)) throw bad("Invalid account status.");
        Boolean active = "ALL".equals(status) ? null : "ACTIVE".equals(status);
        String term = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        // Escape SQL LIKE wildcards so the search is literal.
        String pattern = "%" + term.replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
        return users.searchAdministration(pattern, role, active, PageRequest.of(page, size, Sort.by("id").descending())).map(this::row);
    }
    public PermissionEditor editor(Long id) {
        User user = users.findById(id).orElseThrow(() -> missing());
        Set<Long> selected = ids(user);
        var options = permissions.findAll().stream().sorted(Comparator.comparing(p -> label(p), String.CASE_INSENSITIVE_ORDER))
                .map(p -> new PermissionOption(p.getId(), p.getName(), label(p), selected.contains(p.getId()))).toList();
        return new PermissionEditor(row(user), options, selected);
    }
    @Transactional
    public UserRow updatePermissions(Long id, PermissionChange change) {
        if (change == null || change.permissionIds() == null || change.expectedPermissionIds() == null) throw bad("Permission selections are required.");
        var requested = validateIds(change.permissionIds()); var expected = validateIds(change.expectedPermissionIds());
        User user = users.lockForPermissionUpdate(id).orElseThrow(() -> missing());
        var current = users.findPermissionsByUserId(id).stream().map(Permission::getId).collect(Collectors.toSet());
        if (!current.equals(expected)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Permissions changed since this modal opened. Reload permissions and try again.");
        var selected = permissions.findAllById(requested);
        if (selected.size() != requested.size()) throw bad("One or more permissions no longer exist. Reload permissions.");
        boolean changed = !current.equals(requested);
        if (changed) user.setPermissionVersion(Math.incrementExact(users.findPermissionVersionById(id).orElse(user.getPermissionVersion())));
        user.setPermissions(new HashSet<>(selected));
        users.save(user);
        if (changed) events.publishEvent(new UserPermissionsChanged(user.getId()));
        return row(user);
    }
    private Set<Long> validateIds(List<Long> values) {
        if (values.size() > 2000 || values.stream().anyMatch(id -> id == null || id <= 0)) throw bad("Invalid permission selection.");
        return new HashSet<>(values);
    }
    private Set<Long> ids(User user) { return user.getPermissions().stream().map(Permission::getId).collect(Collectors.toSet()); }
    private String label(Permission p) { return p.getDisplayName() == null || p.getDisplayName().isBlank() ? p.getName() : p.getDisplayName(); }
    private UserRow row(User user) {
        String name = ((user.getFirstName() == null ? "" : user.getFirstName()) + " " + (user.getLastName() == null ? "" : user.getLastName())).trim();
        return new UserRow(user.getId(), name.isBlank() ? (user.getUsername() == null || user.getUsername().isBlank() ? "User " + user.getId() : user.getUsername()) : name, user.getUsername(), user.getEmail(), user.getPhoneNumber(),
                user.getRole(), user.isActive(), user.getApprovalLevel() == null ? null : user.getApprovalLevel().name(), user.getPermissions().size(),
                user.getPermissions().stream().sorted(Comparator.comparing(this::label, String.CASE_INSENSITIVE_ORDER))
                        .map(p -> new PermissionOption(p.getId(), p.getName(), label(p), true)).toList());
    }
    private ResponseStatusException missing() { return new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found."); }
    private ResponseStatusException bad(String message) { return new ResponseStatusException(HttpStatus.BAD_REQUEST, message); }
}
