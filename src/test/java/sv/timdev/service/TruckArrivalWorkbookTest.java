package sv.timdev.service;

import java.io.ByteArrayInputStream;
import java.util.List;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import sv.timdev.controller.TruckArrivalController;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import sv.timdev.enums.TruckSize;
import static org.junit.jupiter.api.Assertions.*;

class TruckArrivalWorkbookTest {
    @Test void exportRoutesReturnExcelAttachments() throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(new TruckArrivalController(mock(TruckArrivals.class,org.mockito.Mockito.CALLS_REAL_METHODS))).build();
        for (String view : List.of("history","activity")) {
            String body = view.equals("history") ? """
                    [{"id":3,"cells":["3A-4901","09:35:35","09:37:57","Receipt #5431","Telegram 09:35:35","00:05:24 h","Deducted"]}]
                    """ : """
                    [{"id":5,"cells":["Added","3A-4901 · Small truck #5431","sambath"]}]
                    """;
            var result = mvc.perform(post("/truck-arrivals/" + view + "/excel").contentType("application/json").content(body))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Disposition","attachment; filename=truck-arrivals-" + view + ".xlsx"))
                    .andExpect(content().contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .andReturn();
            try (var book = new XSSFWorkbook(new ByteArrayInputStream(result.getResponse().getContentAsByteArray()))) {
                var sheet = book.getSheetAt(0);
                assertEquals(1,sheet.getLastRowNum());
                assertEquals(view.equals("history") ? 7 : 3,sheet.getRow(1).getLastCellNum());
                assertTrue(sheet.getCTWorksheet().isSetAutoFilter());
            }
        }
    }

    @Test void allUsesFiltersAndIgnoresPagination() throws Exception {
        var service = mock(TruckArrivals.class);
        var mvc = MockMvcBuilders.standaloneSetup(new TruckArrivalController(service)).build();
        var day = java.time.LocalDate.of(2026,12,17);
        var dates = new ArrivalDates(day,day);
        when(service.filteredRows(false,"1488",TruckSize.BIG,"","",dates))
                .thenReturn(java.util.Collections.nCopies(121,List.of("3F-1488","11:00","Waiting","Waiting","—","00:00:10 h","Active")));
        when(service.filteredRows(true,"1488",null,"BIG","ADD",dates))
                .thenReturn(java.util.Collections.nCopies(121,List.of("Added","3F-1488","User")));
        for (String view : List.of("history","activity")) {
            var request = get("/truck-arrivals/"+view+"/excel").param("plate","1488").param("page","2").param("size","10")
                    .param("fromDate",day.toString()).param("toDate",day.toString());
            if (view.equals("history")) request.param("fleet","BIG");
            else request.param("source","BIG").param("action","ADD");
            var result = mvc.perform(request.accept("text/html,application/xhtml+xml,*/*;q=0.8"))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Disposition",org.hamcrest.Matchers.startsWith(
                            "attachment; filename=truck-arrivals-" + view + "-all-")))
                    .andExpect(header().string("Cache-Control","no-store"))
                    .andExpect(content().contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                    .andReturn();
            try (var book = new XSSFWorkbook(new ByteArrayInputStream(result.getResponse().getContentAsByteArray()))) {
                assertEquals(121,book.getSheetAt(0).getLastRowNum());
            }
        }
    }

    @Test void selectedExportsUseTheSameQuickRangeAsTheTable() throws Exception {
        var service = mock(TruckArrivals.class);
        var mvc = MockMvcBuilders.standaloneSetup(new TruckArrivalController(service)).build();
        for (boolean activity : List.of(false,true)) {
            var dates = activity
                    ? new ArrivalDates(java.time.LocalDate.of(2026,12,1),java.time.LocalDate.of(2026,12,31))
                    : new ArrivalDates(java.time.LocalDate.of(2026,12,11),java.time.LocalDate.of(2026,12,17));
            var cells = activity ? List.of("Added","Big truck #17435","ngettim")
                    : List.of("3A-4901","09:35:35","09:37:57","Receipt #5431","09:40:59","00:05:24 h","Deducted");
            var selection = List.of(new TruckArrivals.SelectedRow(3L,cells));
            when(service.selectedRows(activity,selection,dates)).thenReturn(List.of(cells));
            var result = mvc.perform(post("/truck-arrivals/"+(activity ? "activity" : "history")+"/excel")
                    .param("fromDate",dates.fromDate().toString()).param("toDate",dates.toDate().toString())
                    .contentType("application/json").content(new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsBytes(selection)))
                    .andExpect(status().isOk()).andReturn();
            try (var book = new XSSFWorkbook(new ByteArrayInputStream(result.getResponse().getContentAsByteArray()))) {
                var sheet = book.getSheetAt(0);
                assertEquals(1,sheet.getLastRowNum());
                for (int i=0; i<cells.size(); i++) assertEquals(cells.get(i),sheet.getRow(1).getCell(i).getStringCellValue());
            }
        }
    }

    @Test void rejectReversedDatesOnTablesAndExports() throws Exception {
        var mvc = MockMvcBuilders.standaloneSetup(new TruckArrivalController(mock(TruckArrivals.class))).build();
        for (String view : List.of("history","activity")) {
            String path = "/truck-arrivals/"+view;
            for (var request : List.of(get(path),get(path+"/excel"),post(path+"/excel").contentType("application/json").content("[]"))) {
                mvc.perform(request.param("fromDate","2026-12-17").param("toDate","2026-12-16"))
                        .andExpect(status().isBadRequest());
            }
        }
    }

    @Test void selectedRowsKeepTextAndColors() throws Exception {
        var rows = List.of(List.of("3A-4901\nSmall truck", "09:35:35", "ទីតាំង", "Receipt #5431", "Telegram 09:35:35", "00:05:24 h", "Deducted"),
                List.of("3F-1488","11:30:00","Waiting","Waiting","—","00:00:05 h","Active"));
        try (var book = new XSSFWorkbook(new ByteArrayInputStream(TruckArrivalWorkbook.create(false,rows)))) {
            var sheet = book.getSheetAt(0);
            assertEquals(2,sheet.getLastRowNum());
            assertTrue(sheet.getPaneInformation().isFreezePane());
            assertEquals("Fuel Receipt",sheet.getRow(0).getCell(3).getStringCellValue());
            for (int i=0;i<2;i++) for (int c=0;c<7;c++)
                assertEquals(rows.get(i).get(c),sheet.getRow(i+1).getCell(c).getStringCellValue());
            assertNotEquals(sheet.getRow(1).getCell(6).getCellStyle(),sheet.getRow(2).getCell(6).getCellStyle());
        }
    }
    @Test void activityIsPlainText() throws Exception {
        var row = List.of("Added","=1+1","User\n17 Dec 2026");
        try (var book = new XSSFWorkbook(new ByteArrayInputStream(TruckArrivalWorkbook.create(true,List.of(row))))) {
            var sheet = book.getSheetAt(0);
            assertEquals("Record",sheet.getRow(0).getCell(1).getStringCellValue());
            assertEquals(CellType.STRING,sheet.getRow(1).getCell(1).getCellType());
        }
        assertThrows(IllegalArgumentException.class,()-> TruckArrivalWorkbook.create(false,List.of(row)));
        var many = TruckArrivalWorkbook.create(true,java.util.Collections.nCopies(125,row));
        try (var book = new XSSFWorkbook(new ByteArrayInputStream(many))) {
            assertEquals(125,book.getSheetAt(0).getLastRowNum());
        }
    }
}
