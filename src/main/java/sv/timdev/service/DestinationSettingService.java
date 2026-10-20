package sv.timdev.service;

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
import sv.timdev.dto.DestinationSettingImportResult;
import sv.timdev.entity.DestinationSetting;
import sv.timdev.entity.User;
import sv.timdev.repository.DestinationSettingRepository;

@AllArgsConstructor
@Service
public class DestinationSettingService {

    private DestinationSettingRepository repository;

    public record CodeOptions(String nextCode, java.util.List<String> availableCodes, long missingCount, int offset, boolean more) {}

    public CodeOptions codeOptions(int offset) {
        java.util.TreeSet<java.math.BigInteger> numbers = new java.util.TreeSet<>();
        for (String code : repository.findAllCodes()) {
            if (code != null && code.matches("D-[0-9]+")) {
                java.math.BigInteger number = new java.math.BigInteger(code.substring(2));
                if (number.signum() > 0) numbers.add(number);
            }
        }
        java.math.BigInteger next = numbers.isEmpty() ? java.math.BigInteger.ONE : numbers.last().add(java.math.BigInteger.ONE);
        if (next.toString().length() > 48) throw new IllegalArgumentException("No more destination codes are available.");
        java.util.List<String> gaps = new java.util.ArrayList<>();
        long count = 0;
        java.math.BigInteger previous = null;
        long skip = Math.max(0, offset);
        for (java.math.BigInteger number : numbers) {
            if (previous != null) {
                java.math.BigInteger start = previous.add(java.math.BigInteger.ONE);
                java.math.BigInteger length = number.subtract(start);
                long size = length.min(java.math.BigInteger.valueOf(Long.MAX_VALUE)).longValue();
                count = size > Long.MAX_VALUE - count ? Long.MAX_VALUE : count + size;
                if (skip >= size) skip -= size;
                else {
                    start = start.add(java.math.BigInteger.valueOf(skip));
                    skip = 0;
                    while (gaps.size() < 100 && start.compareTo(number) < 0) {
                        gaps.add("D-" + start);
                        start = start.add(java.math.BigInteger.ONE);
                    }
                }
            }
            previous = number;
        }
        return new CodeOptions("D-" + next, gaps, count, Math.max(0, offset), count > (long)Math.max(0, offset) + gaps.size());
    }

    public synchronized DestinationSetting saveFromEditor(Long id, String code, boolean automatic, String name, double distance, User user) {
        if (!Double.isFinite(distance) || distance < 0) throw new IllegalArgumentException("Distance must be zero or greater.");
        DestinationSetting setting;
        if (id != null) {
            setting = findById(id);
            if (setting == null) throw new IllegalArgumentException("Destination setting not found.");
            setting.setUpdatedBy(user);
        } else {
            setting = new DestinationSetting();
            code = automatic ? codeOptions(0).nextCode() : code == null ? "" : code.trim();
            if (!code.matches("D-[1-9][0-9]*") || code.length() > 50) throw new IllegalArgumentException("Use a code such as D-5514.");
            if (name == null || name.isBlank()) throw new IllegalArgumentException("Destination is required.");
            name = name.trim();
            if (repository.findByCode(code) != null) throw new IllegalArgumentException("This code is already in use. Choose another available code.");
            if (repository.findByName(name) != null) throw new IllegalArgumentException("Destination name already exists.");
            setting.setCode(code);
            setting.setName(name);
            setting.setCreatedBy(user);
        }
        setting.setDistance(distance);
        return repository.saveAndFlush(setting);
    }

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
