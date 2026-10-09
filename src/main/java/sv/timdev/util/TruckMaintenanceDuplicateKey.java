package sv.timdev.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import sv.timdev.entity.TruckMaintenance;

/** Identity excludes model/year and workflow fields; balance is derived from the KM inputs. */
public final class TruckMaintenanceDuplicateKey {
    private TruckMaintenanceDuplicateKey() {}
    public static String department(String value) {
        return value==null ? "" : value.replaceAll("^ +| +$", "");
    }
    public static String of(TruckMaintenance record) {
        return of(record,java.util.EnumSet.allOf(sv.timdev.enums.TruckMaintenanceDuplicateField.class));
    }
    public static String of(TruckMaintenance record,java.util.Set<sv.timdev.enums.TruckMaintenanceDuplicateField> fields) {
        String canonical=java.util.Arrays.stream(sv.timdev.enums.TruckMaintenanceDuplicateField.values()).filter(fields::contains)
            .map(field->value(record,field))
            .map(value->HexFormat.of().withUpperCase().formatHex(value.getBytes(StandardCharsets.UTF_8)))
            .collect(Collectors.joining("|"));
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8)));
        } catch(NoSuchAlgorithmException e) { throw new IllegalStateException("SHA-256 is unavailable",e); }
    }
    public static String value(TruckMaintenance r,sv.timdev.enums.TruckMaintenanceDuplicateField field) {
        return switch(field){
            case REQUEST_DATE -> r.getRequestDate().toString();
            case TRUCK -> r.getTruck().getId().toString();
            case DEPARTMENT -> department(r.getDepartment());
            case INTERVAL_KM -> km(r.getIntervalKm());
            case CURRENT_KM -> km(r.getCurrentKm());
            case LAST_CHANGE_DATE -> r.getLastChangeDate()==null ? "" : r.getLastChangeDate().toString();
            case LAST_CHANGE_KM -> km(r.getLastChangeKm());
            case NEXT_RANGE -> km(r.getNextRange());
            case MAINTENANCE_TYPE -> r.getMaintenanceType().name();
        };
    }
    private static String km(BigDecimal value) { return value.setScale(3,RoundingMode.HALF_UP).toPlainString(); }
}
