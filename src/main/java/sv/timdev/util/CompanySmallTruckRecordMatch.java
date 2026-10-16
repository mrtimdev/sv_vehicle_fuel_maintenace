package sv.timdev.util;

import java.util.Objects;

import sv.timdev.entity.CompanySmallTruck;
import sv.timdev.entity.TemporaryCompanySmallTruck;

/**
 * Match deduction date and the six remaining business fields, independent of status, notes and audit fields.
 */
public final class CompanySmallTruckRecordMatch {
    private CompanySmallTruckRecordMatch() {
    }

    public static boolean matches(TemporaryCompanySmallTruck temporary, CompanySmallTruck company) {

        return temporary.getDeductionDate() != null
                && Objects.equals(temporary.getDeductionDate(), company.getDeductionDate())
                && temporary.getTruck() != null && company.getTruck() != null
                && text(temporary.getTruck().getLicensePlate()).equals(
                        text(company.getTruck().getLicensePlate()))
                && text(temporary.getTotalDestination()).equals(
                        text(company.getTotalDestination()))
                && number(temporary.getTotalKm(), company.getTotalKm())
                && text(temporary.getMeasurement()).equals(
                        text(company.getMeasurement()))
                && roundedNumber(temporary.getLitreQuantity(), company.getLitreQuantity())
                && roundedNumber(temporary.getTotalOilsChange(), company.getTotalOilsChange());
    }

    private static String text(String value) {
        return value == null ? "" : value.trim().replaceAll("\\s+", " ");
    }

    private static boolean roundedNumber(Double left, Double right) {
        if (left == null || right == null) return left == null && right == null;
        return Math.round(left) == Math.round(right);
    }

    private static boolean number(Double left, Double right) {
        if (left == null || right == null) {
            return left == null && right == null;
        }
        return left.doubleValue() == right.doubleValue();
    }
}
