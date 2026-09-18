package sv.timdev.service;

import java.time.LocalDateTime;
import java.time.LocalTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import sv.timdev.dto.Status;
import sv.timdev.entity.CompanyTruck;
import sv.timdev.entity.TemporaryCompanyTruck;
import sv.timdev.repository.TemporaryCompanyTruckRepository;
import sv.timdev.util.CompanyTruckRecordMatch;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class TemporaryCompanyTruckMatchingService {
    private final TemporaryCompanyTruckRepository repository;

    public TemporaryCompanyTruckMatchingService(TemporaryCompanyTruckRepository repository) {
        this.repository = repository;
    }

    public void synchronize(CompanyTruck company) {
        TemporaryCompanyTruck linked = repository.findByCompanyTruck_Id(company.getId()).orElse(null);
        if (linked != null) {
            if (CompanyTruckRecordMatch.matches(linked, company)) {
                deduct(linked, company);
                return;
            }
            unlink(linked);
        }
        repository.findByTruck_IdAndDateAndCompanyTruckIsNullOrderByIdAsc(company.getTruck().getId(), company.getDate())
                .stream()
                .filter(temporary -> CompanyTruckRecordMatch.matches(temporary, company))
                .findFirst()
                .ifPresent(temporary -> deduct(temporary, company));
    }

    public void release(Long companyTruckId) {
        repository.findByCompanyTruck_Id(companyTruckId).ifPresent(this::unlink);
    }

    private void deduct(TemporaryCompanyTruck temporary, CompanyTruck company) {
        temporary.setCompanyTruck(company);
        company.setStatus(Status.DEDUCTED);
        company.setDeductedAt(company.getDate().atTime(LocalTime.now()));
        company.setDeductedBy(company.getUpdatedBy() != null ? company.getUpdatedBy() : company.getCreatedBy());
        temporary.setStatus(Status.DEDUCTED);
        temporary.setUpdatedBy(company.getUpdatedBy() != null ? company.getUpdatedBy() : company.getCreatedBy());
        repository.save(temporary);
    }

    private void unlink(TemporaryCompanyTruck temporary) {
        temporary.setCompanyTruck(null);
        temporary.setStatus(Status.PENDING);
        // Release the unique company-truck key before another row is linked or its
        // company record is deleted.
        repository.saveAndFlush(temporary);
    }
}
