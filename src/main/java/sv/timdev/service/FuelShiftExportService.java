package sv.timdev.service;

import java.io.*;
import java.math.BigDecimal;
import java.util.*;
import javax.imageio.*;
import javax.imageio.stream.MemoryCacheImageInputStream;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.context.MessageSource;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import lombok.RequiredArgsConstructor;
import sv.timdev.entity.*;

@Service @RequiredArgsConstructor
public class FuelShiftExportService {
    private final FuelShiftPhotoService photos;
    private final MessageSource messages;
    private String label(String key) { return key.startsWith("fuel_shift.cabinet.") ? messages.getMessage("fuel_shift.cabinet",new Object[]{key.substring(key.length()-1)},LocaleContextHolder.getLocale()) : messages.getMessage(key,null,LocaleContextHolder.getLocale()); }
    @Transactional(readOnly=true)
    public byte[] workbook(List<FuelShift> shifts) throws IOException {
        try(var workbook=new XSSFWorkbook();var output=new ByteArrayOutputStream()) {
            Sheet summary=workbook.createSheet("Shifts");Sheet meters=workbook.createSheet("Meters and photos");
            var cabinetIds=shifts.stream().flatMap(s -> s.getCabinetNos().stream()).distinct().sorted().toList();
            List<String> overview=new ArrayList<>(List.of(label("fuel_shift.shift_operator"),label("fuel_shift.operator"),label("fuel_shift.opened"),label("fuel_shift.closed"),label("fuel_shift.status")));
            for(int id:cabinetIds) overview.add(shifts.stream().map(s -> s.cabinetName(id)).filter(Objects::nonNull).findFirst().orElseGet(() -> messages.getMessage("fuel_shift.cabinet",new Object[]{id},LocaleContextHolder.getLocale())));
            overview.add(label("fuel_shift.grand_total"));
            String[] readings={"fuel_shift.shift_operator","fuel_shift.operator","fuel_shift.cabinet_label","fuel_shift.meter_label","fuel_shift.start","fuel_shift.current","fuel_shift.usage","fuel_shift.photo.opening","fuel_shift.photo.closing"};
            Row header=summary.createRow(0);for(int i=0;i<overview.size();i++)header.createCell(i).setCellValue(overview.get(i));
            header=meters.createRow(0);for(int i=0;i<readings.length;i++)header.createCell(i).setCellValue(label(readings[i]));
            var drawing=meters.createDrawingPatriarch();int index=1,shiftRow=1;
            for(FuelShift shift:shifts) {
                Row row=summary.createRow(shiftRow++);
                text(row,0,shift.getShiftNo());text(row,1,shift.getOperator().getUsername());text(row,2,shift.getOpenedAt());text(row,3,shift.getClosedAt());text(row,4,label("fuel_shift.status."+shift.getStatus().name()));
                for(int c=0;c<cabinetIds.size();c++) number(row,5+c,shift.getCabinetNos().contains(cabinetIds.get(c))?shift.cabinetTotal(cabinetIds.get(c)):null);
                number(row,5+cabinetIds.size(),shift.getGrandTotal());
                for(FuelShiftMeter meter:shift.getMeters()) {
                    row=meters.createRow(index);row.setHeightInPoints(100);
                    text(row,0,shift.getShiftNo());text(row,1,shift.getOperator().getUsername());text(row,2,meter.getCabinetName()==null?messages.getMessage("fuel_shift.cabinet",new Object[]{meter.getCabinetNo()},LocaleContextHolder.getLocale()):meter.getCabinetName());row.createCell(3).setCellValue(meter.getMeterNo());
                    number(row,4,meter.getStartReading());number(row,5,meter.getCurrentReading());number(row,6,meter.getUsage());
                    picture(workbook,meters,drawing,row,7,meter.getOpeningPhotoKey());picture(workbook,meters,drawing,row,8,meter.getClosingPhotoKey());index++;
                }
            }
            var headerStyle=workbook.createCellStyle();headerStyle.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            var headerFont=workbook.createFont();headerFont.setBold(true);headerFont.setColor(IndexedColors.WHITE.getIndex());headerStyle.setFont(headerFont);headerStyle.setVerticalAlignment(VerticalAlignment.CENTER);headerStyle.setWrapText(true);
            var valueStyle=workbook.createCellStyle();valueStyle.setVerticalAlignment(VerticalAlignment.CENTER);valueStyle.setWrapText(true);
            var numberStyle=workbook.createCellStyle();numberStyle.cloneStyleFrom(valueStyle);numberStyle.setDataFormat(workbook.createDataFormat().getFormat("#,##0.000"));
            for(Sheet sheet:List.of(summary,meters)) {
                sheet.getRow(0).setHeightInPoints(36);
                sheet.getRow(0).forEach(cell -> cell.setCellStyle(headerStyle));
                for(int r=1;r<=sheet.getLastRowNum();r++) for(Cell cell:sheet.getRow(r)) cell.setCellStyle(cell.getCellType()==CellType.NUMERIC && cell.getColumnIndex()>=4?numberStyle:valueStyle);
                sheet.createFreezePane(0,1);sheet.setAutoFilter(new org.apache.poi.ss.util.CellRangeAddress(0,Math.max(0,sheet.getLastRowNum()),0,sheet==summary?overview.size()-1:8));
                for(int i=0;i<(sheet==summary?overview.size():9);i++)sheet.setColumnWidth(i,(sheet==meters&&i>=7?28:24)*256);
            }
            workbook.write(output);return output.toByteArray();
        }
    }
    private void text(Row row,int column,Object value) { row.createCell(column).setCellValue(value==null?"—":value.toString()); }
    private void number(Row row,int column,BigDecimal value) {
        if(value==null){text(row,column,null);return;}
        if(value.precision()>15)text(row,column,value.toPlainString());else row.createCell(column).setCellValue(value.doubleValue());
    }
    private void picture(Workbook workbook,Sheet sheet,Drawing<?> drawing,Row row,int column,String key) {
        if(key==null){text(row,column,"—");return;}
        try {
            byte[] original=photos.read(key);byte[] thumbnail;int photoWidth,photoHeight;
            try(var stream=new MemoryCacheImageInputStream(new ByteArrayInputStream(original))) {
                var readers=ImageIO.getImageReaders(stream);if(!readers.hasNext())throw new IOException("Cannot decode meter photo.");
                var reader=readers.next();try {
                    reader.setInput(stream);var parameters=reader.getDefaultReadParam();
                    int sample=Math.max(1,(int)Math.ceil(Math.max(reader.getWidth(0),reader.getHeight(0))/720.0));
                    parameters.setSourceSubsampling(sample,sample,0,0);
                    var image=reader.read(0,parameters);photoWidth=image.getWidth();photoHeight=image.getHeight();var bytes=new ByteArrayOutputStream();ImageIO.write(image,"png",bytes);thumbnail=bytes.toByteArray();
                } finally {reader.dispose();}
            }
            int id=workbook.addPicture(thumbnail,Workbook.PICTURE_TYPE_PNG);var anchor=workbook.getCreationHelper().createClientAnchor();
            double scale=Math.min(185.0/photoWidth,120.0/photoHeight);
            anchor.setCol1(column);anchor.setCol2(column);anchor.setRow1(row.getRowNum());anchor.setRow2(row.getRowNum());
            anchor.setDx1(org.apache.poi.util.Units.pixelToEMU(5));anchor.setDy1(org.apache.poi.util.Units.pixelToEMU(5));
            anchor.setDx2(org.apache.poi.util.Units.pixelToEMU(5+(int)(photoWidth*scale)));anchor.setDy2(org.apache.poi.util.Units.pixelToEMU(5+(int)(photoHeight*scale)));
            anchor.setAnchorType(ClientAnchor.AnchorType.MOVE_DONT_RESIZE);
            drawing.createPicture(anchor,id);
        } catch(IOException exception){text(row,column,label("fuel_shift.photo.unavailable"));}
    }
}
