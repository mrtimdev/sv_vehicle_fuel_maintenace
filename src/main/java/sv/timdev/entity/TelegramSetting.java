package sv.timdev.entity;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;


@Entity
@Table(name = "telegram_settings", uniqueConstraints = @jakarta.persistence.UniqueConstraint(
        name = "uq_telegram_type_chat", columnNames = {"notification_type", "chat_id"}))
public class TelegramSetting {
    

    @jakarta.persistence.Convert(converter = sv.timdev.converter.TelegramNotificationTypeConverter.class)
    @Column(name="notification_type", nullable=false, length=30)
    private sv.timdev.enums.TelegramNotificationType notificationType = sv.timdev.enums.TelegramNotificationType.GENERAL;

    public sv.timdev.enums.TelegramNotificationType getNotificationType() { return notificationType; }
    public void setNotificationType(sv.timdev.enums.TelegramNotificationType type) { notificationType = type == null ? sv.timdev.enums.TelegramNotificationType.GENERAL : type; }

    @lombok.Getter @lombok.Setter
    @Column(nullable = false)
    @org.hibernate.annotations.ColumnDefault("false")
    private boolean distanceReminderEnabled;

    @lombok.Getter @lombok.Setter
    @Column(length = 2500)
    private String distanceReminderKm;

    @lombok.Getter @lombok.Setter
    @Column(length = 2500)
    private String distanceReminderEn;

    public enum Language { KM, EN }

    @lombok.Getter @lombok.Setter
    @jakarta.persistence.Enumerated(jakarta.persistence.EnumType.STRING)
    private Language messageLanguage = Language.KM;

    @lombok.Getter @lombok.Setter
    @Column(length = 2500)
    private String messageTemplateKm;

    @lombok.Getter @lombok.Setter
    @Column(length = 2500)
    private String messageTemplateEn;

    @lombok.Getter @lombok.Setter @Column(columnDefinition = "TEXT")
    private String destinationTemplateKm;
    @lombok.Getter @lombok.Setter @Column(columnDefinition = "TEXT")
    private String destinationTemplateEn;
    @lombok.Getter @lombok.Setter @Column(columnDefinition = "TEXT")
    private String fuelTemplateKm;
    @lombok.Getter @lombok.Setter @Column(columnDefinition = "TEXT")
    private String fuelTemplateEn;
    @lombok.Getter @lombok.Setter @Column(columnDefinition = "TEXT")
    private String deductionTemplateKm;
    @lombok.Getter @lombok.Setter @Column(columnDefinition = "TEXT")
    private String deductionTemplateEn;


    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @Column(name = "bot_name", nullable = false, unique = true)
    private String botName;

    @Column(name = "bot_username", nullable = true)
    private String botUsername;
    
    @Column(name = "bot_token", nullable = false)
    private String botToken;
    
    @Column(name = "webhook_url")
    private String webhookUrl;
    
    @Column(name = "chat_id")
    private String chatId;
    
    @Column(name = "is_active")
    private Boolean isActive = true;

    @Column(
        name = "is_verified",
        nullable = false,
        columnDefinition = "TINYINT(1) DEFAULT 0"
    )
    private Boolean isVerified = false;


    @Column(name = "verified_at")
    private LocalDateTime verifiedAt;
    
    @Column(name = "description")
    private String description;
    
    @Column(name = "created_at")
    private LocalDateTime createdAt;
    
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
    
    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }
    
    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }
    
    // Constructors
    public TelegramSetting() {}

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getBotName() {
        return botName;
    }

    public void setBotName(String botName) {
        this.botName = botName;
    }

    public String getBotToken() {
        return botToken;
    }

    public void setBotToken(String botToken) {
        this.botToken = botToken;
    }

    public String getWebhookUrl() {
        return webhookUrl;
    }

    public void setWebhookUrl(String webhookUrl) {
        this.webhookUrl = webhookUrl;
    }

    public String getChatId() {
        return chatId;
    }

    public void setChatId(String chatId) {
        this.chatId = chatId;
    }

    public Boolean getIsActive() {
        return isActive;
    }

    public void setIsActive(Boolean isActive) {
        this.isActive = isActive;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }

    public String getBotUsername() {
        return botUsername;
    }

    public void setBotUsername(String botUsername) {
        this.botUsername = botUsername;
    }

    public Boolean getIsVerified() {
        return isVerified;
    }

    public void setIsVerified(Boolean isVerified) {
        this.isVerified = isVerified;
    }

    public LocalDateTime getVerifiedAt() {
        return verifiedAt;
    }

    public void setVerifiedAt(LocalDateTime verifiedAt) {
        this.verifiedAt = verifiedAt;
    }
}
