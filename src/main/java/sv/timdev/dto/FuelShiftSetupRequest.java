package sv.timdev.dto;

import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter @Setter
public class FuelShiftSetupRequest {
    public static final int MAX_USERS = 100;
    public static final int MAX_CABINETS = 100;
    private List<Row> rows = new ArrayList<>();

    @Getter @Setter
    public static class Row {
        private Long userId;
        private List<Integer> cabinetNos = new ArrayList<>();
        private boolean allowPhotos;
    }
}
