package sv.timdev.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import sv.timdev.entity.DestinationInvoice;

@Repository
public interface DestinationInvoiceRepository extends JpaRepository<DestinationInvoice, Long> {

    Optional<DestinationInvoice> findByDestinationId(Long destinationId);
}
