package sv.timdev.dto;

import java.time.LocalDate;
import jakarta.validation.constraints.NotNull;
import org.springframework.format.annotation.DateTimeFormat;

public class FuelLoanRequest {
    @NotNull(message = "Date is required")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate date;
    @NotNull(message = "Select a truck")
    private Long truckId;
    @NotNull(message = "Quantity is required")
    @jakarta.validation.constraints.DecimalMin(value = "0.01", message = "Quantity must be greater than zero")
    @jakarta.validation.constraints.Digits(integer = 10, fraction = 2, message = "Quantity allows up to 10 digits and 2 decimal places")
    private java.math.BigDecimal quantity;

    public java.math.BigDecimal getQuantity() {
        return quantity;
    }

    public void setQuantity(java.math.BigDecimal quantity) {
        this.quantity = quantity;
    }

    public LocalDate getDate() {
        return date;
    }

    public void setDate(LocalDate date) {
        this.date = date;
    }

    public Long getTruckId() {
        return truckId;
    }

    public void setTruckId(Long truckId) {
        this.truckId = truckId;
    }
}
