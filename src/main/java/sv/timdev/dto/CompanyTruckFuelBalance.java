package sv.timdev.dto;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Locale;

public record CompanyTruckFuelBalance(BigDecimal loanQuantity, BigDecimal remainingQuantity) {
    public static CompanyTruckFuelBalance from(Double totalOilsChange, BigDecimal loanQuantity,
            BigDecimal usedQuantity) {
        BigDecimal oil = totalOilsChange != null && Double.isFinite(totalOilsChange)
                ? BigDecimal.valueOf(totalOilsChange).setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;
        return new CompanyTruckFuelBalance(loanQuantity, oil.subtract(usedQuantity).max(BigDecimal.ZERO));
    }

    public boolean isDepleted() {
        return remainingQuantity.signum() <= 0;
    }

    public String getLoanQuantityFormat() {
        return litres(loanQuantity);
    }

    public String getRemainingQuantityFormat() {
        return litres(remainingQuantity);
    }

    private String litres(BigDecimal quantity) {
        return quantity.signum() == 0 ? "0 L" : String.format(Locale.ROOT, "%,.0f L", quantity);
    }
}
