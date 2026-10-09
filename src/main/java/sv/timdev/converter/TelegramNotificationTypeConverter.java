package sv.timdev.converter;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;
import sv.timdev.enums.TelegramNotificationType;

/** Reads the original module name while writing only the current name. */
@Converter
public class TelegramNotificationTypeConverter implements AttributeConverter<TelegramNotificationType, String> {
    @Override
    public String convertToDatabaseColumn(TelegramNotificationType type) {
        return (type == null ? TelegramNotificationType.GENERAL : type).name();
    }

    @Override
    public TelegramNotificationType convertToEntityAttribute(String value) {
        if (value == null || value.isBlank()) return TelegramNotificationType.GENERAL;
        value = value.strip().toUpperCase(java.util.Locale.ROOT);
        if ("FATS_CHANGE".equals(value)) return TelegramNotificationType.TRUCK_MAINTENANCE;
        return TelegramNotificationType.valueOf(value);
    }
}
