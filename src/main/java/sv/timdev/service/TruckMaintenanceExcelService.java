package sv.timdev.service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddressList;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import sv.timdev.entity.TruckMaintenance;
import sv.timdev.enums.TruckMaintenanceType;

@Service
public class TruckMaintenanceExcelService {
    private static final String[] HEADERS = {"#", "Date of Request", "Truck ID", "Model", "Year",
            "ផ្នែកការរ៉ាស់", "Maintenance Interval KM", "Current KM", "Last Maintenance Date",
            "Last Maintenance KM", "Next Range", "KM Balance", "Maintenance Type"};

    public byte[] template(List<sv.timdev.entity.Truck> trucks) throws IOException { return workbook(List.of(), true, trucks); }
    public byte[] export(List<TruckMaintenance> records) throws IOException { return workbook(records, false, List.of()); }

    private byte[] workbook(List<TruckMaintenance> records, boolean template, List<sv.timdev.entity.Truck> trucks) throws IOException {
        try (var wb = new XSSFWorkbook(); var out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Truck Maintenance");
            CellStyle headerStyle = wb.createCellStyle();
            headerStyle.setFillForegroundColor(IndexedColors.DARK_TEAL.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            Font font = wb.createFont(); font.setBold(true); font.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(font); headerStyle.setWrapText(true);
            CellStyle dateStyle = wb.createCellStyle(); dateStyle.setDataFormat(wb.createDataFormat().getFormat("yyyy-mm-dd"));
            CellStyle timeStyle=wb.createCellStyle();timeStyle.setDataFormat(wb.createDataFormat().getFormat("yyyy-mm-dd hh:mm:ss"));
            CellStyle kmStyle = wb.createCellStyle(); kmStyle.setDataFormat(wb.createDataFormat().getFormat("#,##0.00"));
            Row header = sheet.createRow(0); header.setHeightInPoints(36);
            for (int i = 0; i < HEADERS.length; i++) {
                Cell cell = header.createCell(i); cell.setCellValue(i == 2 && !template ? "License Plate" : HEADERS[i]); cell.setCellStyle(headerStyle);
                sheet.setColumnWidth(i, (i == 5 ? 36 : i == 12 ? 25 : i == 0 ? 7 : 23) * 256);
            }
            if (!template) {
                String[] extra = {"Status", "Opening Reason", "Opened Date", "Opened By", "Changed At"};
                for (int i = 0; i < extra.length; i++) {
                    Cell c = header.createCell(13 + i); c.setCellValue(extra[i]); c.setCellStyle(headerStyle);
                    sheet.setColumnWidth(13 + i, (i == 1 ? 45 : 23) * 256);
                }
            }
            int rows = template ? 100 : records.size();
            for (int i = 0; i < rows; i++) {
                Row row = sheet.createRow(i + 1);
                for (int c : new int[]{1, 8}) row.createCell(c).setCellStyle(dateStyle);
                for (int c : new int[]{6, 7, 9, 10, 11}) row.createCell(c).setCellStyle(kmStyle);
                // Blank inputs leave the computed balance blank.
                row.getCell(11).setCellFormula("IF(OR(H" + (i+2) + "=\"\",K" + (i+2) + "=\"\"),\"\",K" + (i+2) + "-H" + (i+2) + ")");
                if (template) continue;
                TruckMaintenance r = records.get(i);
                row.createCell(0).setCellValue(i + 1);
                row.getCell(1).setCellValue(r.getRequestDate());
                text(row, 2, r.getTruck().getLicensePlate()); text(row, 3, r.getModel());
                if (r.getYear() != null) row.createCell(4).setCellValue(r.getYear());
                text(row, 5, r.getDepartment());
                row.getCell(6).setCellValue(r.getIntervalKm().doubleValue());
                row.getCell(7).setCellValue(r.getCurrentKm().doubleValue());
                if (r.getLastChangeDate() != null) row.getCell(8).setCellValue(r.getLastChangeDate());
                row.getCell(9).setCellValue(r.getLastChangeKm().doubleValue());
                row.getCell(10).setCellValue(r.getNextRange().doubleValue());
                text(row, 12, r.getMaintenanceType().getDisplayName());
                text(row, 13, r.getStatus().name()); text(row, 14, r.getOpeningReason());
                if (r.getOpenedDate() != null) { Cell c = row.createCell(15); c.setCellValue(r.getOpenedDate()); c.setCellStyle(dateStyle); }
                text(row, 16, r.getOpenedBy()==null ? null : r.getOpenedBy().fullName());
                if(r.getChangedAt()!=null) {Cell c=row.createCell(17);c.setCellValue(r.getChangedAt());c.setCellStyle(timeStyle);}
            }
            if (template) {
                Sheet catalog=wb.createSheet("Trucks");
                Row titles=catalog.createRow(0);
                titles.createCell(0).setCellValue("Truck ID");titles.createCell(1).setCellValue("Truck");
                for(int i=0;i<trucks.size();i++) {
                    Row r=catalog.createRow(i+1);r.createCell(0).setCellValue(trucks.get(i).getId());r.createCell(1).setCellValue(trucks.get(i).getLicensePlate());
                }
                catalog.setColumnWidth(0,15*256);catalog.setColumnWidth(1,25*256);catalog.createFreezePane(0,1);
                if(!trucks.isEmpty()) {
                    var name=wb.createName();name.setNameName("TruckIds");name.setRefersToFormula("'Trucks'!$A$2:$A$"+(trucks.size()+1));
                    var truckHelper=sheet.getDataValidationHelper();
                    var truckValidation=truckHelper.createValidation(truckHelper.createFormulaListConstraint("TruckIds"),new CellRangeAddressList(1,10000,2,2));
                    truckValidation.setEmptyCellAllowed(false);truckValidation.setShowErrorBox(true);truckValidation.setErrorStyle(DataValidation.ErrorStyle.STOP);
                    truckValidation.createErrorBox("Unknown truck", "Select an existing Truck ID from the Trucks sheet.");sheet.addValidationData(truckValidation);
                }
            }
            var helper = sheet.getDataValidationHelper();
            var constraint = helper.createExplicitListConstraint(java.util.Arrays.stream(TruckMaintenanceType.values()).map(TruckMaintenanceType::getDisplayName).toArray(String[]::new));
            var validation = helper.createValidation(constraint, new CellRangeAddressList(1, 10000, 12, 12));
            validation.setEmptyCellAllowed(false); validation.setShowErrorBox(true);
            validation.setErrorStyle(DataValidation.ErrorStyle.STOP);
            validation.createErrorBox("Invalid maintenance type", "Select GREASING or ENGINE OIL CHANGE.");
            sheet.addValidationData(validation);
            sheet.createFreezePane(3, 1);
            sheet.setAutoFilter(new org.apache.poi.ss.util.CellRangeAddress(0, Math.max(1, rows), 0, template ? 12 : 17));
            wb.getCreationHelper().createFormulaEvaluator().evaluateAll();
            wb.write(out); return out.toByteArray();
        }
    }

    private void text(Row row, int column, String value) {
        if (value != null) row.createCell(column).setCellValue(value);
    }
}
