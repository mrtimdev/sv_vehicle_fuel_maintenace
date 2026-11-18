package sv.timdev.service;

import java.io.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import sv.timdev.repository.DestinationUserReportRepository;
import sv.timdev.repository.DestinationUserReportRepository.*;

@Service
@Transactional(readOnly=true)
public class DestinationUserReportService {
    private final DestinationUserReportRepository repository;
    public DestinationUserReportService(DestinationUserReportRepository repository) { this.repository=repository; }
    public Result data(Filter filter,int page,int size) {
        if (page<0 || page>1_000_000 || size<1 || size>200) bad("Invalid pagination. Select up to 200 rows per page.");
        if (!Set.of("date","id","distance","code","name").contains(filter.sortBy()) || !Set.of("asc","desc").contains(filter.order())) bad("Invalid sort option.");
        if (filter.query()!=null && filter.query().length()>500) bad("Search must be 500 characters or fewer.");
        if (filter.startDate()!=null && filter.endDate()!=null && filter.startDate().isAfter(filter.endDate())) bad("Start date cannot be after end date.");
        return repository.find(filter,page,size);
    }
    @Transactional(readOnly=true,isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public void export(Filter filter,int page,int size,String scope,OutputStream output) throws IOException {
        if (!Set.of("page","all").contains(scope)) bad("Choose current page or all filtered records.");
        Result result=data(filter,scope.equals("all")?0:page,scope.equals("all")?200:size);
        var book=new SXSSFWorkbook(100); book.setCompressTempFiles(true);
        try {
            var sheet=book.createSheet("Destinations Report"); sheet.createFreezePane(3,1); sheet.setDisplayGridlines(false);
            var base=book.createCellStyle(); base.setWrapText(true); base.setVerticalAlignment(VerticalAlignment.CENTER);
            base.setBorderTop(BorderStyle.THIN); base.setBorderBottom(BorderStyle.THIN); base.setBorderLeft(BorderStyle.THIN); base.setBorderRight(BorderStyle.THIN);
            var font=book.createFont(); font.setFontName("Battambang"); font.setFontHeightInPoints((short)11); base.setFont(font);
            var heading=book.createCellStyle(); heading.cloneStyleFrom(base); heading.setFillForegroundColor(IndexedColors.INDIGO.getIndex()); heading.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            var white=book.createFont(); white.setBold(true); white.setColor(IndexedColors.WHITE.getIndex()); heading.setFont(white);
            var date=book.createCellStyle(); date.cloneStyleFrom(base); date.setDataFormat(book.createDataFormat().getFormat("mmm dd, yyyy"));
            var time=book.createCellStyle(); time.cloneStyleFrom(base); time.setDataFormat(book.createDataFormat().getFormat("mmm dd, yyyy hh:mm AM/PM"));
            String[] headers={"No.","Date","Truck","Distance (km)","Status","Code","Destination","KHB","General Cargo","BL/SO No.","EIR Out","EIR In","Delivery Note","Receipt","Other","Total","Note","Created at","Created by"};
            var header=sheet.createRow(0); header.setHeightInPoints(32);
            for(int c=0;c<headers.length;c++) { var cell=header.createCell(c); cell.setCellValue(headers[c]); cell.setCellStyle(heading); sheet.setColumnWidth(c,(c==6||c==16?45:c==17?26:c==18?24:18)*256); }
            int row=1; long number=scope.equals("all")?0L:(long)page*size;
            do {
                for(var item:result.records()) {
                    if(row>=1_048_576) bad("Too many Excel rows. Narrow the report filters.");
                    var target=sheet.createRow(row++); target.setHeightInPoints(42);
                    Object[] values={++number,item.date(),item.truck(),item.distance(),item.status()==null?null:item.status().name(),item.code(),item.destination(),n(item.khb()),n(item.generalCargo()),n(item.blSoNo()),n(item.eirOut()),n(item.eirIn()),n(item.deliveryNote()),n(item.receipt()),n(item.other()),item.total(),item.note(),item.createdAt(),item.createdBy()};
                    for(int c=0;c<values.length;c++) { var cell=target.createCell(c); var value=values[c]; cell.setCellStyle(c==1?date:c==17?time:base);
                        if(value instanceof Number num) cell.setCellValue(num.doubleValue()); else if(value instanceof java.time.LocalDate day) cell.setCellValue(day); else if(value instanceof java.time.LocalDateTime at) cell.setCellValue(at); else if(value!=null) cell.setCellValue(value.toString()); }
                }
                if(!scope.equals("all") || result.page()+1>=result.totalPages()) break;
                result=data(filter,result.page()+1,200);
            } while(true);
            book.write(output);
        } finally { try { book.close(); } finally { book.dispose(); } }
    }
    private int n(Integer number) { return number==null?0:number; }
    private void bad(String message) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST,message); }
}
