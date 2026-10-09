package sv.timdev.dto;

import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;
import sv.timdev.enums.TruckMaintenanceStatus;
import sv.timdev.enums.TruckMaintenanceType;

@Getter @Setter
public class TruckMaintenanceFilter {
    private String q="";
    private TruckMaintenanceStatus status;
    private TruckMaintenanceType type;
    private String department="";
    private String model="";
    @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) private LocalDate startDate;
    @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) private LocalDate endDate;
    private int page=0;
    private String size="25";
}
