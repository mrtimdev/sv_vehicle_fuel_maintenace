package sv.timdev.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import sv.timdev.entity.DestinationInvoiceVerify;

@Repository
public interface DestinationInvoiceVerifyRepository extends JpaRepository<DestinationInvoiceVerify, Long> {

    Optional<DestinationInvoiceVerify> findByInvoiceId(Long invoiceId);

    @Query("SELECT v FROM DestinationInvoiceVerify v WHERE v.invoice.id IN :invoiceIds")
    List<DestinationInvoiceVerify> findByInvoiceIdIn(@Param("invoiceIds") List<Long> invoiceIds);
}
