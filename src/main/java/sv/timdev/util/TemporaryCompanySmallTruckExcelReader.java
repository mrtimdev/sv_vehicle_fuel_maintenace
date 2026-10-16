package sv.timdev.util;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.springframework.web.multipart.MultipartFile;

import sv.timdev.dto.TemporaryCompanySmallTruckRequestDTO;

public final class TemporaryCompanySmallTruckExcelReader {
    private TemporaryCompanySmallTruckExcelReader() {
    }

    public record ImportRow(int number, TemporaryCompanySmallTruckRequestDTO dto, String error) {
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
        for (var row : CompanySmallTruckExcelReader.read(file)) {
            if (row.error() != null) {
                rows.add(new ImportRow(row.number(), null, row.error()));
                continue;
            }
            var source = row.dto();
            if (source.getDeductionDate() == null) {
                rows.add(new ImportRow(row.number(), null, "Deduction Date is required (column I)"));
                continue;
            }
            var dto = new TemporaryCompanySmallTruckRequestDTO();
            dto.setDeductionDate(source.getDeductionDate());
            dto.setKhb(source.getKhb());
            dto.setCoke(source.getCoke());
            dto.setFsmcg(source.getFsmcg());
            dto.setOther(source.getOther());

            dto.setDate(source.getDate());
            dto.setLicensePlate(source.getLicensePlate());
            dto.setTotalDestination(source.getTotalDestination());
            dto.setTotalKm(source.getTotalKm());
            dto.setMeasurement(source.getMeasurement());
            dto.setLitreQuantity(source.getLitreQuantity());
            dto.setTotalOilsChange(source.getTotalOilsChange());
            dto.setNote(source.getNote());
            rows.add(new ImportRow(row.number(), dto, null));
        }
        return rows;
    }
}
