package sv.timdev.util;

import java.io.IOException;
import java.io.OutputStream;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

public final class CompanyTruckImportTemplate {

    private CompanyTruckImportTemplate() {
    }

    public static void writeBigTrucks(OutputStream output) throws IOException {
        // CompanyTruckService.readExcel reads columns A-L starting at Excel row 6.
        write(output, "Company Big Trucks", new String[] {
                "Enter records from row 6. Keep rows 1-5 and all columns in place. Leave column C blank.",
                "Date (A) is required; Deduction Date (K) is optional. Date format: yyyy-MM-dd. Use existing plates and a Destination Setting code or name assigned to the truck on that date. Duplicate date/truck/destination rows reject the whole file.",
                "Measurement: SEVERE, MODERATE, MILD or TRANSFER. Enter numbers without units; fuel quantities are in litres."
        }, new String[] {
                "Date", "License Plate", "Unused (leave blank)", "Destination Code / Name", "Total KM", "Average",
                "Measurement", "Litre Quantity", "Other Oils", "Total Fuel (L)", "Deduction Date (Optional)", "Note"
        }, new int[] {4, 5, 7, 9});
    }

    public static void writeSmallTrucks(OutputStream output) throws IOException {
        // Small-truck records start at row 4; optional invoice fields occupy columns I-M.
        write(output, "Company Small Trucks", new String[] {
                "Enter records from row 4; keep rows 1-3 and all columns in place. Date (A) is required; Deduction Date (I) is optional. Date format: yyyy-MM-dd. "
                        + "Use existing license plates and destination codes. Enter numbers without units; fuel quantities are in litres."
        }, new String[] {
                "Date", "License Plate", "Truck Size", "Destination Code", "Total KM", "Measurement",
                "Litre Quantity", "Total Fuel (L)", "Deduction Date (Optional)", "KHB", "Coke", "FSMCG", "Other"
        }, new int[] {4, 6, 7, 9, 10, 11, 12});
    }

    public static void writeTemporaryBigTrucks(OutputStream output) throws IOException {
        write(output, "Temporary Company Trucks", new String[] {
                "Enter records from row 6. Keep rows 1-5 and all columns in place. Leave column C blank.",
                "Date (A) is required; Deduction Date (K) is optional. Date format: yyyy-MM-dd. Use existing license plates and a name or code from Destination Settings.",
                "Measurement: SEVERE, MODERATE, MILD or TRANSFER. Enter numbers without units; fuel quantities are in litres."
        }, new String[] {
                "Date", "License Plate", "Unused (leave blank)", "Destination Code / Name", "Total KM", "Average",
                "Measurement", "Litre Quantity", "Other Oils", "Total Fuel (L)", "Deduction Date (Optional)", "Note"
        }, new int[] {4, 5, 7, 9});
    }

    public static void writeTemporarySmallTrucks(OutputStream output) throws IOException {
        write(output, "Temporary Company Small Trucks", new String[] {
                "Enter records from row 4. Keep rows 1-3 and columns A-M. Date (A) is required; Deduction Date (I) is optional. Date format: yyyy-MM-dd. "
                        + "Use existing license plates. KHB, Coke, FSMCG and Other are non-negative whole numbers. Matching uses Date, plate, destination, KM, measurement and fuel quantities."
        }, new String[] {
                "Date", "License Plate", "Truck Size", "Total Destination", "Total KM", "Measurement",
                "Fuel Quantity", "Total Fuel (L)", "Deduction Date (Optional)", "KHB", "Coke", "FSMCG", "Other"
        }, new int[] {4, 6, 7, 9, 10, 11, 12});
    }

    private static void write(OutputStream output, String title, String[] instructions, String[] headers,
            int[] numericColumns) throws IOException {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet(title);

            CellStyle titleStyle = workbook.createCellStyle();
            Font titleFont = workbook.createFont();
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 16);
            titleStyle.setFont(titleFont);
            addMergedRow(sheet, 0, title + " Import Template", headers.length, titleStyle, 30);

            CellStyle instructionStyle = workbook.createCellStyle();
            instructionStyle.setWrapText(true);
            for (int i = 0; i < instructions.length; i++) {
                addMergedRow(sheet, i + 1, instructions[i], headers.length, instructionStyle, 32);
            }

            CellStyle headerStyle = workbook.createCellStyle();
            headerStyle.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerStyle.setWrapText(true);
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(headerFont);

            CellStyle textStyle = workbook.createCellStyle();
            textStyle.setDataFormat(workbook.createDataFormat().getFormat("@"));
            CellStyle dateStyle = workbook.createCellStyle();
            dateStyle.setDataFormat(workbook.createDataFormat().getFormat("yyyy-mm-dd"));
            CellStyle numberStyle = workbook.createCellStyle();
            numberStyle.setDataFormat(workbook.createDataFormat().getFormat("0.00"));

            int headerRowIndex = instructions.length + 1;
            Row header = sheet.createRow(headerRowIndex);
            header.setHeightInPoints(30);
            for (int i = 0; i < headers.length; i++) {
                Cell cell = header.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
                sheet.setColumnWidth(i, 24 * 256);
                sheet.setDefaultColumnStyle(i, textStyle);
            }
            sheet.setDefaultColumnStyle(0, dateStyle);
            for (int i = 1; i < headers.length; i++) {
                if (headers[i].startsWith("Deduction Date")) sheet.setDefaultColumnStyle(i, dateStyle);
            }
            for (int column : numericColumns) {
                sheet.setDefaultColumnStyle(column, numberStyle);
            }
            sheet.createFreezePane(0, headerRowIndex + 1);

            // Leave the data area empty so re-uploading cannot import example records.
            workbook.write(output);
        }
    }

    private static void addMergedRow(Sheet sheet, int rowIndex, String text, int columns, CellStyle style,
            float height) {
        Row row = sheet.createRow(rowIndex);
        row.setHeightInPoints(height);
        Cell cell = row.createCell(0);
        cell.setCellValue(text);
        cell.setCellStyle(style);
        sheet.addMergedRegion(new CellRangeAddress(rowIndex, rowIndex, 0, columns - 1));
    }
}
