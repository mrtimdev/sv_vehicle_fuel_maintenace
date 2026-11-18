package sv.timdev.dto;

import java.util.List;
import org.springframework.data.domain.Page;

public record TruckMonitoringPageResponse<T>(
        boolean success,
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean first,
        boolean last,
        boolean empty,
        int numberOfElements,
        String sortBy,
        String direction
) {
    public static <T> TruckMonitoringPageResponse<T> fromPage(Page<T> page, String sortBy, String direction) {
        return new TruckMonitoringPageResponse<>(
                true,
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages(),
                page.isFirst(),
                page.isLast(),
                page.isEmpty(),
                page.getNumberOfElements(),
                sortBy,
                direction
        );
    }
}
