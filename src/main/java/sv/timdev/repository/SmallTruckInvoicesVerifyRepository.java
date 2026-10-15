package sv.timdev.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import sv.timdev.entity.SmallTruckInvoicesVerify;

@Repository
public interface SmallTruckInvoicesVerifyRepository extends JpaRepository<SmallTruckInvoicesVerify, Long> {

    Optional<SmallTruckInvoicesVerify> findByInvoiceId(Long invoiceId);

    @Query("SELECT v FROM SmallTruckInvoicesVerify v WHERE v.invoice.id IN :invoiceIds")
    List<SmallTruckInvoicesVerify> findByInvoiceIdIn(@Param("invoiceIds") List<Long> invoiceIds);
}
