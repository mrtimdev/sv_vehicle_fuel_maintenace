package sv.timdev.dto;

import java.time.LocalDate;
import java.util.List;

import sv.timdev.entity.*;

public record TemporaryTruckSyncMatch(Long temporaryId, Long companyId, LocalDate date,
        String licensePlate, String destination, List<Field> fields) {
    public record Field(String label, String temporaryValue, String companyValue) {}
    public record Preview(List<TemporaryTruckSyncMatch> matches, int pendingCount, boolean limitReached) {}

    private static Field field(String label, Object temporary, Object company) {
        return new Field(label, temporary == null ? "—" : temporary.toString(), company == null ? "—" : company.toString());
    }

    public static TemporaryTruckSyncMatch from(TemporaryCompanyTruck t, CompanyTruck c) {
        return new TemporaryTruckSyncMatch(t.getId(), c.getId(), t.getDeductionDate(), t.getTruck().getLicensePlate(),
                t.getTotalDestination(), List.of(
                    field("Deduction Date", t.getDeductionDate(), c.getDeductionDate()),
                    field("License plate", t.getTruck().getLicensePlate(), c.getTruck().getLicensePlate()),
                    field("Destination", t.getTotalDestination(), c.getTotalDestination()),
                    field("Total KM", t.getTotalKm(), c.getTotalKm()),
                    field("Average", t.getAverage(), c.getAverage()),
                    field("Measurement", t.getMeasurement(), c.getMeasurement()),
                    field("Fuel quantity (L)", t.getLitreQuantity(), c.getLitreQuantity()),
                    field("Other oils", t.getOtherOils(), c.getOtherOils()),
                    field("Total fuel (L)", t.getTotalOilsChange(), c.getTotalOilsChange())));
    }

    public static TemporaryTruckSyncMatch from(TemporaryCompanySmallTruck t, CompanySmallTruck c) {
        return new TemporaryTruckSyncMatch(t.getId(), c.getId(), t.getDeductionDate(), t.getTruck().getLicensePlate(),
                t.getTotalDestination(), List.of(
                    field("Deduction Date", t.getDeductionDate(), c.getDeductionDate()),
                    field("License plate", t.getTruck().getLicensePlate(), c.getTruck().getLicensePlate()),
                    field("Destination", t.getTotalDestination(), c.getTotalDestination()),
                    field("Total KM", t.getTotalKm(), c.getTotalKm()),
                    field("Measurement", t.getMeasurement(), c.getMeasurement()),
                    field("Fuel quantity (L)", t.getLitreQuantity(), c.getLitreQuantity()),
                    field("Total fuel (L)", t.getTotalOilsChange(), c.getTotalOilsChange())));
    }
}
