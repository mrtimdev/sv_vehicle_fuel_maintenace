package sv.timdev.service;

import java.time.LocalDateTime;
import java.time.LocalTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import sv.timdev.dto.Status;
import sv.timdev.entity.CompanySmallTruck;
import sv.timdev.entity.TemporaryCompanySmallTruck;
import sv.timdev.repository.TemporaryCompanySmallTruckRepository;
import sv.timdev.util.CompanySmallTruckRecordMatch;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class TemporaryCompanySmallTruckMatchingService {
    private final TemporaryCompanySmallTruckRepository repository;

    public TemporaryCompanySmallTruckMatchingService(TemporaryCompanySmallTruckRepository repository) {
        this.repository = repository;
    }

    public void synchronize(CompanySmallTruck company) {
        TemporaryCompanySmallTruck linked = repository.findByCompanySmallTruck_Id(company.getId()).orElse(null);
        if (linked != null) {
            if (CompanySmallTruckRecordMatch.matches(linked, company)) {
                deduct(linked, company);
                return;
            }
            unlink(linked);
        }
        repository
                .findByTruck_IdAndDateAndCompanySmallTruckIsNullOrderByIdAsc(company.getTruck().getId(),
                        company.getDate())
                .stream()
                .filter(temporary -> CompanySmallTruckRecordMatch.matches(temporary, company))
                .findFirst()
                .ifPresent(temporary -> deduct(temporary, company));
    }

    public void release(Long companySmallTruckId) {
        repository.findByCompanySmallTruck_Id(companySmallTruckId).ifPresent(this::unlink);
    }

    private void deduct(TemporaryCompanySmallTruck temporary, CompanySmallTruck company) {
        temporary.setCompanySmallTruck(company);
        company.setStatus(Status.DEDUCTED);
        company.setDeductedAt(company.getDate().atTime(LocalTime.now()));
        company.setDeductedBy(company.getUpdatedBy() != null ? company.getUpdatedBy() : company.getCreatedBy());
        temporary.setStatus(Status.DEDUCTED);
        temporary.setUpdatedBy(company.getUpdatedBy() != null ? company.getUpdatedBy() : company.getCreatedBy());
        repository.save(temporary);
    }

    private void unlink(TemporaryCompanySmallTruck temporary) {
        temporary.setCompanySmallTruck(null);
        temporary.setStatus(Status.PENDING);
        // Release the unique company-small-truck key before another row is linked or
        // its company record is deleted.
        repository.saveAndFlush(temporary);
    }
}
