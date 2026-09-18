package sv.timdev.util;

import java.util.Objects;

import sv.timdev.entity.CompanySmallTruck;
import sv.timdev.entity.TemporaryCompanySmallTruck;

/**
 * Match the same truck and the seven requested fields, including the status
 * before deduction.
 */
public final class CompanySmallTruckRecordMatch {
    private CompanySmallTruckRecordMatch() {
    }

    public static boolean matches(TemporaryCompanySmallTruck temporary, CompanySmallTruck company) {

        return Objects.equals(temporary.getDate(), company.getDate())
                && temporary.getTruck() != null && company.getTruck() != null
                && text(temporary.getTruck().getLicensePlate()).equals(
                        text(company.getTruck().getLicensePlate()))
                && text(temporary.getTotalDestination()).equals(
                        text(company.getTotalDestination()))
                && number(temporary.getTotalKm(), company.getTotalKm())
                && text(temporary.getMeasurement()).equals(
                        text(company.getMeasurement()))
                && Math.round(temporary.getLitreQuantity()) == Math.round(company.getLitreQuantity())
                && Math.round(temporary.getTotalOilsChange()) == Math.round(company.getTotalOilsChange())
                && temporary.getStatus() != null
                && temporary.getStatus() == company.getStatus();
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
