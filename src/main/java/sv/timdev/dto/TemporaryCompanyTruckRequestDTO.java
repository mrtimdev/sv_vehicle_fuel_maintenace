package sv.timdev.dto;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class TemporaryCompanyTruckRequestDTO {
    private Long id;

    @NotNull(message = "Date is required")
    @DateTimeFormat(pattern = "MMM dd, yyyy")
    private LocalDate date;

    @NotNull(message = "Deduction Date is required")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate deductionDate;
    public LocalDate getDeductionDate() { return deductionDate; }
    public void setDeductionDate(LocalDate value) { deductionDate = value; }

    @NotNull(message = "Truck is required")
    private Long truckId;

    @NotBlank(message = "Total Destination is required")
    private String totalDestination;

    @NotNull(message = "Measurement is required")
    private Long measurementId;

    private Measurement measurement;
    private Double totalKm;
    private Double average;
    private Double litreQuantity;
    private Double totalOilsChange;
    private String otherOils;

    @Size(max = 500, message = "Note cannot exceed 500 characters")
    private String note;

    @NotNull(message = "Status is required")
    private Status status = Status.PENDING;

    // Excel uses a license plate instead of a database ID.
    private String licensePlate;
}
