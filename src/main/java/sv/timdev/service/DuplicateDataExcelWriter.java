package sv.timdev.service;

import java.io.IOException;
import java.io.OutputStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import sv.timdev.dto.DuplicateDataPage;
import sv.timdev.repository.DuplicateDataRepository;

/** Spreadsheet presentation only; matching and pagination stay in DuplicateDataService. */
final class DuplicateDataExcelWriter implements AutoCloseable {
    private static final String[] HEADERS = {"Group", "Date", "Truck No.", "Matching route", "Record ID", "Deduction date",
            "Full destination", "Distance (km)", "Fuel recorded (L)", "Fuel status", "Check status", "Checked by", "Checked at",
            "Cleared status", "Cleared from", "Cleared by", "Cleared at"};
    private final SXSSFWorkbook book = new SXSSFWorkbook(100);
    private final Sheet sheet;
    private final CellStyle[][] styles = new CellStyle[2][4];
    private final CellStyle pending, checked, cleared;
    private int nextRow = 5;

    DuplicateDataExcelWriter(DuplicateDataRepository.Filter filter, String scope, int page, int size) {
        book.setCompressTempFiles(true);
        sheet = book.createSheet("Duplicate Data");
        sheet.setDisplayGridlines(false);
        for (int band = 0; band < 2; band++) {
            short bg = (band == 0 ? IndexedColors.WHITE : IndexedColors.LAVENDER).getIndex();
            styles[band][0] = style(bg, IndexedColors.DARK_BLUE.getIndex(), false);
            styles[band][1] = copy(styles[band][0], "mmm dd, yyyy");
            styles[band][2] = copy(styles[band][0], "mmm dd, yyyy hh:mm AM/PM");
            styles[band][3] = copy(styles[band][0], "#,##0.00");
        }
        pending = style(IndexedColors.LEMON_CHIFFON.getIndex(), IndexedColors.BROWN.getIndex(), true);
        checked = style(IndexedColors.LIGHT_GREEN.getIndex(), IndexedColors.DARK_GREEN.getIndex(), true);
        cleared = style(IndexedColors.ROSE.getIndex(), IndexedColors.DARK_RED.getIndex(), true);
        var title = sheet.createRow(0); title.setHeightInPoints(34);
        var titleStyle = style(IndexedColors.DARK_BLUE.getIndex(), IndexedColors.WHITE.getIndex(), true);
        Font titleFont = book.createFont(); titleFont.setFontName("Battambang"); titleFont.setFontHeightInPoints((short) 18); titleFont.setBold(true); titleFont.setColor(IndexedColors.WHITE.getIndex()); titleStyle.setFont(titleFont);
        banner(0, "Company " + (filter.fleet() == DuplicateDataRepository.Fleet.SMALL ? "Small" : "Big") + " Trucks — Duplicate Data", titleStyle);
        String rule = switch (filter.mode()) { case 1 -> "Same date / truck / full route"; case 2 -> "Same date / truck / first 3 route segments"; case 4 -> "Same date / same license plate (any route)"; default -> "Any date / same truck / first 3 route segments"; };
        banner(1, rule + " | " + (scope.equals("all") ? "All filtered groups" : "Page " + (page + 1) + " / " + size + " groups per page"), styles[0][0]);
        banner(2, "Dates: " + text(filter.start()) + " to " + text(filter.end()) + " | Query: " + text(filter.query()) + " | Plate: " + text(filter.licensePlate())
                + " | Fuel: " + filter.status() + " | Check: " + filter.checkStatus() + " | Clear: " + filter.clearStatus(), styles[0][0]);
        sheet.getRow(2).setHeightInPoints(36);
        banner(3, "Generated: " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("MMM dd, yyyy hh:mm a")) + " | Fuel shown is recorded fuel. Cleared records retain their history.", styles[0][0]);
        Row header = sheet.createRow(4); header.setHeightInPoints(32);
        var heading = style(IndexedColors.INDIGO.getIndex(), IndexedColors.WHITE.getIndex(), true);
        for (int col = 0; col < HEADERS.length; col++) cell(header, col, HEADERS[col], heading);
        int[] widths = {10, 17, 16, 44, 14, 17, 64, 18, 20, 18, 18, 24, 27, 18, 24, 24, 27};
        for (int col = 0; col < widths.length; col++) sheet.setColumnWidth(col, widths[col] * 256);
        sheet.createFreezePane(4, 5);
        sheet.setRepeatingRows(new CellRangeAddress(4, 4, -1, -1));
        sheet.getPrintSetup().setLandscape(true); sheet.getPrintSetup().setPaperSize(PrintSetup.A3_PAPERSIZE);
        sheet.getPrintSetup().setFitWidth((short) 1); sheet.getPrintSetup().setFitHeight((short) 0); sheet.setFitToPage(true);
        sheet.getFooter().setRight("Page &P of &N");
    }
    private static String text(Object value) { return value == null || value.toString().isBlank() ? "All" : value.toString(); }
    private CellStyle style(short background, short foreground, boolean bold) {
        var style = book.createCellStyle(); style.setFillForegroundColor(background); style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setWrapText(true); style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setBorderTop(BorderStyle.THIN); style.setBorderBottom(BorderStyle.THIN);
        style.setBorderLeft(BorderStyle.THIN); style.setBorderRight(BorderStyle.THIN);
        short borderColor = IndexedColors.GREY_40_PERCENT.getIndex();
        style.setTopBorderColor(borderColor); style.setBottomBorderColor(borderColor);
        style.setLeftBorderColor(borderColor); style.setRightBorderColor(borderColor);
        Font font = book.createFont(); font.setFontName("Battambang"); font.setFontHeightInPoints((short) 11); font.setColor(foreground); font.setBold(bold); style.setFont(font);
        return style;
    }
    private CellStyle copy(CellStyle base, String format) { var style = book.createCellStyle(); style.cloneStyleFrom(base); style.setDataFormat(book.createDataFormat().getFormat(format)); return style; }
    private void banner(int row, String value, CellStyle style) {
        Row target = sheet.getRow(row); if (target == null) target = sheet.createRow(row);
        for (int col = 0; col < HEADERS.length; col++) cell(target, col, col == 0 ? value : null, style);
        sheet.addMergedRegion(new CellRangeAddress(row, row, 0, HEADERS.length - 1));
    }
    private void cell(Row row, int col, Object value, CellStyle style) {
        Cell cell = row.createCell(col); cell.setCellStyle(style);
        if (value instanceof Number number) cell.setCellValue(number.doubleValue());
        else if (value instanceof java.time.LocalDate date) cell.setCellValue(date);
        else if (value instanceof LocalDateTime date) cell.setCellValue(date);
        else if (value != null) cell.setCellValue(value.toString());
    }
    void group(DuplicateDataPage.Group group, long number, int mode) {
        int count = group.records().size(); if (count == 0) return;
        if ((long) nextRow + count > 1_048_576) throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST, "Too many rows for one Excel sheet. Narrow the filters.");
        int first = nextRow, band = (int) ((number - 1) % 2);
        for (var record : group.records()) {
            Row row = sheet.createRow(nextRow++);
            int lines = Math.max((group.route() == null ? 0 : group.route().length()) / 35, (record.destination() == null ? 0 : record.destination().length()) / 55);
            row.setHeightInPoints(Math.min(180, Math.max(46, (lines + 1) * 18)));
            Object[] values = {number, mode == 3 ? record.date() : group.date(), group.licensePlate(), mode == 4 ? "Any route" : group.route(), "#" + record.id(), record.deductionDate(),
                    record.destination(), record.totalKm(), record.fuel(), record.status(), record.checkStatus(), record.checkedBy(), record.checkedAt(),
                    record.clearStatus(), record.clearSource() == null ? null : record.clearSource().equals("DUPLICATE_CHECKED") ? "Duplicate checked" : "Fuel deduction", record.clearedBy(), record.clearedAt()};
            for (int col = 0; col < values.length; col++) {
                Object value = values[col]; CellStyle style = styles[band][value instanceof java.time.LocalDate ? 1 : value instanceof LocalDateTime ? 2 : value instanceof Double ? 3 : 0];
                if (col == 10) style = "CHECKED".equals(record.checkStatus()) ? checked : pending;
                if (col == 13) style = "CLEARED".equals(record.clearStatus()) ? cleared : pending;
                // Keep only the anchor value in merged columns, so unmerging does not reveal hidden copies.
                boolean merged = col == 0 || col == 2 || col == 3 || (col == 1 && mode != 3);
                cell(row, col, merged && row.getRowNum() != first ? null : value, style);
            }
        }
        if (count > 1) for (int col : mode == 3 ? new int[]{0, 2, 3} : new int[]{0, 1, 2, 3}) sheet.addMergedRegion(new CellRangeAddress(first, nextRow - 1, col, col));
    }
    void write(OutputStream output) throws IOException { book.write(output); }
    @Override public void close() throws IOException { try { book.close(); } finally { book.dispose(); } }
}
