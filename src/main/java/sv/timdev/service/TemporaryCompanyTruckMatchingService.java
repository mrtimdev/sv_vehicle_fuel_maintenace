package sv.timdev.service;

import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import sv.timdev.dto.TemporaryTruckSyncMatch;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import sv.timdev.dto.Status;
import sv.timdev.entity.CompanyTruck;
import sv.timdev.entity.TemporaryCompanyTruck;
import sv.timdev.entity.User;
import sv.timdev.repository.CompanyTruckRepository;
import sv.timdev.repository.TemporaryCompanyTruckRepository;
import sv.timdev.util.CompanyTruckRecordMatch;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class TemporaryCompanyTruckMatchingService {
    private final TemporaryCompanyTruckRepository repository;

    private final CompanyTruckRepository companyRepository;

    public TemporaryCompanyTruckMatchingService(TemporaryCompanyTruckRepository repository,
            CompanyTruckRepository companyRepository) {
        this.repository = repository;
        this.companyRepository = companyRepository;
    }

    public void synchronize(CompanyTruck company) {
        TemporaryCompanyTruck linked = repository.findByCompanyTruck_Id(company.getId()).orElse(null);
        if (linked != null) {
            if (CompanyTruckRecordMatch.matches(linked, company)) {
                deduct(linked, company, company.getUpdatedBy() != null ? company.getUpdatedBy() : company.getCreatedBy());
                return;
            }
            unlink(linked);
        }
        repository.findUnlinkedByLicensePlateAndDate(company.getTruck().getLicensePlate(), company.getDate())
                .stream()
                .filter(temporary -> CompanyTruckRecordMatch.matches(temporary, company))
                .findFirst()
                .ifPresent(temporary -> deduct(temporary, company,
                        company.getUpdatedBy() != null ? company.getUpdatedBy() : company.getCreatedBy()));
    }

    public void synchronize(TemporaryCompanyTruck temporary, User user) {
        CompanyTruck linked = temporary.getCompanyTruck();
        if (linked != null) {
            if (CompanyTruckRecordMatch.matches(temporary, linked)) {
                deduct(temporary, linked, user);
                return;
            }
            unlink(temporary);
        }
        companyRepository.findUnlinkedByLicensePlateAndDate(
                temporary.getTruck().getLicensePlate(), temporary.getDate())
                .stream()
                .filter(company -> CompanyTruckRecordMatch.matches(temporary, company))
                .findFirst()
                .ifPresent(company -> deduct(temporary, company, user));
    }

    public TemporaryTruckSyncMatch.Preview previewPending() {
        List<TemporaryCompanyTruck> pending = repository.findByStatusAndCompanyTruckIsNullOrderByIdAsc(Status.PENDING);
        List<TemporaryTruckSyncMatch> matches = new ArrayList<>();
        Set<Long> reserved = new HashSet<>();
        record SearchKey(java.time.LocalDate date, String plate) {}
        Map<SearchKey, List<CompanyTruck>> candidates = new HashMap<>();
        boolean limitReached = false;
        for (TemporaryCompanyTruck temporary : pending) {
            var key = new SearchKey(temporary.getDate(), temporary.getTruck().getLicensePlate());
            var company = candidates.computeIfAbsent(key,
                    k -> companyRepository.findSyncPreviewCandidatesByDate(k.plate(), k.date()))
                    .stream().filter(c -> !reserved.contains(c.getId())
                            && CompanyTruckRecordMatch.matches(temporary, c))
                    .findFirst().orElse(null);
            if (company == null) continue;
            if (matches.size() == 100) {
                limitReached = true;
                break;
            }
            reserved.add(company.getId());
            matches.add(TemporaryTruckSyncMatch.from(temporary, company));
        }
        return new TemporaryTruckSyncMatch.Preview(matches, pending.size(), limitReached);
    }

    public TemporaryTruckSyncMatch deductPendingMatch(Long temporaryId, Long companyId, User user) {
        // Lock the company first, then the temporary, and validate the exact previewed pair.
        CompanyTruck company = companyRepository.findForDeliveryOrderUpdate(companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Company record no longer exists."));
        TemporaryCompanyTruck temporary = repository.findForUpdate(temporaryId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Temporary record no longer exists."));
        if (temporary.getCompanyTruck() != null
                && companyId.equals(temporary.getCompanyTruck().getId())
                && temporary.getStatus() == Status.DEDUCTED && company.getStatus() == Status.DEDUCTED
                && CompanyTruckRecordMatch.matches(temporary, company)) {
            return TemporaryTruckSyncMatch.from(temporary, company);
        }
        if (temporary.getStatus() != Status.PENDING || temporary.getCompanyTruck() != null
                || repository.findByCompanyTruck_Id(companyId).isPresent()
                || !CompanyTruckRecordMatch.matches(temporary, company)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This match has changed or was already used. Refresh matches and try again.");
        }
        deduct(temporary, company, user);
        repository.flush();
        return TemporaryTruckSyncMatch.from(temporary, company);
    }

    public void release(Long companyTruckId) {
        repository.findByCompanyTruck_Id(companyTruckId).ifPresent(this::unlink);
    }

    private void deduct(TemporaryCompanyTruck temporary, CompanyTruck company, User user) {
        temporary.setCompanyTruck(company);
        company.setStatus(Status.DEDUCTED);
        // The temporary form/import owns the deduction date; Date is its fallback.
        company.setDeductedAt((temporary.getDeductionDate() != null
                ? temporary.getDeductionDate() : temporary.getDate()).atTime(LocalTime.now()));
        company.setDeductedBy(user);
        temporary.setStatus(Status.DEDUCTED);
        temporary.setUpdatedBy(user);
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
