package sv.timdev.entity;

import java.time.LocalDateTime;

import jakarta.persistence.*;
import org.hibernate.envers.Audited;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@Entity
@Audited
@EntityListeners(AuditingEntityListener.class)
@Table(name = "small_truck_invoices_verify")
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class SmallTruckInvoicesVerify {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "invoice_id", nullable = false, unique = true)
    @JsonBackReference
    private SmallTruckInvoice invoice;

    // null = not yet actioned, true = គ្រប់ (sufficient), false = មិនគ្រប់ (insufficient)

    @Column(name = "khb_verified")
    private Boolean khbVerified;

    @Column(name = "khb_reason", columnDefinition = "TEXT")
    private String khbReason;

    @Column(name = "coke_verified")
    private Boolean cokeVerified;

    @Column(name = "coke_reason", columnDefinition = "TEXT")
    private String cokeReason;

    @Column(name = "fsmcg_verified")
    private Boolean fsmcgVerified;

    @Column(name = "fsmcg_reason", columnDefinition = "TEXT")
    private String fsmcgReason;

    @Column(name = "other_verified")
    private Boolean otherVerified;

    @Column(name = "other_reason", columnDefinition = "TEXT")
    private String otherReason;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "verified_by")
    private User verifiedBy;

    @Column(name = "verified_at")
    private LocalDateTime verifiedAt;

    @CreatedDate
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @LastModifiedDate
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @Transient
    public boolean isAllActioned() {
        return invoice != null && getActionedCount() == invoice.getRequiredVerificationCount();
    }

    @Transient
    public int getActionedCount() {
        if (invoice == null) return 0;
        return (int) invoice.getRequiredFields().stream()
                .filter(field -> "other".equals(field) && invoice.isCustomReasonRequired()
                        ? hasReason(otherReason)
                        : Boolean.TRUE.equals(getFieldVerified(field))
                            || (Boolean.FALSE.equals(getFieldVerified(field)) && hasReason(getFieldReason(field))))
                .count();
    }

    private boolean hasReason(String reason) {
        return reason != null && !reason.isBlank();
    }

    @Transient
    public boolean isAllVerified() {
        return invoice != null && !invoice.isCustomReasonRequired() && !invoice.getPositiveFields().isEmpty()
                && getVerifiedCount() == invoice.getPositiveFields().size();
    }

    @Transient
    public int getVerifiedCount() {
        if (invoice == null) return 0;
        return (int) invoice.getPositiveFields().stream().filter(this::isFieldVerified).count();
    }

    public Boolean getFieldVerified(String fieldName) {
        return switch (fieldName) {
            case "khb" -> khbVerified;
            case "coke" -> cokeVerified;
            case "fsmcg" -> fsmcgVerified;
            case "other" -> otherVerified;
            default -> null;
        };
    }

    public boolean isFieldVerified(String fieldName) {
        return Boolean.TRUE.equals(getFieldVerified(fieldName));
    }

    public boolean isFieldRejected(String fieldName) {
        return Boolean.FALSE.equals(getFieldVerified(fieldName));
    }

    public void setFieldVerified(String fieldName, Boolean verified, String reason) {
        switch (fieldName) {
            case "khb" -> { khbVerified = verified; khbReason = reason; }
            case "coke" -> { cokeVerified = verified; cokeReason = reason; }
            case "fsmcg" -> { fsmcgVerified = verified; fsmcgReason = reason; }
            case "other" -> { otherVerified = verified; otherReason = reason; }
        }
    }

    public String getFieldReason(String fieldName) {
        return switch (fieldName) {
            case "khb" -> khbReason;
            case "coke" -> cokeReason;
            case "fsmcg" -> fsmcgReason;
            case "other" -> otherReason;
            default -> null;
        };
    }

    // Getters and Setters

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public SmallTruckInvoice getInvoice() { return invoice; }
    public void setInvoice(SmallTruckInvoice invoice) { this.invoice = invoice; }

    public Boolean getKhbVerified() { return khbVerified; }
    public void setKhbVerified(Boolean khbVerified) { this.khbVerified = khbVerified; }
    public String getKhbReason() { return khbReason; }
    public void setKhbReason(String khbReason) { this.khbReason = khbReason; }

    public Boolean getCokeVerified() { return cokeVerified; }
    public void setCokeVerified(Boolean v) { this.cokeVerified = v; }
    public String getCokeReason() { return cokeReason; }
    public void setCokeReason(String v) { this.cokeReason = v; }

    public Boolean getFsmcgVerified() { return fsmcgVerified; }
    public void setFsmcgVerified(Boolean v) { this.fsmcgVerified = v; }
    public String getFsmcgReason() { return fsmcgReason; }
    public void setFsmcgReason(String v) { this.fsmcgReason = v; }

    public Boolean getOtherVerified() { return otherVerified; }
    public void setOtherVerified(Boolean v) { this.otherVerified = v; }
    public String getOtherReason() { return otherReason; }
    public void setOtherReason(String v) { this.otherReason = v; }

    public User getVerifiedBy() { return verifiedBy; }
    public void setVerifiedBy(User verifiedBy) { this.verifiedBy = verifiedBy; }

    public LocalDateTime getVerifiedAt() { return verifiedAt; }
    public void setVerifiedAt(LocalDateTime verifiedAt) { this.verifiedAt = verifiedAt; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
