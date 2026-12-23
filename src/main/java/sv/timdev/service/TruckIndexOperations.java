package sv.timdev.service;

import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import lombok.RequiredArgsConstructor;
import sv.timdev.dto.Status;
import sv.timdev.entity.*;
import sv.timdev.enums.ReviseStatus;
import sv.timdev.repository.*;

@Service
@RequiredArgsConstructor
public class TruckIndexOperations {
    private final CompanyTruckService big;
    private final CompanySmallTruckService small;
    private final CompanyTruckRepository bigRepository;
    private final CompanySmallTruckRepository smallRepository;
    public record Filter(LocalDate startDate, LocalDate endDate, String query, String licensePlate, Status status, ReviseStatus reviseStatus, sv.timdev.enums.ClearStatus clearStatus, FuelDistanceSync.State syncStatus) {
        public Filter(LocalDate startDate, LocalDate endDate, String query, String licensePlate, Status status) { this(startDate,endDate,query,licensePlate,status,null,null,null); }
        public Filter {
            if (syncStatus != null) status = syncStatus.fuelStatus();
            if (startDate != null && endDate != null && startDate.isAfter(endDate)) throw bad("Start date cannot be after end date.");
        }

        private boolean basic() {
            return reviseStatus == null && clearStatus == null && syncStatus == null;
        }

        public Page<CompanyTruck> bigPage(CompanyTruckService service, Pageable page) {
            return basic() ? service.findReportWithLicensePlate(startDate, endDate, query, licensePlate, page, status)
                    : service.findIndexFiltered(startDate, endDate, query, licensePlate, page, status, reviseStatus, clearStatus, syncStatus);
        }

        public Page<CompanySmallTruck> smallPage(CompanySmallTruckService service, Pageable page) {
            return basic() ? service.findByFilterQueriesPageAndStatus(startDate, endDate, query, page, status)
                    : service.findIndexFiltered(startDate, endDate, query, page, status, reviseStatus, clearStatus, syncStatus);
        }
    }
    public static int pageSize(String value) {
        if (value == null || value.isBlank() || "all".equalsIgnoreCase(value.trim())) return Integer.MAX_VALUE;
        try { int size = Integer.parseInt(value.trim()); if (size > 0 && size <= 1000) return size; } catch (NumberFormatException ignored) { }
        throw bad("Choose a page size between 1 and 1000, or All.");
    }
    private static List<Long> selection(List<Long> ids) {
        if (ids == null || ids.isEmpty() || ids.size() > 100000 || ids.stream().anyMatch(id -> id == null || id <= 0)) throw bad("Select valid records first.");
        return ids.stream().distinct().sorted().toList();
    }
    @Transactional(readOnly = true)
    public List<CompanyTruck> bigExport(Filter filter, String scope, int page, String size, List<Long> ids) {
        if ("selected".equalsIgnoreCase(scope)) {
            var selected = selection(ids); var rows = bigRepository.findAllById(selected);
            if (rows.size() != selected.size()) throw bad("Some selected records no longer exist. Refresh the list.");
            return rows.stream().sorted(Comparator.comparing(CompanyTruck::getId).reversed()).toList();
        }
        return range(scope, page, size, p -> filter.bigPage(big, p));
    }
    @Transactional(readOnly = true)
    public List<CompanySmallTruck> smallExport(Filter filter, String scope, int page, String size, List<Long> ids) {
        if ("selected".equalsIgnoreCase(scope)) {
            var selected = selection(ids);var rows=smallRepository.findAllById(selected);
            if (rows.size() != selected.size()) throw bad("Some selected records no longer exist. Refresh the list.");
            return rows.stream().sorted(Comparator.comparing(CompanySmallTruck::getId).reversed()).toList();
        }
        return range(scope, page, size, p -> filter.smallPage(small, p));
    }
    private <T> List<T> range(String scope, int page, String sizeValue, Function<Pageable,Page<T>> query) {
        String normalizedScope = scope == null ? "page" : scope.trim().toLowerCase();
        if (page < 0 || !Set.of("page","first","last","all").contains(normalizedScope)) throw bad("Invalid export scope or page.");
        int size = pageSize(sizeValue);
        boolean all = size == Integer.MAX_VALUE || "all".equals(normalizedScope);
        long start = all || normalizedScope.equals("first") ? 0 : (long)page * size;
        long end = all || normalizedScope.equals("last") ? Long.MAX_VALUE : ((long)page + 1) * size;
        List<T> rows = new ArrayList<>();
        while (start < end) {
            int batch = (int)Math.min(200, end - start);
            var result = query.apply(new OffsetPage(start, batch));
            rows.addAll(result.getContent());
            start += result.getNumberOfElements();
            if (result.isEmpty() || start >= result.getTotalElements()) break;
        }
        return rows;
    }
    private record OffsetPage(long offset,int size) implements Pageable {
        public int getPageNumber(){return (int)Math.min(Integer.MAX_VALUE,offset/size);}
        public int getPageSize(){return size;}
        public long getOffset(){return offset;}
        public Sort getSort(){return Sort.by(Sort.Direction.DESC,"id");}
        public Pageable next(){return new OffsetPage(offset+size,size);}
        public Pageable previousOrFirst(){return new OffsetPage(Math.max(0,offset-size),size);}
        public Pageable first(){return new OffsetPage(0,size);}
        public Pageable withPage(int page){return new OffsetPage((long)page*size,size);}
        public boolean hasPrevious(){return offset>0;}
    }
    @Transactional
    public int deleteBig(List<Long> ids) {
        var selected=selection(ids);
        for (Long id:selected) {
            var record=bigRepository.lockForGarageArrival(id).orElseThrow(()->bad("A selected record no longer exists."));
            requireDeletable(record.getStatus(),record.getReviseStatus(),id);
            big.validateDelete(id);
        }
        for(Long id:selected) big.deleteById(id);
        return selected.size();
    }
    @Transactional
    public int deleteSmall(List<Long> ids) {
        var selected=selection(ids);
        for(Long id:selected) {
            var record=smallRepository.lockForGarageArrival(id).orElseThrow(()->bad("A selected record no longer exists."));
            requireDeletable(record.getStatus(),record.getReviseStatus(),id);
        }
        for(Long id:selected) small.deleteById(id);
        return selected.size();
    }
    private void requireDeletable(Status status, ReviseStatus revise, Long id) {
        if (status==Status.DEDUCTED || revise==ReviseStatus.REVISED) throw bad("Record #"+id+" is deducted or revised and cannot be deleted. No records were deleted.");
    }
    private static ResponseStatusException bad(String message){return new ResponseStatusException(HttpStatus.BAD_REQUEST,message);}
}
