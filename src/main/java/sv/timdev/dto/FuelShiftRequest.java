package sv.timdev.dto;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;
@Getter @Setter
public class FuelShiftRequest {
    private List<BigDecimal> readings = new ArrayList<>();
    private List<Integer> cabinetNos = new ArrayList<>();
    private String overrideReason;
    private List<org.springframework.web.multipart.MultipartFile> photos = new ArrayList<>();
}
