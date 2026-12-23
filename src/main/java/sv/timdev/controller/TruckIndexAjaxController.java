package sv.timdev.controller;

import java.io.IOException;
import java.time.LocalDate;
import java.util.*;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import sv.timdev.dto.*;
import sv.timdev.service.TruckIndexOperations;

@RestController
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN') or hasAnyAuthority('COMPANY_TRUCK_CREATE','COMPANY_TRUCK_UPDATE','COMPANY_TRUCK_DELETE','COMPANY_TRUCK_VIEW')")
public class TruckIndexAjaxController {
    private final TruckIndexOperations operations;
    private final CompanyTruckController big;
    private final CompanySmallTruckController small;
    private final sv.timdev.service.TruckReportClearService clearService;
    public record Selection(List<Long> ids) {}
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('COMPANY_TRUCK_DELETE')")
    @PostMapping({"/company-trucks/ajax/delete","/company-small-trucks/ajax/delete"})
    public Map<String,Object> delete(@RequestBody Selection selection,jakarta.servlet.http.HttpServletRequest request) {
        int count=request.getServletPath().startsWith("/company-small-trucks/") ? operations.deleteSmall(selection.ids()) : operations.deleteBig(selection.ids());
        return Map.of("message",count+" records deleted.","count",count);
    }
    @org.springframework.transaction.annotation.Transactional(readOnly = true)
    @PostMapping({"/company-trucks/ajax/export","/company-small-trucks/ajax/export"})
    public void export(@RequestParam(defaultValue="page") String scope,@RequestParam(defaultValue="0") int page,
            @RequestParam(defaultValue="20") String size,@RequestParam(required=false) String query,@RequestParam(required=false) String licensePlate,
            @RequestParam(required=false) @DateTimeFormat(pattern="MMM dd, yyyy") LocalDate startDate,
            @RequestParam(required=false) @DateTimeFormat(pattern="MMM dd, yyyy") LocalDate endDate,@RequestParam(required=false) Status status,
            @RequestParam(required=false) sv.timdev.enums.ReviseStatus reviseStatus,
            @RequestParam(required=false) sv.timdev.enums.ClearStatus clearStatus,
            @RequestParam(required=false) sv.timdev.service.FuelDistanceSync.State syncStatus,
            @RequestBody(required=false) Selection selection,jakarta.servlet.http.HttpServletRequest request,HttpServletResponse response) throws IOException {
        if (syncStatus != null && !request.isUserInRole("ADMIN"))
            throw new org.springframework.web.server.ResponseStatusException(HttpStatus.FORBIDDEN);
        var filter=new TruckIndexOperations.Filter(startDate,endDate,query,licensePlate,status,reviseStatus,clearStatus,syncStatus);
        var ids=selection==null ? List.<Long>of() : selection.ids();
        if(request.getServletPath().startsWith("/company-small-trucks/")) small.exportCompanySmallTrucksReportToExcel(operations.smallExport(filter,scope,page,size,ids),response);
        else big.exportCompanyTrucksReportToExcel(operations.bigExport(filter,scope,page,size,ids),response);
    }
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('COMPANY_TRUCK_STATUS_UPDATE')")
    @PostMapping("/company-small-trucks/ajax/clear/{id}")
    public Map<String,String> clearSmall(@PathVariable Long id, @AuthenticationPrincipal CustomUserDetails user) {
        clearService.clearSmall(id,user.getUser());
        return Map.of("message","Record cleared from report.");
    }
    @PostMapping({"/company-trucks/ajax/status","/company-small-trucks/ajax/status"})
    public ResponseEntity<?> status(@RequestParam Long id,@RequestParam String action,@RequestParam(required=false) Long requestId,
            @RequestParam(required=false) String requestNote,@RequestParam(required=false) Boolean isByAdmin,
            @RequestParam(required=false) @DateTimeFormat(pattern="yyyy-MM-dd") LocalDate deductionAt,
            @AuthenticationPrincipal CustomUserDetails user,jakarta.servlet.http.HttpServletRequest request) {
        var flash=new RedirectAttributesModelMap();
        if(request.getServletPath().startsWith("/company-small-trucks/")) small.changeOilStatus(id,action,"/company-small-trucks",requestId,requestNote,isByAdmin,deductionAt,flash,user);
        else big.changeOilStatus(id,action,"/company-trucks",requestId,requestNote,isByAdmin,deductionAt,flash,user);
        var values=flash.getFlashAttributes();
        return ResponseEntity.status(values.containsKey("error")?HttpStatus.BAD_REQUEST:HttpStatus.OK).body(Map.of("message",values.containsKey("error") ? values.get("error") : values.containsKey("success") ? values.get("success") : "Status updated."));
    }
    @ExceptionHandler(org.springframework.web.server.ResponseStatusException.class)
    public ResponseEntity<?> invalid(org.springframework.web.server.ResponseStatusException ex){return ResponseEntity.status(ex.getStatusCode()).body(Map.of("message",Objects.toString(ex.getReason(),"Request failed.")));}
    @ExceptionHandler(org.springframework.dao.DataIntegrityViolationException.class)
    public ResponseEntity<?> linkedData(org.springframework.dao.DataIntegrityViolationException ex){return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message","A selected record has linked data and cannot be deleted. No records were deleted."));}
    @ExceptionHandler({IllegalStateException.class,IllegalArgumentException.class})
    public ResponseEntity<?> conflict(RuntimeException ex){return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("message",Objects.toString(ex.getMessage(),"The selected records cannot be changed.")));}
    @ExceptionHandler(Exception.class)
    public ResponseEntity<?> general(Exception ex){return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("message",Objects.toString(ex.getMessage(),"An unexpected error occurred. Please try again.")));}
}
