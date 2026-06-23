package timdev.timdev.dto;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class DestinationSettingImportResult {

    private int importedCount;
    private final List<String> errors = new ArrayList<>();

    public int getImportedCount() {
        return importedCount;
    }

    public void incrementImportedCount() {
        importedCount++;
    }

    public List<String> getErrors() {
        return Collections.unmodifiableList(errors);
    }

    public void addError(String error) {
        errors.add(error);
    }
}
