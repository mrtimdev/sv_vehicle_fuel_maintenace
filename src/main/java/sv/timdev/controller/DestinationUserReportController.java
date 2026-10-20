package sv.timdev.controller;

import java.time.LocalDate;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import sv.timdev.service.DestinationUserReportService;
import sv.timdev.repository.DestinationUserReportRepository.*;

@Controller
@RequestMapping("/destinations/user-report")
@PreAuthorize("hasAuthority('DESTINATION_VIEW')")
public class DestinationUserReportController {
    private final DestinationUserReportService service;
    public DestinationUserReportController(DestinationUserReportService service) { this.service=service; }
    @GetMapping public String index() { return "destinations/user-report"; }
    @GetMapping("/data") @ResponseBody
    public Result data(@RequestParam(defaultValue="") String query,@RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="50") int size,@RequestParam(defaultValue="date") String sortBy,
            @RequestParam(defaultValue="desc") String order,
            @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return service.data(new Filter(query,startDate,endDate,sortBy,order),page,size);
    }
    @GetMapping("/export")
    public void export(@RequestParam(defaultValue="") String query,@RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="50") int size,@RequestParam(defaultValue="date") String sortBy,
            @RequestParam(defaultValue="desc") String order,@RequestParam(defaultValue="page") String scope,
            @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required=false) @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate endDate,
            jakarta.servlet.http.HttpServletResponse response) throws java.io.IOException {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition","attachment; filename=destinations-report.xlsx"); response.setHeader("Cache-Control","no-store");
        service.export(new Filter(query,startDate,endDate,sortBy,order),page,size,scope,response.getOutputStream());
    }
}
