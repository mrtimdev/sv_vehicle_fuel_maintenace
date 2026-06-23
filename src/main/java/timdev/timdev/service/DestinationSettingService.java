package timdev.timdev.service;

import java.io.IOException;
import java.io.InputStream;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.FormulaEvaluator;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import lombok.AllArgsConstructor;
import timdev.timdev.dto.DestinationSettingImportResult;
import timdev.timdev.entity.DestinationSetting;
import timdev.timdev.entity.User;
import timdev.timdev.repository.DestinationSettingRepository;

@AllArgsConstructor
@Service
public class DestinationSettingService {

    private DestinationSettingRepository repository;

    public DestinationSetting findByCode(String code) {
        return repository.findByCode(code);
    }
    public DestinationSetting findByName(String name) {
        return repository.findByName(name);
    }

    public Iterable<DestinationSetting> getAll() {
        return repository.findAll();
    }

    public List<DestinationSetting> getAllFiltered(String search, Sort sort) {
        return repository.searchAll(search, sort);
    }

    public Page<DestinationSetting> getAllWithPageable(String search, Pageable pageable, Sort sort) {
        return repository.searchWithPage(search, pageable);
    }

    public DestinationSetting save(DestinationSetting destinationSetting) {
        return repository.save(destinationSetting);
    }   

    public void deleteById(Long id) {
        repository.deleteById(id);
    }
    public DestinationSetting findById(Long id) {
        return repository.findById(id).orElse(null);
    }

    public List<DestinationSetting> findAllById(List<Long> ids) {
        return repository.findAllById(ids);
    }

    public List<DestinationSetting> searchSettingsByCodeAndName(String query) {
        return repository.searchSettingsByCodeAndName(query);
    }

    public DestinationSettingImportResult importExcel(MultipartFile file, User user) throws IOException {
        DestinationSettingImportResult result = new DestinationSettingImportResult();
        Set<String> fileCodes = new HashSet<>();
        Set<String> fileNames = new HashSet<>();

        try (InputStream inputStream = file.getInputStream();
             Workbook workbook = WorkbookFactory.create(inputStream)) {
            if (workbook.getNumberOfSheets() == 0) {
                throw new IllegalArgumentException("The workbook does not contain a worksheet.");
            }

            Sheet sheet = workbook.getSheetAt(0);
            DataFormatter formatter = new DataFormatter();
            FormulaEvaluator evaluator = workbook.getCreationHelper().createFormulaEvaluator();
            int headerRowIndex = findHeaderRow(sheet, formatter, evaluator);

            if (headerRowIndex < 0) {
                throw new IllegalArgumentException(
                    "Could not find the required columns: Code, Destination, Distance."
                );
            }

            for (int rowIndex = headerRowIndex + 1; rowIndex <= sheet.getLastRowNum(); rowIndex++) {
                Row row = sheet.getRow(rowIndex);
                if (row == null || isEmpty(row, formatter, evaluator)) {
                    continue;
                }

                int excelRow = rowIndex + 1;
                String code = value(row.getCell(0), formatter, evaluator).trim();
                String name = value(row.getCell(1), formatter, evaluator).trim();
                String distanceValue = value(row.getCell(2), formatter, evaluator).trim();

                if (code.isEmpty() || name.isEmpty() || distanceValue.isEmpty()) {
                    result.addError("Row " + excelRow + ": Code, Destination and Distance are required.");
                    continue;
                }

                if (code.length() > 50) {
                    result.addError("Row " + excelRow + ": Code must not exceed 50 characters.");
                    continue;
                }

                double distance;
                try {
                    distance = Double.parseDouble(distanceValue.replace(",", "").replaceAll("(?i)\\s*km$", "").trim());
                    if (!Double.isFinite(distance) || distance <= 0) {
                        throw new NumberFormatException();
                    }
                } catch (NumberFormatException exception) {
                    result.addError("Row " + excelRow + ": Distance must be a number greater than 0.");
                    continue;
                }

                String normalizedCode = code.toLowerCase(Locale.ROOT);
                String normalizedName = name.toLowerCase(Locale.ROOT);
                if (!fileCodes.add(normalizedCode)) {
                    result.addError("Row " + excelRow + ": Duplicate code '" + code + "' in this file.");
                    continue;
                }
                if (!fileNames.add(normalizedName)) {
                    result.addError("Row " + excelRow + ": Duplicate destination '" + name + "' in this file.");
                    continue;
                }
                if (repository.findByCode(code) != null) {
                    result.addError("Row " + excelRow + ": Code '" + code + "' already exists.");
                    continue;
                }
                if (repository.findByName(name) != null) {
                    result.addError("Row " + excelRow + ": Destination '" + name + "' already exists.");
                    continue;
                }

                DestinationSetting destination = new DestinationSetting();
                destination.setCode(code);
                destination.setName(name);
                destination.setDistance(distance);
                destination.setCreatedBy(user);
                try {
                    repository.save(destination);
                    result.incrementImportedCount();
                } catch (DataIntegrityViolationException exception) {
                    result.addError("Row " + excelRow + ": Code or destination already exists.");
                }
            }
        }

        return result;
    }

    private int findHeaderRow(Sheet sheet, DataFormatter formatter, FormulaEvaluator evaluator) {
        int finalRow = Math.min(sheet.getLastRowNum(), 9);
        for (int rowIndex = sheet.getFirstRowNum(); rowIndex <= finalRow; rowIndex++) {
            Row row = sheet.getRow(rowIndex);
            if (row == null) {
                continue;
            }
            String first = value(row.getCell(0), formatter, evaluator).trim();
            String second = value(row.getCell(1), formatter, evaluator).trim();
            String third = value(row.getCell(2), formatter, evaluator).trim();
            if ("code".equalsIgnoreCase(first)
                    && "destination".equalsIgnoreCase(second)
                    && "distance".equalsIgnoreCase(third)) {
                return rowIndex;
            }
        }
        return -1;
    }

    private boolean isEmpty(Row row, DataFormatter formatter, FormulaEvaluator evaluator) {
        return value(row.getCell(0), formatter, evaluator).isBlank()
            && value(row.getCell(1), formatter, evaluator).isBlank()
            && value(row.getCell(2), formatter, evaluator).isBlank();
    }

    private String value(Cell cell, DataFormatter formatter, FormulaEvaluator evaluator) {
        return cell == null ? "" : formatter.formatCellValue(cell, evaluator);
    }

    
}
