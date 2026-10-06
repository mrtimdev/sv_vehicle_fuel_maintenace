package sv.timdev.repository;
import java.util.Optional;
import java.util.Collection;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.JpaRepository;
import sv.timdev.entity.FuelShift;
import sv.timdev.enums.FuelShiftStatus;
public interface FuelShiftRepository extends JpaRepository<FuelShift,Long> {
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths={"operator","meters"})
    Optional<FuelShift> findFirstByStatusAndDeletedAtIsNullOrderByIdAsc(FuelShiftStatus status);
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths={"operator","meters"})
    Optional<FuelShift> findFirstByOperator_IdAndStatusAndDeletedAtIsNullOrderByIdAsc(Long userId, FuelShiftStatus status);
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths={"operator","meters"})
    java.util.List<FuelShift> findAllByStatusAndDeletedAtIsNullOrderByIdAsc(FuelShiftStatus status);
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths={"operator","meters"})
    Optional<FuelShift> findFirstByStatusInOrderByClosedAtDescIdDesc(Collection<FuelShiftStatus> statuses);
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths="operator")
    Page<FuelShift> findByDeletedAtIsNull(Pageable pageable);
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths="operator")
    Page<FuelShift> findByOperator_IdAndDeletedAtIsNull(Long operatorId, Pageable pageable);
    @org.springframework.data.jpa.repository.EntityGraph(attributePaths="operator")
    @org.springframework.data.jpa.repository.Query("select s from FuelShift s where s.deletedAt is null and (:operatorId is null or s.operator.id=:operatorId) and (:status is null or s.status=:status) and (:from is null or s.openedAt>=:from) and (:until is null or s.openedAt<:until)")
    Page<FuelShift> report(@org.springframework.data.repository.query.Param("operatorId") Long operatorId,
        @org.springframework.data.repository.query.Param("status") FuelShiftStatus status,
        @org.springframework.data.repository.query.Param("from") java.time.LocalDateTime from,
        @org.springframework.data.repository.query.Param("until") java.time.LocalDateTime until, Pageable pageable);
}

