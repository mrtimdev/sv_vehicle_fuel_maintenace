package sv.timdev.service;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import sv.timdev.entity.TruckActivity;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.*;

public final class TruckArrivalWorkbook {
    private TruckArrivalWorkbook() {}

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd MMM yyyy",Locale.UK);
    private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss");

    private static String source(String type) {
        return switch (type) {
            case "BIG" -> "Big truck";
            case "SMALL" -> "Small truck";
            default -> "Destination";
        };
    }

    static List<String> event(TruckActivity e) {
        String plate = (e.getPreviousPlate() == null ? "" : e.getPreviousPlate()+" → ")
                + (e.getPlate() == null ? "Unassigned" : e.getPlate());
        String info = java.util.stream.Stream.of(e.getDescription(),e.getStatus())
                .filter(v -> v != null && !v.isEmpty()).collect(java.util.stream.Collectors.joining(" · "));
        String action = switch (e.getAction()) {
            case "ADD" -> "Added";
            case "EDIT" -> "Edited";
            case "DELETE" -> "Deleted";
            case "IMPORT" -> "Imported";
            default -> e.getAction();
        };
        return List.of(action, (plate+" · "+source(e.getSource())+" #"+e.getRecordId()+"\n"+info).strip(),
                ((e.getActor()==null ? "" : e.getActor())+"\n"+DATE.format(e.getTime())+", "+CLOCK.format(e.getTime())).strip());
    }

    private static String duration(long seconds) {
        return String.format(Locale.ROOT,"%02d:%02d:%02d",seconds/3600,seconds/60%60,seconds%60);
    }

    private static String step(LocalDateTime time, Long seconds, String waiting) {
        String label = time == null ? waiting : CLOCK.format(time);
        return seconds == null ? label : label+" (+"+duration(seconds).substring(seconds<3600 ? 3 : 0)+")";
    }

    static List<String> visit(TruckArrivals.Journey row) {
        var trip = row.trip();
        var dest = row.destination();
        var timing = row.timing();
        boolean done = trip != null && trip.deductedAt() != null;
        boolean active = !done && !timing.closed();
        String waiting = active ? "Waiting" : "—";
        return List.of(row.plate()+"\n"+source(row.fleet().name())+" · "+DATE.format(row.arrival()),
                CLOCK.format(row.arrival())+"\n#"+row.id()+" · "+row.creator(),
                step(dest == null ? null : dest.createdAt(),timing.destination(),trip == null ? waiting : "—")
                        + (dest != null ? "\n#"+dest.id()+" · "+dest.name() : trip != null ? "\nNo linked destination" : ""),
                step(trip == null ? null : trip.createdAt(),timing.fuel(),waiting)
                        + (trip == null ? "" : "\nReceipt #"+trip.id()),
                step(done ? trip.deductedAt() : null,timing.deduction(),active && trip != null ? "Pending" : "—")
                        + "\nTelegram " + (row.notified()==null ? "unconfirmed" : CLOCK.format(row.notified())),
                timing.invalid() ? "Check time" : duration(timing.total())+" h",
                done ? "Deducted" : active ? "Active" : "Closed");
    }

    public static byte[] create(boolean activity, List<List<String>> rows) throws IOException {
        String[] labels = activity ? new String[]{"Action","Record","User / Time"}
                : new String[]{"Unit","Gate In","Bay / Dest","Fuel Receipt","Deduction","Cycle Time","State"};
        int[] widths = activity ? new int[]{18,70,34} : new int[]{30,23,34,27,30,19,16};
        if (rows.isEmpty() || rows.size() > 1_048_575 || rows.stream().anyMatch(row ->
                row == null || row.size() != labels.length || row.stream().anyMatch(v -> v == null || v.length() > 32767)))
            throw new IllegalArgumentException("Invalid selected rows");

        try (var book = new XSSFWorkbook(); var out = new ByteArrayOutputStream()) {
            var sheet = book.createSheet(activity ? "All entry activity" : "Arrival workflows");
            sheet.setDisplayGridlines(false);
            sheet.createFreezePane(1,1);
            sheet.setAutoFilter(new CellRangeAddress(0,rows.size(),0,labels.length-1));
            var head = style(book,0x172B46,0xFFFFFF,true);
            var plain = style(book,0xFFFFFF,0x172B46,false);
            var alternate = style(book,0xF4F7FB,0x172B46,false);
            var emphasis = style(book,0xEFF6FF,0x1656B8,true);
            var good = style(book,0xCCF5E7,0x065549,true);
            var waiting = style(book,0xFFF1CD,0x92400E,true);
            var deleted = style(book,0xFEE2E2,0x991B1B,true);
            var header = sheet.createRow(0);
            header.setHeightInPoints(26);
            for (int c=0; c<labels.length; c++) {
                sheet.setColumnWidth(c,widths[c]*256);
                var cell = header.createCell(c);
                cell.setCellValue(labels[c]);
                cell.setCellStyle(head);
            }
            for (var values : rows) {
                var row = sheet.createRow(sheet.getLastRowNum()+1);
                var base = row.getRowNum()%2 == 1 ? plain : alternate;
                int lines = 2;
                for (int c=0; c<labels.length; c++) {
                    var cell = row.createCell(c,CellType.STRING);
                    String text = values.get(c);
                    cell.setCellValue(text);
                    var format = base;
                    if (c == (activity ? 0 : 6)) {
                        format = switch (text) {
                            case "Added","Deducted" -> good;
                            case "Active","Edited" -> waiting;
                            case "Deleted" -> deleted;
                            default -> emphasis;
                        };
                    } else if (!activity && c == 5) {
                        format = values.get(6).equals("Active") ? waiting : emphasis;
                    } else if (!activity && (c == 0 || c == 3)) format = emphasis;
                    cell.setCellStyle(format);
                    int width = widths[c]-5;
                    lines = Math.max(lines,text.lines().mapToInt(line -> 1+line.length()/width).sum());
                }
                row.setHeightInPoints(Math.min(405,lines*18+8));
            }
            book.write(out);
            return out.toByteArray();
        }
    }

    private static XSSFCellStyle style(XSSFWorkbook book, int background, int ink, boolean bold) {
        var style = book.createCellStyle();
        var font = book.createFont();
        font.setBold(bold);
        font.setColor(new XSSFColor(new Color(ink),null));
        style.setFont(font);
        style.setFillForegroundColor(new XSSFColor(new Color(background),null));
        style.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        style.setWrapText(true);
        style.setVerticalAlignment(VerticalAlignment.CENTER);
        style.setIndention((short)1);
        style.setBorderBottom(BorderStyle.THIN);
        style.setBottomBorderColor(IndexedColors.GREY_25_PERCENT.getIndex());
        return style;
    }
}
