package timdev.timdev.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicInteger;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import timdev.timdev.dto.DestinationSettingImportResult;
import timdev.timdev.repository.DestinationSettingRepository;

class DestinationSettingServiceTest {

    @Test
    void importsRowsBelowTheDestinationTemplateHeader() throws Exception {
        AtomicInteger saves = new AtomicInteger();
        DestinationSettingService service = new DestinationSettingService(repository(saves));

        MockMultipartFile file = workbookWithRows(
            new Object[] {"D-3844", "Phnom Penh - Siem Reap", 320d},
            new Object[] {"D-3845", "Phnom Penh - Battambang", "285 km"}
        );

        DestinationSettingImportResult result = service.importExcel(file, null);

        assertThat(result.getImportedCount()).isEqualTo(2);
        assertThat(result.getErrors()).isEmpty();
        assertThat(saves).hasValue(2);
    }

    @Test
    void skipsInvalidAndDuplicateRowsWithUsefulErrors() throws Exception {
        AtomicInteger saves = new AtomicInteger();
        DestinationSettingService service = new DestinationSettingService(repository(saves));

        MockMultipartFile file = workbookWithRows(
            new Object[] {"D-100", "Valid destination", 100d},
            new Object[] {"D-100", "Another destination", 120d},
            new Object[] {"D-101", "Bad distance", "not a number"}
        );

        DestinationSettingImportResult result = service.importExcel(file, null);

        assertThat(result.getImportedCount()).isEqualTo(1);
        assertThat(result.getErrors())
            .hasSize(2)
            .anyMatch(message -> message.contains("Duplicate code"))
            .anyMatch(message -> message.contains("Distance must be a number"));
        assertThat(saves).hasValue(1);
    }

    private DestinationSettingRepository repository(AtomicInteger saves) {
        return (DestinationSettingRepository) Proxy.newProxyInstance(
            DestinationSettingRepository.class.getClassLoader(),
            new Class<?>[] {DestinationSettingRepository.class},
            (proxy, method, arguments) -> {
                if (method.getName().equals("save")) {
                    saves.incrementAndGet();
                    return arguments[0];
                }
                if (method.getName().equals("findByCode") || method.getName().equals("findByName")) {
                    return null;
                }
                if (method.getName().equals("toString")) {
                    return "DestinationSettingRepository test proxy";
                }
                throw new UnsupportedOperationException(method.getName());
            }
        );
    }

    private MockMultipartFile workbookWithRows(Object[]... values) throws Exception {
        try (Workbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Destinations");
            sheet.createRow(0).createCell(0).setCellValue("Import New Destination");
            Row header = sheet.createRow(1);
            header.createCell(0).setCellValue("Code");
            header.createCell(1).setCellValue("Destination");
            header.createCell(2).setCellValue("Distance");

            for (int index = 0; index < values.length; index++) {
                Row row = sheet.createRow(index + 2);
                row.createCell(0).setCellValue((String) values[index][0]);
                row.createCell(1).setCellValue((String) values[index][1]);
                if (values[index][2] instanceof Number number) {
                    row.createCell(2).setCellValue(number.doubleValue());
                } else {
                    row.createCell(2).setCellValue((String) values[index][2]);
                }
            }

            workbook.write(output);
            return new MockMultipartFile(
                "file",
                "destinations.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                output.toByteArray()
            );
        }
    }
}
