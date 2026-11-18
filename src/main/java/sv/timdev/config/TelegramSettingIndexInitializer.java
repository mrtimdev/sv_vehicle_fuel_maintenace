package sv.timdev.config;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class TelegramSettingIndexInitializer implements ApplicationRunner {
    private final JdbcTemplate jdbc;

    @Override
    public void run(ApplicationArguments args) {
        try {
            List<String> indexes = jdbc.queryForList(
                    "SELECT DISTINCT INDEX_NAME FROM information_schema.STATISTICS "
                            + "WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'telegram_settings' "
                            + "AND COLUMN_NAME = 'bot_token' AND NON_UNIQUE = 0 AND INDEX_NAME <> 'PRIMARY'",
                    String.class);
            for (String indexName : indexes) {
                if (indexName != null && indexName.matches("[A-Za-z0-9_]+")) {
                    jdbc.execute("ALTER TABLE telegram_settings DROP INDEX `" + indexName + "`");
                }
            }
        } catch (Exception ex) {
            LoggerFactory.getLogger(getClass()).debug("Skipping bot_token unique index drop: {}", ex.getMessage());
        }
    }
}
