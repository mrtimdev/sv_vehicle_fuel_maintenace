package sv.timdev.util;

import java.util.Objects;

import sv.timdev.entity.CompanyTruck;
import sv.timdev.entity.TemporaryCompanyTruck;

/**
 * Compare the nine business fields, independent of notes, audit fields and
 * status.
 */
public final class CompanyTruckRecordMatch {
    private CompanyTruckRecordMatch() {
    }

    public static boolean matches(TemporaryCompanyTruck temporary, CompanyTruck company) {

        return Objects.equals(temporary.getDate(), company.getDate())
                && temporary.getTruck() != null && company.getTruck() != null
                && text(temporary.getTruck().getLicensePlate()).equals(
                        text(company.getTruck().getLicensePlate()))
                && text(temporary.getTotalDestination()).equals(
                        text(company.getTotalDestination()))
                && number(temporary.getTotalKm(), company.getTotalKm())
                && number(temporary.getAverage(), company.getAverage())
                && temporary.getMeasurement() == company.getMeasurement()
                && Math.round(temporary.getLitreQuantity()) == Math.round(company.getLitreQuantity())
                && text(temporary.getOtherOils()).equals(
                        text(company.getOtherOils()))
                && Math.round(temporary.getTotalOilsChange()) == Math.round(company.getTotalOilsChange());
    }

    private static String text(String value) {
        return value == null ? "" : value.trim().replaceAll("\\s+", " ");
    }

    private static boolean number(Double left, Double right) {
        if (left == null || right == null) {
            return left == null && right == null;
        }
        return left.doubleValue() == right.doubleValue();
    }
}
