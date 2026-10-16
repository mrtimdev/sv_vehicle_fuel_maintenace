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
public class TemporaryCompanySmallTruckRequestDTO {
    private Long id;

    @NotNull(message = "Date is required")
    @DateTimeFormat(pattern = "MMM dd, yyyy")
    private LocalDate date;

    @NotNull(message = "Deduction Date is required")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate deductionDate;

    @jakarta.validation.constraints.Min(value = 0, message = "KHB invoice quantity must be non-negative")
    private Integer khb;

    @jakarta.validation.constraints.Min(value = 0, message = "COKE invoice quantity must be non-negative")
    private Integer coke;

    @jakarta.validation.constraints.Min(value = 0, message = "FSMCG invoice quantity must be non-negative")
    private Integer fsmcg;

    @jakarta.validation.constraints.Min(value = 0, message = "OTHER invoice quantity must be non-negative")
    private Integer other;

    @NotNull(message = "Truck is required")
    private Long truckId;

    @NotBlank(message = "Total Destination is required")
    private String totalDestination;

    private String measurement;
    private Double totalKm;
    private Double litreQuantity;

    @NotNull(message = "Total Fuel is required")
    private Double totalOilsChange;

    @Size(max = 500, message = "Note cannot exceed 500 characters")
    private String note;

    @NotNull(message = "Status is required")
    private Status status = Status.PENDING;

    // Excel uses a license plate instead of a database ID.
    private String licensePlate;
}
