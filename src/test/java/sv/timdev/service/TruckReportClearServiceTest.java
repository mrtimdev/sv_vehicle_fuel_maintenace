package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.math.BigDecimal;
import java.util.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import sv.timdev.dto.*;
import sv.timdev.entity.*;
import sv.timdev.enums.ClearStatus;
import sv.timdev.repository.*;

class TruckReportClearServiceTest {
    @ParameterizedTest @ValueSource(booleans = {true, false})
    void clearsOnlyDepletedPendingRecordsAndKeepsOriginalAuditOnRetry(boolean isBig) {
        var big = mock(CompanyTruckRepository.class); var small = mock(CompanySmallTruckRepository.class);
        var trucks = mock(TruckRepository.class); var loans = mock(FuelLoanService.class);
        var gate = mock(TruckMaintenanceOperationGate.class);
        var service = new TruckReportClearService(big, small, trucks, loans, gate);
        var user = new User(); var record = new CompanyTruck(); var smallRecord = new CompanySmallTruck();
        assertEquals(ClearStatus.PENDING, record.getClearStatus()); assertEquals(ClearStatus.PENDING, smallRecord.getClearStatus());
        when(big.findGarageArrivalTruckId(1L)).thenReturn(Optional.of(10L)); when(small.findGarageArrivalTruckId(1L)).thenReturn(Optional.of(10L));
        when(big.findById(1L)).thenReturn(Optional.of(record)); when(small.findById(1L)).thenReturn(Optional.of(smallRecord));
        var balances = Map.of(1L, new CompanyTruckFuelBalance(BigDecimal.TEN, BigDecimal.ONE));
        when(loans.companyTruckBalances(anyList())).thenReturn(balances); when(loans.companySmallTruckBalances(anyList())).thenReturn(balances);
        assertThrows(IllegalArgumentException.class, () -> { if (isBig) service.clearBig(1L, user); else service.clearSmall(1L, user); });
        assertNull(record.getClearedAt()); assertNull(smallRecord.getClearedAt());
        balances = Map.of(1L, new CompanyTruckFuelBalance(BigDecimal.TEN, BigDecimal.ZERO));
        when(loans.companyTruckBalances(anyList())).thenReturn(balances); when(loans.companySmallTruckBalances(anyList())).thenReturn(balances);
        record.setStatus(Status.DEDUCTED); smallRecord.setStatus(Status.DEDUCTED);
        assertThrows(IllegalArgumentException.class, () -> { if (isBig) service.clearBig(1L, user); else service.clearSmall(1L, user); });
        record.setStatus(Status.PENDING); smallRecord.setStatus(Status.PENDING);
        when(gate.blockedForOperation(10L)).thenReturn(true);
        assertThrows(IllegalArgumentException.class, () -> { if (isBig) service.clearBig(1L, user); else service.clearSmall(1L, user); });
        when(gate.blockedForOperation(10L)).thenReturn(false);
        var destination = new Destination(); var invoice = new DestinationInvoice(); invoice.setDestination(destination);
        destination.setInvoice(invoice); record.setDestination(destination);
        var smallInvoice = new SmallTruckInvoice(); smallRecord.setSmallTruckInvoice(smallInvoice);
        assertThrows(IllegalArgumentException.class, () -> { if (isBig) service.clearBig(1L, user); else service.clearSmall(1L, user); });
        var verification = new DestinationInvoiceVerify(); verification.setInvoice(invoice);
        verification.setOtherVerified(false); verification.setOtherReason("No other invoices"); invoice.setVerify(verification);
        var smallVerification = new SmallTruckInvoicesVerify(); smallVerification.setInvoice(smallInvoice);
        smallVerification.setOtherVerified(false); smallVerification.setOtherReason("No other invoices"); smallInvoice.setVerify(smallVerification);
        if (isBig) service.clearBig(1L, user); else service.clearSmall(1L, user);
        var at = isBig ? record.getClearedAt() : smallRecord.getClearedAt(); assertNotNull(at);
        assertEquals(ClearStatus.CLEARED, isBig ? record.getClearStatus() : smallRecord.getClearStatus());
        assertSame(user, isBig ? record.getClearedBy() : smallRecord.getClearedBy());
        assertEquals(sv.timdev.enums.ClearSource.FUEL_DEDUCTION, isBig ? record.getClearSource() : smallRecord.getClearSource());
        if (isBig) service.clearBig(1L, new User()); else service.clearSmall(1L, new User());
        assertEquals(at, isBig ? record.getClearedAt() : smallRecord.getClearedAt());
        assertSame(user, isBig ? record.getClearedBy() : smallRecord.getClearedBy());
        assertEquals(Status.PENDING, isBig ? record.getStatus() : smallRecord.getStatus());
        if (isBig) verify(big).save(record); else verify(small).save(smallRecord);
    }
}
