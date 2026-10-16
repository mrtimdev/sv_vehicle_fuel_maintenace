package sv.timdev.util;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.web.multipart.MultipartFile;

import sv.timdev.dto.TemporaryCompanyTruckRequestDTO;

public final class TemporaryCompanyTruckExcelReader {
    private TemporaryCompanyTruckExcelReader() {
    }

    public record ImportRow(int number, TemporaryCompanyTruckRequestDTO dto, String error) {
    }

    public static List<ImportRow> read(MultipartFile file) throws IOException {
        if (file.isEmpty()) {
            throw new IllegalArgumentException("Choose a non-empty .xlsx file");
        }
        String filename = file.getOriginalFilename();
        if (filename == null || !filename.toLowerCase(Locale.ROOT).endsWith(".xlsx")) {
            throw new IllegalArgumentException("Only .xlsx files are accepted");
        }
        List<ImportRow> rows = new ArrayList<>();
        for (var row : CompanyTruckExcelReader.read(file)) {
            if (row.error() != null) {
                rows.add(new ImportRow(row.number(), null, row.error()));
                continue;
            }
            var source = row.dto();
            if (source.getDeductionDate() == null) {
                rows.add(new ImportRow(row.number(), null, "Deduction Date is required (column K)"));
                continue;
            }
            var dto = new TemporaryCompanyTruckRequestDTO();
            dto.setDeductionDate(source.getDeductionDate());
            dto.setDate(source.getDate());
            dto.setLicensePlate(source.getLicensePlate());
            dto.setTotalDestination(source.getTotalDestination());
            dto.setTotalKm(source.getTotalKm());
            dto.setAverage(source.getAverage());
            dto.setMeasurement(source.getMeasurement());
            dto.setLitreQuantity(source.getLitreQuantity());
            dto.setOtherOils(source.getOtherOils());
            dto.setTotalOilsChange(source.getTotalOilsChange());
            dto.setNote(source.getNote());
            rows.add(new ImportRow(row.number(), dto, null));
        }
        return rows;
    }
}
