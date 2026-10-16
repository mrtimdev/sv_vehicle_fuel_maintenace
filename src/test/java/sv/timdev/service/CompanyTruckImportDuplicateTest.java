package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import sv.timdev.dto.CompanyTruckRequestDTO;
import sv.timdev.dto.Status;
import sv.timdev.entity.*;
import sv.timdev.repository.*;

@ExtendWith(MockitoExtension.class)
class CompanyTruckImportDuplicateTest {
    @Mock CompanyTruckRepository repository;
    @Mock TruckRepository truckRepository;
    @Mock UserRepository userRepository;
    @Mock DestinationRepository destinationRepository;
    @Mock DestinationSettingRepository destinationSettingRepository;
    @Mock FuelLoanService fuelLoanService;
    @Mock TemporaryCompanyTruckMatchingService temporaryMatchingService;
    @InjectMocks CompanyTruckService service;

    private final LocalDate date = LocalDate.of(2026, 9, 2);
    private Truck truck;
    private User user;
    private DestinationSetting setting;
    private Destination destination;

    @BeforeEach void setup() {
        truck = new Truck(); truck.setId(10L); truck.setLicensePlate("ABC-123");
        user = new User(); user.setId(20L);
        setting = new DestinationSetting(); setting.setId(30L); setting.setCode("DEST-01"); setting.setName("Depot to Port");
        destination = new Destination(); destination.setId(40L); destination.setDate(date); destination.setTruck(truck);
        destination.setSetting(setting); destination.setCode(setting.getCode()); destination.setName(setting.getName());
    }

    private void validDestination() {
        when(destinationSettingRepository.findByCodeOrName(anyString())).thenReturn(List.of(setting));
        when(destinationRepository.findByDateAndTruckIdAndSettingId(date, 10L, 30L)).thenReturn(List.of(destination));
    }

    private void canSave() {
        when(truckRepository.findById(10L)).thenReturn(Optional.of(truck));
        when(userRepository.findById(20L)).thenReturn(Optional.of(user));
        when(repository.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    @ParameterizedTest @ValueSource(strings = {" DEST-01 ", " Depot to Port "})
    void acceptsCodeOrNameAndLinksDestinationBeforeCompletingIt(String value) {
        validDestination(); canSave();
        var dto = dto(); dto.setTotalDestination(value);
        CompanyTruck saved = service.createTruck(dto);
        assertSame(destination, saved.getDestination());
        assertEquals(setting.getName(), saved.getTotalDestination());
        assertEquals(Status.COMPLETED, destination.getStatus());
        verify(destinationSettingRepository).findByCodeOrName(value.trim());
        verify(temporaryMatchingService).synchronize(saved);
        verify(fuelLoanService).calculateForTruck(10L, "System");
    }

    @Test void missingSettingDoesNotSaveOrChangeDestination() {
        var ex = assertThrows(IllegalArgumentException.class, () -> service.createTruck(dto()));
        assertTrue(ex.getMessage().contains("Destination Setting not found"));
        verifyNoInteractions(destinationRepository, temporaryMatchingService, fuelLoanService);
        verify(repository, never()).save(any());
    }

    @Test void missingDatedDestinationDoesNotSave() {
        when(destinationSettingRepository.findByCodeOrName(anyString())).thenReturn(List.of(setting));
        assertTrue(assertThrows(IllegalArgumentException.class, () -> service.createTruck(dto()))
                .getMessage().contains("No destination found"));
        verify(repository, never()).save(any());
    }

    @Test void mismatchedSelectedDestinationIsRejected() {
        validDestination(); var dto = dto(); dto.setDestinationId(999L);
        assertTrue(assertThrows(IllegalArgumentException.class, () -> service.createTruck(dto))
                .getMessage().contains("Selected destination does not match"));
        verify(repository, never()).save(any());
    }

    @Test void mismatchedDestinationCodeOrNameIsRejected() {
        validDestination(); destination.setName("Wrong destination");
        assertTrue(assertThrows(IllegalArgumentException.class, () -> service.createTruck(dto()))
                .getMessage().contains("code and name do not match"));
        verify(repository, never()).save(any());
    }

    @Test void ambiguousSettingOrDuplicateDestinationsAreRejected() {
        when(destinationSettingRepository.findByCodeOrName(anyString())).thenReturn(List.of(setting, new DestinationSetting()));
        assertTrue(assertThrows(IllegalArgumentException.class, () -> service.createTruck(dto()))
                .getMessage().contains("Ambiguous"));
        when(destinationSettingRepository.findByCodeOrName(anyString())).thenReturn(List.of(setting));
        when(destinationRepository.findByDateAndTruckIdAndSettingId(date, 10L, 30L)).thenReturn(List.of(destination, destination));
        assertTrue(assertThrows(IllegalArgumentException.class, () -> service.createTruck(dto()))
                .getMessage().contains("Duplicate destinations"));
    }

    @ParameterizedTest @EnumSource(Status.class)
    void rejectsExistingReportRegardlessOfStatusOrMileage(Status status) {
        validDestination();
        when(truckRepository.findByLicensePlate("ABC-123")).thenReturn(Optional.of(truck));
        CompanyTruck old = existing(); old.setStatus(status); old.setTotalDestination(" dest-01 "); old.setTotalKm(999.0);
        when(repository.findAllByDateAndTruck_Id(date, 10L)).thenReturn(List.of(old));
        assertTrue(assertThrows(IllegalArgumentException.class, () -> service.saveTruckFromExcel(dto(), user))
                .getMessage().contains("Duplicate company truck report"));
        verify(repository, never()).save(any()); verify(repository, never()).saveAll(any());
        verify(destinationRepository, never()).save(any());
        verifyNoInteractions(temporaryMatchingService, fuelLoanService);
        assertEquals(Status.PENDING, destination.getStatus());
    }

    @Test void unchangedEditExcludesItselfAndAllowsItsCompletedDestination() {
        validDestination(); canSave();
        CompanyTruck old = existing(); old.setDestination(destination); destination.setStatus(Status.COMPLETED);
        when(repository.findById(50L)).thenReturn(Optional.of(old));
        when(repository.findAllByDateAndTruck_Id(date, 10L)).thenReturn(List.of(old));
        var dto = dto(); dto.setNote("Corrected note");
        service.updateTruck(50L, dto);
        assertEquals("Corrected note", old.getNote());
        verify(fuelLoanService).synchronizeCompanyTruckLoans(old, 10L, "System");
    }

    @Test void editCannotCollideWithAnotherReportAndDoesNotMutateExistingRecord() {
        validDestination();
        CompanyTruck old = existing(); old.setTotalDestination("Other route");
        when(repository.findById(50L)).thenReturn(Optional.of(old));
        CompanyTruck duplicate = existing(); duplicate.setId(51L);
        when(repository.findAllByDateAndTruck_Id(date, 10L)).thenReturn(List.of(old, duplicate));
        assertThrows(IllegalArgumentException.class, () -> service.updateTruck(50L, dto()));
        assertEquals("Other route", old.getTotalDestination());
        verify(repository, never()).save(any());
    }

    @Test void cannotCreateAgainstCompletedDestinationWithoutItsOwnReport() {
        validDestination(); destination.setStatus(Status.COMPLETED);
        assertTrue(assertThrows(IllegalArgumentException.class, () -> service.createTruck(dto()))
                .getMessage().contains("already COMPLETED"));
        verify(repository, never()).save(any());
    }

    @Test void wholeUploadRejectsDuplicateCodeAndNameRowsBeforeAnySave() throws Exception {
        validDestination(); when(truckRepository.findByLicensePlate("ABC-123")).thenReturn(Optional.of(truck));
        var ex = assertThrows(IllegalArgumentException.class,
                () -> service.importExcel(upload("DEST-01", "Depot to Port"), user));
        assertTrue(ex.getMessage().contains("Row 8"));
        assertTrue(ex.getMessage().contains("same date, truck and destination as row 6"));
        verify(repository, never()).save(any()); verify(destinationRepository, never()).save(any());
        verifyNoInteractions(temporaryMatchingService, fuelLoanService);
    }

    @Test void laterInvalidRowPreventsEarlierValidRowFromBeingSaved() throws Exception {
        when(truckRepository.findByLicensePlate("ABC-123")).thenReturn(Optional.of(truck));
        when(destinationSettingRepository.findByCodeOrName("DEST-01")).thenReturn(List.of(setting));
        when(destinationRepository.findByDateAndTruckIdAndSettingId(date, 10L, 30L)).thenReturn(List.of(destination));
        var ex = assertThrows(IllegalArgumentException.class, () -> service.importExcel(upload("DEST-01", "UNKNOWN"), user));
        assertTrue(ex.getMessage().contains("Row 8: Destination Setting not found"));
        verify(repository, never()).save(any()); verify(destinationRepository, never()).save(any());
    }

    @Test void incompleteRowIsReportedInsteadOfSilentlySkipped() throws Exception {
        var ex = assertThrows(IllegalArgumentException.class, () -> service.readExcel(upload("DEST-01", null)));
        assertTrue(ex.getMessage().contains("Row 8: Litre quantity is required"));
    }

    private CompanyTruck existing() {
        CompanyTruck old = new CompanyTruck(); old.setId(50L); old.setDate(date); old.setTruck(truck);
        old.setTotalDestination(setting.getName()); return old;
    }

    private CompanyTruckRequestDTO dto() {
        var dto = new CompanyTruckRequestDTO(); dto.setDate(date); dto.setDeductionDate(date); dto.setLicensePlate(" ABC-123 "); dto.setTruckId(10L);
        dto.setTotalDestination(" DEST-01 "); dto.setTotalKm(125.0); dto.setLitreQuantity(40.0);
        dto.setCreatedBy(20L); dto.setUpdatedBy(20L); return dto;
    }

    private MockMultipartFile upload(String first, String second) throws Exception {
        try (var workbook = new XSSFWorkbook(); var output = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet();
            for (int index : new int[] {5, 7}) {
                var row = sheet.createRow(index); row.createCell(0).setCellValue(date.toString()); row.createCell(10).setCellValue(date.toString());
                row.createCell(1).setCellValue("ABC-123"); row.createCell(3).setCellValue(index == 5 ? first : second);
                row.createCell(6).setCellValue("MODERATE");
                if (index == 5 || second != null) row.createCell(7).setCellValue(40);
            }
            workbook.write(output);
            return new MockMultipartFile("file", "trucks.xlsx", "application/octet-stream", output.toByteArray());
        }
    }
}
