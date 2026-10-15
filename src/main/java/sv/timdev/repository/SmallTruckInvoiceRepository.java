package sv.timdev.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import sv.timdev.entity.SmallTruckInvoice;

@Repository
public interface SmallTruckInvoiceRepository extends JpaRepository<SmallTruckInvoice, Long> {

    Optional<SmallTruckInvoice> findByCompanySmallTruckId(Long companySmallTruckId);
}
