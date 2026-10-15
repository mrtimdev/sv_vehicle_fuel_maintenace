package sv.timdev.util;

import java.io.IOException;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.apache.poi.ss.usermodel.*;
import org.springframework.web.multipart.MultipartFile;
import sv.timdev.dto.CompanySmallTruckRequestDTO;

/** Small-truck import format (legacy A-H plus optional deduction date and invoice columns I-M), with records beginning at Excel row 4. */
public final class CompanySmallTruckExcelReader {
    private CompanySmallTruckExcelReader() {}

    public record ImportRow(int number, CompanySmallTruckRequestDTO dto, String error) {}

    public static List<ImportRow> read(MultipartFile file) throws IOException {
        List<ImportRow> rows = new ArrayList<>();
        try (var input = file.getInputStream(); Workbook workbook = WorkbookFactory.create(input)) {
            Sheet sheet = workbook.getSheetAt(0);
            FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();
            evaluator.setIgnoreMissingWorkbooks(true);
            for (int index = 3; index <= sheet.getLastRowNum(); index++) {
                Row row = sheet.getRow(index);
                if (row == null) continue;
                try {
                    String[] values = new String[13];
                    boolean empty = true;
                    for (int column = 0; column < values.length; column++) {
                        values[column] = value(row.getCell(column), evaluator);
                        empty &= values[column].isBlank();
                    }
                    if (empty) continue;
                    var dto = new CompanySmallTruckRequestDTO();
                    dto.setDate(parseDate(values[0]));
                    dto.setLicensePlate(values[1]);
                    dto.setSizeOfTruck(values[2]);
                    dto.setTotalDestination(values[3]);
                    dto.setTotalKm(parseKm(values[4]));
                    dto.setMeasurement(values[5]);
                    dto.setLitreQuantity(parseLitre(values[6]));
                    dto.setTotalOilsChange(parseLitre(values[7]));
                    dto.setDeductionDate(values[8].isBlank() ? null : parseDate(values[8]));
                    dto.setKhb(parseInvoiceQuantity(values[9]));
                    dto.setCoke(parseInvoiceQuantity(values[10]));
                    dto.setFsmcg(parseInvoiceQuantity(values[11]));
                    dto.setOther(parseInvoiceQuantity(values[12]));

                    rows.add(new ImportRow(index + 1, dto, null));
                } catch (RuntimeException ex) {
                    rows.add(new ImportRow(index + 1, null, ex.getMessage()));
                }
            }
        }
        return rows;
    }

    private static String value(Cell cell, FormulaEvaluator evaluator) {
        if (cell == null) return "";
        DataFormatter formatter = new DataFormatter(Locale.ENGLISH);
        CellType type = cell.getCellType();
        if (type == CellType.FORMULA) {
            try {
                CellValue evaluated = evaluator.evaluate(cell);
                if (evaluated != null && evaluated.getCellType() != CellType.ERROR) {
                    return switch (evaluated.getCellType()) {
                        case NUMERIC -> DateUtil.isCellDateFormatted(cell)
                                ? DateUtil.getLocalDateTime(evaluated.getNumberValue()).toLocalDate().toString()
                                : Double.toString(evaluated.getNumberValue());
                        case STRING -> evaluated.getStringValue().trim();
                        case BOOLEAN -> Boolean.toString(evaluated.getBooleanValue());
                        default -> "";
                    };
                }
            } catch (RuntimeException ignored) {
                // External workbook formulas may only have a cached result available.
            }
            type = cell.getCachedFormulaResultType();
            formatter.setUseCachedValuesForFormulaCells(true);
        }
        if (type == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
            return cell.getLocalDateTimeCellValue().toLocalDate().toString();
        }
        if (type == CellType.ERROR) throw new IllegalArgumentException("Excel cell contains an error");
        return formatter.formatCellValue(cell).trim();
    }

    private static LocalDate parseDate(String dateString) {
        if (dateString == null || dateString.trim().isEmpty()) {
            return null;
        }

        try {
            DateTimeFormatter javaDateFormatter = DateTimeFormatter.ofPattern("EEE MMM dd HH:mm:ss z yyyy",
                    Locale.ENGLISH);
            // Try different date formats including your format "01-Oct-2025"
            DateTimeFormatter[] formatters = {
                    DateTimeFormatter.ofPattern("dd-MMM-yyyy", new Locale("en")),
                    DateTimeFormatter.ofPattern("dd-MMM-yy", new Locale("en")), // 🔥 This fixes "21-Oct-25"
                    DateTimeFormatter.ofPattern("d-MMM-yy", new Locale("en")), // 🔥 This fixes "4-Sep-25"
                    DateTimeFormatter.ofPattern("dd-MM-yyyy"),
                    DateTimeFormatter.ofPattern("yyyy-MM-dd"),
                    DateTimeFormatter.ofPattern("dd/MM/yy"),
                    DateTimeFormatter.ofPattern("dd/MM/yyyy"),
                    DateTimeFormatter.ofPattern("MM/dd/yyyy"),
                    javaDateFormatter
            };

            for (DateTimeFormatter formatter : formatters) {
                try {
                    if (formatter == javaDateFormatter) {
                        ZonedDateTime zdt = ZonedDateTime.parse(dateString, formatter);
                        return zdt.toLocalDate();
                    }
                    return LocalDate.parse(dateString, formatter);
                } catch (DateTimeParseException e) {
                    // Try next format
                }
            }

            throw new RuntimeException("Invalid date format: " + dateString);
        } catch (RuntimeException e) {
            throw new RuntimeException("Error parsing date: " + dateString);
        }
    }

    private static Double parseKm(String kmString) {
        if (kmString == null || kmString.trim().isEmpty()) {
            return null;
        }

        try {
            String cleaned = cleanNumber(kmString);

            if (cleaned.isEmpty())
                return null;

            return Double.valueOf(cleaned);
        } catch (NumberFormatException e) {
            throw new RuntimeException("Invalid KM format: '" + kmString + "'");
        }
    }

    private static Double parseLitre(String litreString) {
        if (litreString == null || litreString.trim().isEmpty()) {
            return null;
        }

        try {
            String cleaned = cleanNumber(litreString);

            if (cleaned.isEmpty())
                return null;
            double value = Double.parseDouble(cleaned);
            return (double) Math.round(value);
        } catch (NumberFormatException e) {
            throw new RuntimeException("Invalid litre format: '" + litreString + "'");
        }
    }

    private static String cleanNumber(String value) {
        if (value == null)
            return null;

        // Keep only digits, minus sign and dot
        return value
                .replaceAll("[^0-9.-]", "") // removes km, L, commas, spaces, text
                .trim();
    }

    private static Integer parseInvoiceQuantity(String value) {
        if (value.isBlank()) return null;
        try {
            int quantity = new java.math.BigDecimal(value.replace(",", "")).intValueExact();
            if (quantity < 0) throw new IllegalArgumentException("Invoice quantities must be non-negative.");
            return quantity;
        } catch (ArithmeticException | NumberFormatException ex) {
            throw new IllegalArgumentException("Invoice quantities must be whole numbers.");
        }
    }
}
