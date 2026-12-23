package sv.timdev.entity;

import java.time.LocalDate;
import java.time.LocalDateTime;
import sv.timdev.dto.Status;
import sv.timdev.enums.CheckStatus;
import sv.timdev.enums.ClearSource;
import sv.timdev.enums.ClearStatus;

/** Common fields used by Duplicate Data. IDs are unique only within each fleet. */
public interface DuplicateTrip {
    Long getId();
    Truck getTruck();
    LocalDate getDate();
    LocalDate getDeductionDate();
    String getTotalDestination();
    Double getTotalKm();
    Double getTotalOilsChange();
    Status getStatus();
    CheckStatus getCheckStatus();
    void setCheckStatus(CheckStatus status);
    User getCheckedBy();
    void setCheckedBy(User user);
    LocalDateTime getCheckedAt();
    void setCheckedAt(LocalDateTime at);
    ClearStatus getClearStatus();
    void setClearStatus(ClearStatus status);
    ClearSource getClearSource();
    void setClearSource(ClearSource source);
    User getClearedBy();
    void setClearedBy(User user);
    LocalDateTime getClearedAt();
    void setClearedAt(LocalDateTime at);
}
