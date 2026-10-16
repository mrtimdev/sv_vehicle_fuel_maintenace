package sv.timdev.util;

import java.util.Objects;

import sv.timdev.entity.CompanyTruck;
import sv.timdev.entity.TemporaryCompanyTruck;

/**
 * Compare deduction date and the eight remaining business fields, independent of notes, audit fields and
 * status.
 */
public final class CompanyTruckRecordMatch {
    private CompanyTruckRecordMatch() {
    }

    public static boolean matches(TemporaryCompanyTruck temporary, CompanyTruck company) {

        return temporary.getDeductionDate() != null
                && Objects.equals(temporary.getDeductionDate(), company.getDeductionDate())
                && temporary.getTruck() != null && company.getTruck() != null
                && text(temporary.getTruck().getLicensePlate()).equals(
                        text(company.getTruck().getLicensePlate()))
                && text(temporary.getTotalDestination()).equals(
                        text(company.getTotalDestination()))
                && number(temporary.getTotalKm(), company.getTotalKm())
                && number(temporary.getAverage(), company.getAverage())
                && temporary.getMeasurement() == company.getMeasurement()
                && roundedNumber(temporary.getLitreQuantity(), company.getLitreQuantity())
                && Objects.equals(temporary.getOtherOils(), company.getOtherOils())
                && roundedNumber(temporary.getTotalOilsChange(), company.getTotalOilsChange());
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }

    private static boolean roundedNumber(Double left, Double right) {
        if (left == null || right == null)
            return left == null && right == null;
        return Math.round(left) == Math.round(right);
    }

    private static boolean number(Double left, Double right) {
        if (left == null || right == null) {
            return left == null && right == null;
        }
        return left.doubleValue() == right.doubleValue();
    }
}
