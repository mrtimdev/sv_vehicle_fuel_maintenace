package sv.timdev.dto;

import java.util.ArrayList;
import java.util.List;

import sv.timdev.entity.Destination;

public class ExcelImportResult {
    private List<Destination> destinations = new ArrayList<>();
    private List<String> errorMessages = new ArrayList<>();

    public List<Destination> getDestinations() {
        return destinations;
    }

    public List<String> getErrorMessages() {
        return errorMessages;
    }

    public void addError(String msg) {
        errorMessages.add(msg);
    }
}
