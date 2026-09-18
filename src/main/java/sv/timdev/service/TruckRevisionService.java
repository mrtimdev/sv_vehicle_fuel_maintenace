package sv.timdev.service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import sv.timdev.dto.Status;
import sv.timdev.dto.TruckRevisionHistoryDTO;
import sv.timdev.entity.TruckRevisionHistory;
import sv.timdev.repository.TruckRevisionHistoryRepository;
import sv.timdev.dto.TruckRevisionItemDTO;
import sv.timdev.dto.TruckRevisionRequestDTO;
import sv.timdev.entity.CompanySmallTruck;
import sv.timdev.entity.CompanyTruck;
import sv.timdev.entity.User;
import sv.timdev.enums.ReviseStatus;
import sv.timdev.repository.CompanySmallTruckRepository;
import sv.timdev.repository.CompanyTruckRepository;

@Service
public class TruckRevisionService {

    public static final String BIG = "BIG";
    public static final String SMALL = "SMALL";

    private final CompanyTruckRepository companyTruckRepository;
    private final CompanySmallTruckRepository companySmallTruckRepository;

    private final TruckRevisionHistoryRepository historyRepository;

    public TruckRevisionService(
            CompanyTruckRepository companyTruckRepository,
            CompanySmallTruckRepository companySmallTruckRepository,
            TruckRevisionHistoryRepository historyRepository) {
        this.companyTruckRepository = companyTruckRepository;
        this.companySmallTruckRepository = companySmallTruckRepository;
        this.historyRepository = historyRepository;
    }

    @Transactional(readOnly = true)
    public List<TruckRevisionItemDTO> findPendingRevisions(String truckType, String query) {
        return findRevisions(truckType, query, ReviseStatus.PENDING);
    }

    @Transactional(readOnly = true)
    public List<TruckRevisionItemDTO> findRevisedRecords(String truckType, String query) {
        return findRevisions(truckType, query, ReviseStatus.REVISED);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> findPendingRevisionsPage(String truckType, String query,
            LocalDate startDate, LocalDate endDate, int page, int size) {
        return findRevisionsPage(truckType, query, ReviseStatus.PENDING, startDate, endDate, page, size);
    }

    @Transactional(readOnly = true)
    public Map<String, Object> findRevisedRecordsPage(String truckType, String query,
            LocalDate startDate, LocalDate endDate, int page, int size) {
        return findRevisionsPage(truckType, query, ReviseStatus.REVISED, startDate, endDate, page, size);
    }

    private Map<String, Object> findRevisionsPage(String truckType, String query, ReviseStatus status,
            LocalDate startDate, LocalDate endDate, int page, int size) {
        String normalizedType = normalizeType(truckType, true);
        String normalizedQuery = query == null ? "" : query.trim();
        Status requiredStatus = status == ReviseStatus.PENDING ? Status.PENDING : null;

        Pageable bigPageable = PageRequest.of(0, Integer.MAX_VALUE, Sort.by(Sort.Direction.DESC, "date", "id"));
        Pageable smallPageable = PageRequest.of(0, Integer.MAX_VALUE, Sort.by(Sort.Direction.DESC, "date", "id"));

        List<TruckRevisionItemDTO> allItems = new ArrayList<>();
        if (!SMALL.equals(normalizedType)) {
            companyTruckRepository.findRevisionsPage(status, requiredStatus, normalizedQuery, startDate, endDate, bigPageable)
                    .forEach(record -> allItems.add(toDto(record, 1)));
        }
        if (!BIG.equals(normalizedType)) {
            companySmallTruckRepository.findRevisionsPage(status, requiredStatus, normalizedQuery, startDate, endDate, smallPageable)
                    .forEach(record -> allItems.add(toDto(record, 1)));
        }

        allItems.sort(Comparator.comparing(TruckRevisionItemDTO::date).reversed()
                .thenComparing(Comparator.comparing(TruckRevisionItemDTO::id).reversed()));

        long totalElements = allItems.size();
        int totalPages = size > 0 ? (int) Math.ceil((double) totalElements / size) : 1;
        int fromIndex = Math.min(page * size, allItems.size());
        int toIndex = Math.min(fromIndex + size, allItems.size());
        List<TruckRevisionItemDTO> pageContent = allItems.subList(fromIndex, toIndex);

        return Map.of(
                "content", pageContent,
                "currentPage", page,
                "totalPages", totalPages,
                "totalElements", totalElements,
                "pageSize", size);
    }

    private List<TruckRevisionItemDTO> findRevisions(String truckType, String query, ReviseStatus status) {
        String normalizedType = normalizeType(truckType, true);
        String normalizedQuery = query == null ? "" : query.trim();
        Status requiredStatus = status == ReviseStatus.PENDING ? Status.PENDING : null;
        List<TruckRevisionItemDTO> items = new ArrayList<>();
        if (!SMALL.equals(normalizedType)) {
            companyTruckRepository.findRevisions(status, requiredStatus, normalizedQuery)
                    .forEach(record -> items.add(toDto(record, 1)));
        }
        if (!BIG.equals(normalizedType)) {
            companySmallTruckRepository.findRevisions(status, requiredStatus, normalizedQuery)
                    .forEach(record -> items.add(toDto(record, 1)));
        }
        return items.stream()
                .sorted((left, right) -> {
                    int dateOrder = right.date().compareTo(left.date());
                    return dateOrder != 0 ? dateOrder : right.id().compareTo(left.id());
                })
                .toList();
    }

    @Transactional(readOnly = true)
    public TruckRevisionItemDTO findByTypeAndId(String truckType, Long id) {
        String normalizedType = normalizeType(truckType, false);
        if (BIG.equals(normalizedType)) {
            CompanyTruck record = companyTruckRepository.findById(id)
                    .orElseThrow(() -> new IllegalArgumentException("Big truck record not found: " + id));
            return toDto(record, 1);
        }

        CompanySmallTruck record = companySmallTruckRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Small truck record not found: " + id));
        return toDto(record, 1);
    }

    @Transactional
    public TruckRevisionItemDTO completeRevision(
            String truckType,
            Long id,
            TruckRevisionRequestDTO request,
            User user) {
        String normalizedType = normalizeType(truckType, false);
        return BIG.equals(normalizedType)
                ? reviseBigTruck(id, request, user)
                : reviseSmallTruck(id, request, user);
    }

    private TruckRevisionItemDTO reviseBigTruck(Long id, TruckRevisionRequestDTO request, User user) {
        CompanyTruck selected = companyTruckRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Big truck record not found: " + id));

        if ((selected.getReviseStatus() != ReviseStatus.PENDING && selected.getReviseStatus() != ReviseStatus.REVISED)
                || selected.getStatus() != Status.PENDING) {
            throw new IllegalStateException("Only pending records can be revised");
        }
        requireChanges(selected.getTotalDestination(), selected.getTotalKm(), request);
        saveHistory(BIG, id, selected.getTotalDestination(), selected.getTotalKm(), request, user);
        applyBigTruckChanges(selected, request);
        selected.setReviseStatus(ReviseStatus.REVISED);
        selected.setUpdatedBy(user);
        selected.setUpdatedAt(LocalDateTime.now());
        companyTruckRepository.save(selected);
        return toDto(selected, 1);
    }

    private TruckRevisionItemDTO reviseSmallTruck(Long id, TruckRevisionRequestDTO request, User user) {
        CompanySmallTruck selected = companySmallTruckRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Small truck record not found: " + id));

        if ((selected.getReviseStatus() != ReviseStatus.PENDING && selected.getReviseStatus() != ReviseStatus.REVISED)
                || selected.getStatus() != Status.PENDING) {
            throw new IllegalStateException("Only pending records can be revised");
        }
        requireChanges(selected.getTotalDestination(), selected.getTotalKm(), request);
        saveHistory(SMALL, id, selected.getTotalDestination(), selected.getTotalKm(), request, user);
        applySmallTruckChanges(selected, request);
        selected.setReviseStatus(ReviseStatus.REVISED);
        selected.setUpdatedBy(user);
        selected.setUpdatedAt(LocalDateTime.now());
        companySmallTruckRepository.save(selected);
        return toDto(selected, 1);
    }

    private void applyBigTruckChanges(CompanyTruck record, TruckRevisionRequestDTO request) {
        record.setTotalDestination(request.getTotalDestination().trim());
        record.setTotalKm(request.getTotalKm());
        recalculateFuel(record.getAverage(), record.getOtherOils(), request.getTotalKm(),
                record::setLitreQuantity, record::setTotalOilsChange);
    }

    private void applySmallTruckChanges(CompanySmallTruck record, TruckRevisionRequestDTO request) {
        record.setTotalDestination(request.getTotalDestination().trim());
        record.setTotalKm(request.getTotalKm());
        recalculateFuel(record.getAverage(), record.getOtherOils(), request.getTotalKm(),
                record::setLitreQuantity, record::setTotalOilsChange);
    }

    private void recalculateFuel(Double average, String otherOilsStr, Double totalKm,
            java.util.function.Consumer<Double> setLitreQuantity,
            java.util.function.Consumer<Double> setTotalOilsChange) {
        double avg = average != null ? average : 0;
        double otherOils = 0;
        if (otherOilsStr != null && !otherOilsStr.isBlank()) {
            try { otherOils = Double.parseDouble(otherOilsStr.trim()); } catch (NumberFormatException ignored) {}
        }
        double km = totalKm != null ? totalKm : 0;
        double litreQuantity = Math.round(((km * avg) - otherOils - 10) * 100.0) / 100.0;
        double totalFuelFilling = Math.round((litreQuantity + otherOils) * 100.0) / 100.0;
        setLitreQuantity.accept(litreQuantity);
        setTotalOilsChange.accept(totalFuelFilling);
    }

    private TruckRevisionItemDTO toDto(CompanyTruck record, int groupSize) {
        return new TruckRevisionItemDTO(
                record.getId(), BIG, record.getDate(), record.getTruck().getId(),
                record.getTruck().getLicensePlate(), record.getTotalDestination(), record.getTotalKm(),
                record.getAverage(), enumName(record.getMeasurement()), record.getLitreQuantity(),
                record.getTotalOilsChange(), record.getOtherOils(), record.getNote(),
                enumName(record.getReviseStatus()), enumName(record.getDuplicateStatus()), groupSize, histories(BIG, record.getId()), enumName(record.getStatus()));
    }

    private TruckRevisionItemDTO toDto(CompanySmallTruck record, int groupSize) {
        return new TruckRevisionItemDTO(
                record.getId(), SMALL, record.getDate(), record.getTruck().getId(),
                record.getTruck().getLicensePlate(), record.getTotalDestination(), record.getTotalKm(),
                record.getAverage(), record.getMeasurement(), record.getLitreQuantity(),
                record.getTotalOilsChange(), record.getOtherOils(), record.getNote(),
                enumName(record.getReviseStatus()), enumName(record.getDuplicateStatus()),
                groupSize, histories(SMALL, record.getId()), enumName(record.getStatus()));
    }

    private void requireChanges(String destination, Double totalKm, TruckRevisionRequestDTO request) {
        String originalDestination = destination == null ? "" : destination.trim();
        boolean sameKm = Objects.equals(totalKm, request.getTotalKm())
                || (totalKm != null && request.getTotalKm() != null
                    && totalKm.doubleValue() == request.getTotalKm().doubleValue());
        if (originalDestination.equals(request.getTotalDestination().trim()) && sameKm) {
            throw new IllegalArgumentException("No changes: Destination and Total KM have not changed");
        }
    }

    private void saveHistory(String type, Long id, String destination, Double totalKm,
            TruckRevisionRequestDTO request, User user) {
        historyRepository.save(new TruckRevisionHistory(type, id, destination, totalKm,
                request.getTotalDestination().trim(), request.getTotalKm(),
                user.getId(), user.getUsername(), LocalDateTime.now()));
    }

    private List<TruckRevisionHistoryDTO> histories(String type, Long id) {
        return historyRepository.findByTruckTypeAndRecordIdOrderByRevisedAtDescIdDesc(type, id)
                .stream().map(TruckRevisionHistoryDTO::from).toList();
    }

    private String normalizeType(String truckType, boolean allowAll) {
        String normalized = truckType == null ? "ALL" : truckType.trim().toUpperCase(Locale.ROOT);
        if (BIG.equals(normalized) || SMALL.equals(normalized) || (allowAll && "ALL".equals(normalized))) {
            return normalized;
        }
        throw new IllegalArgumentException("Truck type must be BIG" + (allowAll ? ", SMALL, or ALL" : " or SMALL"));
    }

    private String enumName(Enum<?> value) {
        return value == null ? null : value.name();
    }

}
