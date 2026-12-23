package sv.timdev.controller;

import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import java.io.IOException;
import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import sv.timdev.service.TruckArrivalWorkbook;
import org.springframework.web.bind.annotation.*;
import sv.timdev.enums.TruckSize;
import sv.timdev.service.TruckArrivals;
import sv.timdev.service.ArrivalDates;

@Controller
@RequestMapping("/truck-arrivals")
@RequiredArgsConstructor
public class TruckArrivalController {
    private final TruckArrivals arrivals;

    @ModelAttribute("dates")
    public ArrivalDates dates(@RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate fromDate,
                              @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate toDate) {
        var dates = new ArrivalDates(fromDate,toDate);
        if (dates.reversed()) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"From Date must be on or before To Date");
        return dates;
    }

    @GetMapping
    public String workflow() { return "truck-arrivals"; }

    @GetMapping("/history")
    @ResponseBody
    public Object history(@RequestParam(defaultValue = "") String plate,
                          @RequestParam(required = false) TruckSize fleet,
                          @RequestParam(defaultValue = "0") int page,
                          @RequestParam(defaultValue = "10") int size, @ModelAttribute(value="dates",binding=false) ArrivalDates dates) {
        var overview = arrivals.overview(plate,fleet,page,size,dates);
        var rows = overview.rows();
        return Map.of("totals",overview.totals(),"items",rows.getContent(),"page",rows.getNumber(),"pages",rows.getTotalPages(),"total",rows.getTotalElements());
    }

    @GetMapping("/activity")
    @ResponseBody
    public Object activity(@RequestParam(defaultValue = "") String plate,
                           @RequestParam(defaultValue = "") String source,
                           @RequestParam(defaultValue = "") String action,
                           @RequestParam(defaultValue = "0") int page,
                          @RequestParam(defaultValue = "10") int size, @ModelAttribute(value="dates",binding=false) ArrivalDates dates) {
        var rows = arrivals.activity(plate,source,action,page,size,dates);
        return Map.of("items",rows.getContent(),"page",rows.getNumber(),"pages",rows.getTotalPages(),"total",rows.getTotalElements());
    }

    @PostMapping(value="/{view:history|activity}/excel", produces="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    @ResponseBody
    public ResponseEntity<byte[]> excel(@PathVariable String view, @RequestBody List<TruckArrivals.SelectedRow> rows,
            @ModelAttribute(value="dates",binding=false) ArrivalDates dates) throws IOException {
        return workbook(view,arrivals.selectedRows(view.equals("activity"),rows,dates),"");
    }

    private ResponseEntity<byte[]> workbook(String view, List<List<String>> rows, String suffix) throws IOException {
        try {
            return ResponseEntity.ok()
                    .cacheControl(org.springframework.http.CacheControl.noStore())
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=truck-arrivals-" + view + suffix + ".xlsx")
                    .body(TruckArrivalWorkbook.create(view.equals("activity"), rows));
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage());
        }
    }

    @GetMapping(value="/{view:history|activity}/excel", produces="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")
    @ResponseBody
    public ResponseEntity<byte[]> exportAll(@PathVariable String view,
            @RequestParam(defaultValue = "") String plate, @RequestParam(required = false) TruckSize fleet,
            @RequestParam(defaultValue = "") String source, @RequestParam(defaultValue = "") String action,
            @ModelAttribute(value="dates",binding=false) ArrivalDates dates) throws IOException {
        var rows = arrivals.filteredRows(view.equals("activity"),plate,fleet,source,action,dates);
        return workbook(view,rows,"-all-" + java.time.LocalDate.now(java.time.ZoneId.of("Asia/Phnom_Penh")));
    }

    @PostMapping("/notify")
    @ResponseBody
    public ResponseEntity<?> notifyArrival(@RequestBody TruckArrivals.Report report) {
        try {
            return ResponseEntity.ok(arrivals.report(report));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("message",ex.getMessage()));
        }
    }
}
