package sv.timdev.converter;

import org.junit.jupiter.api.Test;
import sv.timdev.enums.TelegramNotificationType;
import static org.junit.jupiter.api.Assertions.*;

class TelegramNotificationTypeConverterTest {
    private final TelegramNotificationTypeConverter converter = new TelegramNotificationTypeConverter();

    @Test void legacySettingsLoadAsMaintenanceAndSaveWithCurrentName() {
        var type = converter.convertToEntityAttribute("FATS_CHANGE");
        assertEquals(TelegramNotificationType.TRUCK_MAINTENANCE, type);
        assertEquals("TRUCK_MAINTENANCE", converter.convertToDatabaseColumn(type));
    }

    @Test void currentTypesRoundTripAndNullDefaultsToGeneral() {
        for (var type : TelegramNotificationType.values())
            assertEquals(type, converter.convertToEntityAttribute(converter.convertToDatabaseColumn(type)));
        assertEquals(TelegramNotificationType.GENERAL, converter.convertToEntityAttribute(null));
        assertEquals("GENERAL", converter.convertToDatabaseColumn(null));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings={"", " ", "\t\n", "\u2003"})
    void blankDatabaseValuesDefaultToGeneral(String value) {
        assertEquals(TelegramNotificationType.GENERAL, converter.convertToEntityAttribute(value));
    }
    @Test void paddedAndLowercaseValuesAreNormalized() {
        assertEquals(TelegramNotificationType.GENERAL,converter.convertToEntityAttribute(" general "));
        assertEquals(TelegramNotificationType.TRUCK_MAINTENANCE,converter.convertToEntityAttribute(" truck_maintenance "));
        assertEquals(TelegramNotificationType.TRUCK_MAINTENANCE,converter.convertToEntityAttribute(" fats_change "));
    }

    @Test void unknownTypesRemainVisibleAsErrors() {
        assertThrows(IllegalArgumentException.class, () -> converter.convertToEntityAttribute("UNKNOWN"));
    }
}
