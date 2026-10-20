package sv.timdev.entity;


import java.util.HashSet;
import java.util.Set;

import org.hibernate.envers.Audited;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import sv.timdev.enums.ApprovalLevel;
import sv.timdev.enums.RoleType;
import sv.timdev.enums.UserType;


@Entity
@org.hibernate.annotations.DynamicUpdate
@Audited
@Table(name = "users", uniqueConstraints = {
    @UniqueConstraint(columnNames = "username"),
    @UniqueConstraint(columnNames = "email")
})
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @jakarta.persistence.Column(name = "permission_version")
    private Long permissionVersion = 0L;

    public long getPermissionVersion() { return permissionVersion == null ? 0L : permissionVersion; }
    public void setPermissionVersion(long version) { this.permissionVersion = version; }

    private String email;
    private String username;
    private String password;
    @Enumerated(EnumType.STRING)
    private RoleType role;

    @Enumerated(EnumType.STRING)
    private UserType userType;

    @Enumerated(EnumType.STRING)
    private ApprovalLevel approvalLevel;

    private String firstName;
    private String lastName;
    private String phoneNumber;
    private boolean active = true;

    @ManyToMany(fetch = FetchType.EAGER)
    @JoinTable(
        name = "user_permissions",
        joinColumns = @jakarta.persistence.JoinColumn(name = "user_id"),
        inverseJoinColumns = @jakarta.persistence.JoinColumn(name = "permission_id")
    )
    private Set<Permission> permissions = new HashSet<>();

    @jakarta.persistence.ElementCollection(fetch = FetchType.EAGER)
    @jakarta.persistence.CollectionTable(name="user_fuel_cabinets", joinColumns=@jakarta.persistence.JoinColumn(name="user_id"),
        uniqueConstraints=@UniqueConstraint(columnNames={"user_id","cabinet_no"}))
    @jakarta.persistence.Column(name="cabinet_no", nullable=false)
    private Set<Integer> fuelCabinetNos = new java.util.TreeSet<>();

    @jakarta.persistence.Column(name="fuel_shift_photos_allowed", nullable=false)
    private boolean fuelShiftPhotosAllowed;

    @jakarta.persistence.Column(name="fuel_shift_setup_confirmed", nullable=false, columnDefinition="boolean default false")
    private boolean fuelShiftSetupConfirmed;

    public boolean isFuelShiftSetupConfirmed() { return fuelShiftSetupConfirmed; }
    public void setFuelShiftSetupConfirmed(boolean confirmed) { fuelShiftSetupConfirmed = confirmed; }

    public Set<Integer> getFuelCabinetNos() { return fuelCabinetNos; }
    public void setFuelCabinetNos(Set<Integer> cabinets) { fuelCabinetNos = new java.util.TreeSet<>(cabinets); }
    public boolean isFuelShiftPhotosAllowed() { return fuelShiftPhotosAllowed; }
    public void setFuelShiftPhotosAllowed(boolean allowed) { fuelShiftPhotosAllowed = allowed; }

    // Constructors
    public User() {}

    public User(String username, String email, String password, UserType userType, RoleType role) {
        this.username = username;
        this.email = email;
        this.password = password;
        this.userType = userType;
        this.role = role;
    }

    public ApprovalLevel getApprovalLevel() { 
        return approvalLevel;
    }
    
    public void setApprovalLevel(ApprovalLevel approvalLevel) {
        this.approvalLevel = approvalLevel;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public RoleType getRole() {
        return role;
    }

    public void setRole(RoleType role) {
        this.role = role;
    }

    public UserType getUserType() {
        return userType;
    }

    public void setUserType(UserType userType) {
        this.userType = userType;
    }

    public String getFirstName() {
        return firstName;
    }

    public void setFirstName(String firstName) {
        this.firstName = firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public void setLastName(String lastName) {
        this.lastName = lastName;
    }

    public String fullName() {
        return this.firstName +" "+ this.lastName;
    }

    public String getPhoneNumber() {
        return phoneNumber;
    }

    public void setPhoneNumber(String phoneNumber) {
        this.phoneNumber = phoneNumber;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public Set<Permission> getPermissions() {
        return permissions;
    }

    public void setPermissions(Set<Permission> permissions) {
        this.permissions = permissions;
    }

    // Getters and Setters
    // ... (all getters and setters for the fields)
}