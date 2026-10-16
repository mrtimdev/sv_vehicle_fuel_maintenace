package sv.timdev.util;

import java.io.IOException;
import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

import org.apache.poi.ss.usermodel.*;
import org.springframework.web.multipart.MultipartFile;

import sv.timdev.dto.CompanyTruckRequestDTO;
import sv.timdev.dto.Measurement;

/**
 * Excel parsing shared by the company-truck and temporary company-truck
 * imports.
 */
public final class CompanyTruckExcelReader {
    private CompanyTruckExcelReader() {
    }

    public record ImportRow(int number, CompanyTruckRequestDTO dto, String error) {
    }

    public static List<ImportRow> read(MultipartFile file) throws IOException {
        List<ImportRow> rows = new ArrayList<>();
        try (var input = file.getInputStream(); Workbook workbook = WorkbookFactory.create(input)) {
            Sheet sheet = workbook.getSheetAt(0);
            FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();
            evaluator.setIgnoreMissingWorkbooks(true);
            evaluator.clearAllCachedResultValues();
            for (int index = 4; index <= sheet.getLastRowNum(); index++) {
                Row row = sheet.getRow(index);
                if (row == null)
                    continue;
                try {
                    String[] values = new String[12];
                    boolean empty = true;
                    for (int column = 0; column < values.length; column++) {
                        values[column] = getFormulaEvaluatedValue(row.getCell(column), evaluator);
                        empty &= values[column].isBlank();
                    }
                    if (empty)
                        continue;
                    // Current templates have their header on row 5; legacy files may
                    // already contain data there, so only skip a recognized header.
                    if (index == 4 && ("Date".equalsIgnoreCase(values[0])
                            || "កាលបរិច្ឆេទ".equals(values[0]))) {
                        continue;
                    }
                    CompanyTruckRequestDTO dto = new CompanyTruckRequestDTO();
                    for (int column = 0; column < values.length; column++) {
                        setCellValueToDTO(dto, column, values[column]);
                    }
                    rows.add(new ImportRow(index + 1, dto, null));
                } catch (RuntimeException ex) {
                    rows.add(new ImportRow(index + 1, null, ex.getMessage()));
                }
            }
        }
        return rows;
    }

    private static String getFormulaEvaluatedValue(Cell cell, FormulaEvaluator evaluator) {
        if (cell == null) {
            return "";
        }

        try {
            // Check if cell contains a formula
            if (cell.getCellType() == CellType.FORMULA) {
                try {
                    // Evaluate the formula to get its value
                    CellValue cellValue = evaluator.evaluate(cell);

                    if (cellValue != null) {
                        switch (cellValue.getCellType()) {
                            case NUMERIC -> {
                                // Check if it's a date
                                if (DateUtil.isCellDateFormatted(cell)) {
                                    // Format date properly
                                    Date date = cell.getDateCellValue();
                                    SimpleDateFormat sdf = new SimpleDateFormat("dd-MMM-yyyy");
                                    return sdf.format(date);
                                } else {
                                    // Return numeric value
                                    double numValue = cellValue.getNumberValue();
                                    // Remove trailing .0 if it's an integer
                                    if (numValue == Math.floor(numValue)) {
                                        return String.valueOf((int) numValue);
                                    }
                                    return String.valueOf(numValue);
                                }
                            }
                            case STRING -> {
                                return cellValue.getStringValue().trim();
                            }
                            case BOOLEAN -> {
                                return String.valueOf(cellValue.getBooleanValue());
                            }
                            case ERROR -> {
                                // Formula resulted in an error (like #VALUE!, #N/A)
                                return getCachedFormulaValue(cell);
                            }
                            default -> {
                                return getCachedFormulaValue(cell);
                            }
                        }
                    } else {
                        // Evaluation failed, try to get cached value
                        return getCachedFormulaValue(cell);
                    }
                } catch (Exception e) {
                    // If formula evaluation fails, try cached value
                    return getCachedFormulaValue(cell);
                }
            } else {
                // Regular cell (not a formula)
                return getRegularCellValue(cell, evaluator);
            }
        } catch (Exception e) {
            return "";
        }
    }

    private static String getCachedFormulaValue(Cell cell) {
        try {
            DataFormatter formatter = new DataFormatter();

            switch (cell.getCachedFormulaResultType()) {
                case NUMERIC -> {
                    if (DateUtil.isCellDateFormatted(cell)) {
                        return formatter.formatCellValue(cell);
                    }
                    double num = cell.getNumericCellValue();
                    if (num == Math.floor(num)) {
                        return String.valueOf((int) num);
                    }
                    return String.valueOf(num);
                }
                case STRING -> {
                    String str = cell.getStringCellValue();
                    return str != null ? str.trim() : "";
                }
                case BOOLEAN -> {
                    return String.valueOf(cell.getBooleanCellValue());
                }
                case ERROR -> {
                    return ""; // Return empty for formula errors
                }
                default -> {
                    return "";
                }
            }
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * Gets value from regular (non-formula) cells
     */
    private static String getRegularCellValue(Cell cell, FormulaEvaluator evaluator) {
        try {
            DataFormatter formatter = new DataFormatter();
            String value = formatter.formatCellValue(cell, evaluator).trim();

            // Handle numeric formatting
            if (cell.getCellType() == CellType.NUMERIC && DateUtil.isCellDateFormatted(cell)) {
                // Already handled by DataFormatter
            }

            return value;
        } catch (Exception e) {
            return "";
        }
    }

    private static void setCellValueToDTO(CompanyTruckRequestDTO dto, int columnIndex, String cellValue) {
        switch (columnIndex) {
            case 0 ->
                dto.setDate(parseDate(cellValue));
            case 1 ->
                dto.setLicensePlate(cellValue);
            case 2 -> {
            }
            case 3 ->
                dto.setTotalDestination(cellValue);
            case 4 ->
                dto.setTotalKm(parseKm(cellValue));
            case 5 ->
                dto.setAverage(parseDouble(cellValue));
            case 6 ->
                dto.setMeasurement(mapToMeasurement(cellValue));
            case 7 ->
                dto.setLitreQuantity(parseLitre(cellValue));
            case 8 ->
                dto.setOtherOils(parseLitreString(cellValue));
            case 9 ->
                dto.setTotalOilsChange(parseLitre(cellValue));
            case 10 -> dto.setDeductionDate(parseDate(cellValue));
            case 11 -> dto.setNote(cellValue);
        }
    }

    // Helper methods for parsing
    private static LocalDate parseDate(String dateString) {
        if (dateString == null || dateString.trim().isEmpty()) {
            return null;
        }

        if (dateString.trim().matches("[0-9]+(\\.0+)?")) {
            double serial = Double.parseDouble(dateString.trim());
            if (DateUtil.isValidExcelDate(serial)) return DateUtil.getLocalDateTime(serial).toLocalDate();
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

    private static String parseLitreString(String litreString) {
        if (litreString == null || litreString.trim().isEmpty()) {
            return null;
        }

        return litreString.replaceAll("\\s+", " ").trim();
    }

    private static Double parseDouble(String value) {
        if (value == null || value.trim().isEmpty()) {
            return null;
        }

        try {
            return Double.valueOf(value.trim());
        } catch (NumberFormatException e) {
            throw new RuntimeException("Invalid number format: '" + value + "'");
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

    private static Measurement mapToMeasurement(String text) {
        if (text == null)
            return null;

        text = text.trim().toLowerCase();

        // Khmer mapping
        if (text.contains("ធ្ងន់"))
            return Measurement.SEVERE;
        if (text.contains("ស្រាល"))
            return Measurement.MILD;
        if (text.contains("មធ្យម"))
            return Measurement.MODERATE;
        if (text.contains("ផ្ទេរ"))
            return Measurement.TRANSFER;

        // English mapping
        if (text.contains("severe"))
            return Measurement.SEVERE;
        if (text.contains("servere"))
            return Measurement.SEVERE; // common typo
        if (text.contains("moderate"))
            return Measurement.MODERATE;
        if (text.contains("mild"))
            return Measurement.MILD;
        if (text.contains("transfer"))
            return Measurement.TRANSFER;

        throw new IllegalArgumentException("Unknown measurement: " + text);
    }
}
