package sv.timdev.util;

import java.io.IOException;
import java.io.OutputStream;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.VerticalAlignment;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;

public final class DestinationImportTemplate {

    private DestinationImportTemplate() {
    }

    public static final String[] BLUE_HEADERS = {
            "កាលបរិច្ឆេទ",
            "លេខឡាន",
            "លេខកូដ",
            "គោលដៅដឹកទំនិញ"
    };

    public static final String[] YELLOW_HEADERS = {
            "KHB",
            "General Cargo",
            "BL/SO No",
            "EIR Out",
            "EIR In",
            "Delivery Note",
            "Receipt",
            "Other",
            "Total"
    };

    public static void write(OutputStream output) throws IOException {
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Destinations");

            // ===== FONTS =====
            Font boldWhiteFont = workbook.createFont();
            boldWhiteFont.setBold(true);
            boldWhiteFont.setColor(IndexedColors.WHITE.getIndex());
            boldWhiteFont.setFontHeightInPoints((short) 11);

            Font boldBlackFont = workbook.createFont();
            boldBlackFont.setBold(true);
            boldBlackFont.setColor(IndexedColors.BLACK.getIndex());
            boldBlackFont.setFontHeightInPoints((short) 11);

            Font regularFont = workbook.createFont();
            regularFont.setFontHeightInPoints((short) 10);

            // ===== STYLES =====
            // Top Left Group Header: គោលដៅឡានដឹកទំនិញ (Green)
            CellStyle groupGreenStyle = workbook.createCellStyle();
            groupGreenStyle.setFillForegroundColor(IndexedColors.DARK_GREEN.getIndex());
            groupGreenStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            groupGreenStyle.setFont(boldWhiteFont);
            groupGreenStyle.setAlignment(HorizontalAlignment.CENTER);
            groupGreenStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            setThinBorders(groupGreenStyle);

            // Top Right Group Header: ចំនួនបុងដឹកទំនិញ (White)
            CellStyle groupWhiteStyle = workbook.createCellStyle();
            groupWhiteStyle.setFont(boldBlackFont);
            groupWhiteStyle.setAlignment(HorizontalAlignment.CENTER);
            groupWhiteStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            setThinBorders(groupWhiteStyle);

            // Blue Sub-headers: Date, Plate, Code, Destination
            CellStyle blueHeaderStyle = workbook.createCellStyle();
            blueHeaderStyle.setFillForegroundColor(IndexedColors.AQUA.getIndex());
            blueHeaderStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            blueHeaderStyle.setFont(boldBlackFont);
            blueHeaderStyle.setAlignment(HorizontalAlignment.CENTER);
            blueHeaderStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            setThinBorders(blueHeaderStyle);

            // Yellow Sub-headers: KHB, General Cargo, BL/SO No, EIR Out, EIR In, Delivery
            // Note, Receipt, Other, Total
            CellStyle yellowHeaderStyle = workbook.createCellStyle();
            yellowHeaderStyle.setFillForegroundColor(IndexedColors.YELLOW.getIndex());
            yellowHeaderStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            yellowHeaderStyle.setFont(boldBlackFont);
            yellowHeaderStyle.setAlignment(HorizontalAlignment.CENTER);
            yellowHeaderStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            setThinBorders(yellowHeaderStyle);

            // Data cell styles
            CellStyle textCenterStyle = workbook.createCellStyle();
            textCenterStyle.setFont(regularFont);
            textCenterStyle.setAlignment(HorizontalAlignment.CENTER);
            textCenterStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            setThinBorders(textCenterStyle);

            CellStyle textLeftStyle = workbook.createCellStyle();
            textLeftStyle.setFont(regularFont);
            textLeftStyle.setAlignment(HorizontalAlignment.LEFT);
            textLeftStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            setThinBorders(textLeftStyle);

            CellStyle numberStyle = workbook.createCellStyle();
            numberStyle.setFont(regularFont);
            numberStyle.setAlignment(HorizontalAlignment.CENTER);
            numberStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            numberStyle.setDataFormat(workbook.createDataFormat().getFormat("0"));
            setThinBorders(numberStyle);

            CellStyle formulaStyle = workbook.createCellStyle();
            formulaStyle.setFont(boldBlackFont);
            formulaStyle.setAlignment(HorizontalAlignment.CENTER);
            formulaStyle.setVerticalAlignment(VerticalAlignment.CENTER);
            formulaStyle.setDataFormat(workbook.createDataFormat().getFormat("0"));
            setThinBorders(formulaStyle);

            // ===== ROW 0 (GROUP HEADERS) =====
            Row row0 = sheet.createRow(0);
            row0.setHeightInPoints(28);

            for (int col = 0; col < 13; col++) {
                Cell cell = row0.createCell(col);
                if (col <= 3) {
                    cell.setCellStyle(groupGreenStyle);
                } else {
                    cell.setCellStyle(groupWhiteStyle);
                }
            }
            row0.getCell(0).setCellValue("គោលដៅឡានដឹកទំនិញ");
            row0.getCell(4).setCellValue("ចំនួនបុងដឹកទំនិញ");

            sheet.addMergedRegion(new CellRangeAddress(0, 0, 0, 3));
            sheet.addMergedRegion(new CellRangeAddress(0, 0, 4, 12));

            // ===== ROW 1 (COLUMN HEADERS) =====
            Row row1 = sheet.createRow(1);
            row1.setHeightInPoints(26);

            int colIdx = 0;
            for (String h : BLUE_HEADERS) {
                Cell cell = row1.createCell(colIdx++);
                cell.setCellValue(h);
                cell.setCellStyle(blueHeaderStyle);
            }
            for (String h : YELLOW_HEADERS) {
                Cell cell = row1.createCell(colIdx++);
                cell.setCellValue(h);
                cell.setCellStyle(yellowHeaderStyle);
            }

            // ===== SAMPLE DATA ROWS (ROWS 2 to 4) =====
            Object[][] sampleData = {
                    { "12-Sep-26", "3H-0134", "D-0002", "KHB - ឃ្លាំងទំនិញរួចពន្ធ - KHB (Transfer)" },
                    { "12-Sep-26", "3D-4224", "D-0002", "KHB - ឃ្លាំងទំនិញរួចពន្ធ - KHB (Transfer)" },
                    { "12-Sep-26", "3C-7985", "D-0001", "KHB - ឃ្លាំងទំនិញ រួចពន្ធ+KHB" }
            };

            for (int i = 0; i < sampleData.length; i++) {
                int r = i + 2;
                Row dataRow = sheet.createRow(r);
                dataRow.setHeightInPoints(22);

                Cell cDate = dataRow.createCell(0);
                cDate.setCellValue((String) sampleData[i][0]);
                cDate.setCellStyle(textCenterStyle);

                Cell cPlate = dataRow.createCell(1);
                cPlate.setCellValue((String) sampleData[i][1]);
                cPlate.setCellStyle(textCenterStyle);

                Cell cCode = dataRow.createCell(2);
                cCode.setCellValue((String) sampleData[i][2]);
                cCode.setCellStyle(textCenterStyle);

                Cell cName = dataRow.createCell(3);
                cName.setCellValue((String) sampleData[i][3]);
                cName.setCellStyle(textLeftStyle);

                // Slip count columns (E through L = col 4 to 11)
                for (int c = 4; c <= 11; c++) {
                    Cell cell = dataRow.createCell(c);
                    cell.setCellValue(0);
                    cell.setCellStyle(numberStyle);
                }

                // Total column (M = col 12) with Excel formula
                Cell cTotal = dataRow.createCell(12);
                int excelRow = r + 1;
                cTotal.setCellFormula("SUM(E" + excelRow + ":L" + excelRow + ")");
                cTotal.setCellStyle(formulaStyle);
            }

            // ===== COLUMN WIDTHS =====
            int[] widths = {
                    15 * 256, // Date
                    15 * 256, // Truck
                    14 * 256, // Code
                    42 * 256, // Destination Name
                    12 * 256, // KHB
                    15 * 256, // General Cargo
                    14 * 256, // BL/SO No
                    12 * 256, // EIR Out
                    12 * 256, // EIR In
                    15 * 256, // Delivery Note
                    12 * 256, // Receipt
                    12 * 256, // Other
                    12 * 256 // Total
            };

            for (int c = 0; c < widths.length; c++) {
                sheet.setColumnWidth(c, widths[c]);
            }

            // Freeze the top 2 header rows
            sheet.createFreezePane(0, 2);

            workbook.write(output);
        }
    }

    private static void setThinBorders(CellStyle style) {
        style.setBorderTop(BorderStyle.THIN);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN);
        style.setBorderRight(BorderStyle.THIN);
    }
}
