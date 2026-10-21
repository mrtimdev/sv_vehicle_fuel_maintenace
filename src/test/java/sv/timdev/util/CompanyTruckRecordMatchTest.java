package sv.timdev.util;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import sv.timdev.dto.Measurement;
import sv.timdev.dto.Status;
import sv.timdev.entity.CompanyTruck;
import sv.timdev.entity.TemporaryCompanyTruck;
import sv.timdev.entity.Truck;

class CompanyTruckRecordMatchTest {
    @Test
    void comparesLicensePlateInsteadOfTruckIdAndIgnoresStatus() {
        var temporary = temporary();
        var company = company();
        temporary.getTruck().setId(1L);
        company.getTruck().setId(2L);
        temporary.setStatus(Status.COMPLETED);
        company.setStatus(Status.PENDING);
        assertTrue(CompanyTruckRecordMatch.matches(temporary, company));
        company.getTruck().setLicensePlate("OTHER");
        assertFalse(CompanyTruckRecordMatch.matches(temporary, company));
    }

    @Test
    void otherOilsIsNullSafeButNullDoesNotEqualEmptyString() {
        var temporary = temporary();
        var company = company();
        assertTrue(CompanyTruckRecordMatch.matches(temporary, company));
        company.setOtherOils("");
        assertFalse(CompanyTruckRecordMatch.matches(temporary, company));
        temporary.setOtherOils("");
        assertTrue(CompanyTruckRecordMatch.matches(temporary, company));
        company.setOtherOils(" ");
        assertFalse(CompanyTruckRecordMatch.matches(temporary, company));
    }

    @Test
    void destinationCoalescesNullToEmptyWithoutCollapsingWhitespace() {
        var temporary = temporary();
        var company = company();
        company.setTotalDestination("");
        assertTrue(CompanyTruckRecordMatch.matches(temporary, company));
        temporary.setTotalDestination("Depot to Port");
        company.setTotalDestination("Depot  to Port");
        assertFalse(CompanyTruckRecordMatch.matches(temporary, company));
    }

    @Test
    void onlyFuelQuantitiesAreRoundedAndMissingNumbersStayDistinctFromZero() {
        var temporary = temporary();
        var company = company();
        temporary.setLitreQuantity(40.25); company.setLitreQuantity(40.49);
        temporary.setTotalOilsChange(45.75); company.setTotalOilsChange(46.0);
        assertTrue(CompanyTruckRecordMatch.matches(temporary, company));
        company.setLitreQuantity(40.5);
        assertFalse(CompanyTruckRecordMatch.matches(temporary, company));
        company.setLitreQuantity(40.25);
        company.setAverage(0.0);
        assertFalse(CompanyTruckRecordMatch.matches(temporary, company));
        temporary.setAverage(0.0);
        assertTrue(CompanyTruckRecordMatch.matches(temporary, company));
        company.setTotalKm(0.0);
        assertFalse(CompanyTruckRecordMatch.matches(temporary, company));
    }

    @Test
    void matchesRecordDateIndependentlyOfOptionalDeductionDates() {
        var temporary = temporary(); var company = company();
        company.setDeductionDate(company.getDeductionDate().plusDays(1));
        assertTrue(CompanyTruckRecordMatch.matches(temporary, company));
        company.setDeductionDate(null); temporary.setDeductionDate(null);
        assertTrue(CompanyTruckRecordMatch.matches(temporary, company));
        company.setDate(company.getDate().plusDays(5));
        assertFalse(CompanyTruckRecordMatch.matches(temporary, company));
        company.setDate(null); temporary.setDate(null);
        assertFalse(CompanyTruckRecordMatch.matches(temporary, company));
    }

    @Test
    void syncPreviewSearchesAndDisplaysRecordDate() {
        var temporary = temporary(); temporary.setId(1L); temporary.setDeductionDate(null);
        var company = company(); company.setId(2L); company.setDeductionDate(company.getDate().plusDays(3));
        var temporaryRepo = org.mockito.Mockito.mock(sv.timdev.repository.TemporaryCompanyTruckRepository.class);
        var companyRepo = org.mockito.Mockito.mock(sv.timdev.repository.CompanyTruckRepository.class);
        org.mockito.Mockito.when(temporaryRepo.findByStatusAndCompanyTruckIsNullOrderByIdAsc(Status.PENDING)).thenReturn(java.util.List.of(temporary));
        org.mockito.Mockito.when(companyRepo.findSyncPreviewCandidatesByDate("3D-0122", temporary.getDate())).thenReturn(java.util.List.of(company));
        var match = new sv.timdev.service.TemporaryCompanyTruckMatchingService(temporaryRepo, companyRepo).previewPending().matches().get(0);
        assertEquals(temporary.getDate(), match.date());
        assertEquals("Date", match.fields().get(0).label());
    }

    private TemporaryCompanyTruck temporary() {
        var record = new TemporaryCompanyTruck();
        record.setDate(LocalDate.of(2026, 9, 23)); record.setDeductionDate(LocalDate.of(2026, 9, 23)); record.setTruck(truck());
        record.setMeasurement(Measurement.MODERATE);
        return record;
    }

    private CompanyTruck company() {
        var record = new CompanyTruck();
        record.setDate(LocalDate.of(2026, 9, 23)); record.setDeductionDate(LocalDate.of(2026, 9, 23)); record.setTruck(truck());
        record.setMeasurement(Measurement.MODERATE);
        return record;
    }

    private Truck truck() {
        var truck = new Truck(); truck.setLicensePlate("3D-0122"); return truck;
    }
}
