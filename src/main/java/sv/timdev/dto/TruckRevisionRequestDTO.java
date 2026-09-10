package sv.timdev.dto;

import jakarta.validation.constraints.NotBlank;

public class TruckRevisionRequestDTO {
    @NotBlank(message = "Total destination is required")
    private String totalDestination;
    private Double totalKm;

    public String getTotalDestination() { return totalDestination; }
    public void setTotalDestination(String totalDestination) { this.totalDestination = totalDestination; }
    public Double getTotalKm() { return totalKm; }
    public void setTotalKm(Double totalKm) { this.totalKm = totalKm; }
}
