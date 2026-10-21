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
import sv.timdev.entity.CompanySmallTruck;
import sv.timdev.entity.TemporaryCompanySmallTruck;
import sv.timdev.entity.User;
import sv.timdev.repository.CompanySmallTruckRepository;
import sv.timdev.repository.TemporaryCompanySmallTruckRepository;
import sv.timdev.util.CompanySmallTruckRecordMatch;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class TemporaryCompanySmallTruckMatchingService {
    private final TemporaryCompanySmallTruckRepository repository;

    private final CompanySmallTruckRepository companyRepository;

    public TemporaryCompanySmallTruckMatchingService(TemporaryCompanySmallTruckRepository repository,
            CompanySmallTruckRepository companyRepository) {
        this.repository = repository;
        this.companyRepository = companyRepository;
    }

    public void synchronize(CompanySmallTruck company) {
        TemporaryCompanySmallTruck linked = repository.findByCompanySmallTruck_Id(company.getId()).orElse(null);
        if (linked != null) {
            if (CompanySmallTruckRecordMatch.matches(linked, company)) {
                deduct(linked, company, company.getUpdatedBy() != null ? company.getUpdatedBy() : company.getCreatedBy());
                return;
            }
            unlink(linked);
        }
        repository
                .findUnlinkedByLicensePlateAndDate(company.getTruck().getLicensePlate(), company.getDate())
                .stream()
                .filter(temporary -> CompanySmallTruckRecordMatch.matches(temporary, company))
                .findFirst()
                .ifPresent(temporary -> deduct(temporary, company,
                        company.getUpdatedBy() != null ? company.getUpdatedBy() : company.getCreatedBy()));
    }

    public void synchronize(TemporaryCompanySmallTruck temporary, User user) {
        CompanySmallTruck linked = temporary.getCompanySmallTruck();
        if (linked != null) {
            if (CompanySmallTruckRecordMatch.matches(temporary, linked)) {
                deduct(temporary, linked, user);
                return;
            }
            unlink(temporary);
        }
        companyRepository.findUnlinkedByLicensePlateAndDate(
                temporary.getTruck().getLicensePlate(), temporary.getDate())
                .stream()
                .filter(company -> CompanySmallTruckRecordMatch.matches(temporary, company))
                .findFirst()
                .ifPresent(company -> deduct(temporary, company, user));
    }

    public TemporaryTruckSyncMatch.Preview previewPending() {
        List<TemporaryCompanySmallTruck> pending = repository.findByStatusAndCompanySmallTruckIsNullOrderByIdAsc(Status.PENDING);
        List<TemporaryTruckSyncMatch> matches = new ArrayList<>();
        Set<Long> reserved = new HashSet<>();
        record SearchKey(java.time.LocalDate date, String plate) {}
        Map<SearchKey, List<CompanySmallTruck>> candidates = new HashMap<>();
        boolean limitReached = false;
        for (TemporaryCompanySmallTruck temporary : pending) {
            var key = new SearchKey(temporary.getDate(), temporary.getTruck().getLicensePlate());
            var company = candidates.computeIfAbsent(key,
                    k -> companyRepository.findSyncPreviewCandidatesByDate(k.plate(), k.date()))
                    .stream().filter(c -> !reserved.contains(c.getId())
                            && CompanySmallTruckRecordMatch.matches(temporary, c))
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
        CompanySmallTruck company = companyRepository.findForDeliveryOrderUpdate(companyId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Company record no longer exists."));
        TemporaryCompanySmallTruck temporary = repository.findForUpdate(temporaryId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Temporary record no longer exists."));
        if (temporary.getCompanySmallTruck() != null
                && companyId.equals(temporary.getCompanySmallTruck().getId())
                && temporary.getStatus() == Status.DEDUCTED && company.getStatus() == Status.DEDUCTED
                && CompanySmallTruckRecordMatch.matches(temporary, company)) {
            return TemporaryTruckSyncMatch.from(temporary, company);
        }
        if (temporary.getStatus() != Status.PENDING || temporary.getCompanySmallTruck() != null
                || repository.findByCompanySmallTruck_Id(companyId).isPresent()
                || !CompanySmallTruckRecordMatch.matches(temporary, company)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This match has changed or was already used. Refresh matches and try again.");
        }
        deduct(temporary, company, user);
        repository.flush();
        return TemporaryTruckSyncMatch.from(temporary, company);
    }

    public void release(Long companySmallTruckId) {
        repository.findByCompanySmallTruck_Id(companySmallTruckId).ifPresent(this::unlink);
    }

    private void deduct(TemporaryCompanySmallTruck temporary, CompanySmallTruck company, User user) {
        temporary.setCompanySmallTruck(company);
        company.setStatus(Status.DEDUCTED);
        // The temporary form/import owns the deduction date; Date is its fallback.
        company.setDeductedAt((temporary.getDeductionDate() != null
                ? temporary.getDeductionDate() : temporary.getDate()).atTime(LocalTime.now()));
        company.setDeductedBy(user);
        temporary.setStatus(Status.DEDUCTED);
        temporary.setUpdatedBy(user);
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
