package sv.timdev.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import sv.timdev.entity.FuelShift;

public record FuelShiftDetailReport(FuelShift shift, Group companyTrucks, Group smallTrucks) {
    public record Row(Long id, LocalDate date, String plate, Status status,
            BigDecimal fuel, BigDecimal loan, BigDecimal remaining, String destination, Double kilometres, String note) {
        public Row(Long id, LocalDate date, String plate, Status status, BigDecimal fuel, BigDecimal loan, BigDecimal remaining) {
            this(id, date, plate, status, fuel, loan, remaining, null, null, null);
        }
    }
    public record Group(List<Row> rows, BigDecimal fuel, BigDecimal loan, BigDecimal remaining) {
        public static Group from(List<Row> rows) {
            return new Group(rows, rows.stream().map(Row::fuel).reduce(BigDecimal.ZERO, BigDecimal::add),
                    rows.stream().map(Row::loan).reduce(BigDecimal.ZERO, BigDecimal::add),
                    rows.stream().map(Row::remaining).reduce(BigDecimal.ZERO, BigDecimal::add));
        }
    }
    public int recordCount() { return companyTrucks.rows().size() + smallTrucks.rows().size(); }
    public BigDecimal fuel() { return companyTrucks.fuel().add(smallTrucks.fuel()); }
    public BigDecimal loan() { return companyTrucks.loan().add(smallTrucks.loan()); }
    public BigDecimal remaining() { return companyTrucks.remaining().add(smallTrucks.remaining()); }
    public BigDecimal difference() { return shift.getGrandTotal() == null ? null : shift.getGrandTotal().subtract(remaining()); }
}
