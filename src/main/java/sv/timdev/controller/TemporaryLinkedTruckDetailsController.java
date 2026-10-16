package sv.timdev.controller;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.server.ResponseStatusException;
import sv.timdev.dto.Status;
import sv.timdev.service.FuelLoanService;
import sv.timdev.service.TemporaryCompanyTruckService;
import sv.timdev.service.TemporaryCompanySmallTruckService;

@Controller
public class TemporaryLinkedTruckDetailsController {
    private final TemporaryCompanyTruckService big;
    private final TemporaryCompanySmallTruckService small;
    private final FuelLoanService loans;

    public TemporaryLinkedTruckDetailsController(TemporaryCompanyTruckService big,
            TemporaryCompanySmallTruckService small, FuelLoanService loans) {
        this.big = big; this.small = small; this.loans = loans;
    }

    @PreAuthorize("hasRole('ADMIN') or hasAuthority('TEMPORARY_COMPANY_TRUCK_ACCESS')")
    @GetMapping("/temporary/company-trucks/{id}/company-details")
    public String bigDetails(@PathVariable Long id, Model model) {
        var temporary = big.getById(id);
        var record = temporary.getCompanyTruck();
        if (temporary.getStatus() != Status.DEDUCTED || record == null) throw unavailable();
        model.addAttribute("record", record);
        model.addAttribute("balance", loans.companyTruckBalances(List.of(record)).get(record.getId()));
        return "company-trucks/details :: details";
    }

    @PreAuthorize("hasRole('ADMIN') or hasAuthority('TEMPORARY_COMPANY_SMALL_TRUCK_ACCESS')")
    @GetMapping("/temporary/company-small-trucks/{id}/company-details")
    public String smallDetails(@PathVariable Long id, Model model) {
        var temporary = small.getById(id);
        var record = temporary.getCompanySmallTruck();
        if (temporary.getStatus() != Status.DEDUCTED || record == null) throw unavailable();
        model.addAttribute("record", record);
        model.addAttribute("balance", loans.companySmallTruckBalances(List.of(record)).get(record.getId()));
        return "company-small-trucks/details :: details";
    }

    private ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "No deducted company record is linked to this entry.");
    }
}
