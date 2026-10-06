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
@Table(name = "destination_invoices_verify")
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class DestinationInvoiceVerify {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "invoice_id", nullable = false, unique = true)
    @JsonBackReference
    private DestinationInvoice invoice;

    // null = not yet actioned, true = គ្រប់ (sufficient), false = មិនគ្រប់ (insufficient)

    @Column(name = "khb_verified")
    private Boolean khbVerified;

    @Column(name = "khb_reason", columnDefinition = "TEXT")
    private String khbReason;

    @Column(name = "general_cargo_verified")
    private Boolean generalCargoVerified;

    @Column(name = "general_cargo_reason", columnDefinition = "TEXT")
    private String generalCargoReason;

    @Column(name = "bl_so_no_verified")
    private Boolean blSoNoVerified;

    @Column(name = "bl_so_no_reason", columnDefinition = "TEXT")
    private String blSoNoReason;

    @Column(name = "eir_out_verified")
    private Boolean eirOutVerified;

    @Column(name = "eir_out_reason", columnDefinition = "TEXT")
    private String eirOutReason;

    @Column(name = "eir_in_verified")
    private Boolean eirInVerified;

    @Column(name = "eir_in_reason", columnDefinition = "TEXT")
    private String eirInReason;

    @Column(name = "delivery_note_verified")
    private Boolean deliveryNoteVerified;

    @Column(name = "delivery_note_reason", columnDefinition = "TEXT")
    private String deliveryNoteReason;

    @Column(name = "receipt_verified")
    private Boolean receiptVerified;

    @Column(name = "receipt_reason", columnDefinition = "TEXT")
    private String receiptReason;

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
            case "generalCargo" -> generalCargoVerified;
            case "blSoNo" -> blSoNoVerified;
            case "eirOut" -> eirOutVerified;
            case "eirIn" -> eirInVerified;
            case "deliveryNote" -> deliveryNoteVerified;
            case "receipt" -> receiptVerified;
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
            case "generalCargo" -> { generalCargoVerified = verified; generalCargoReason = reason; }
            case "blSoNo" -> { blSoNoVerified = verified; blSoNoReason = reason; }
            case "eirOut" -> { eirOutVerified = verified; eirOutReason = reason; }
            case "eirIn" -> { eirInVerified = verified; eirInReason = reason; }
            case "deliveryNote" -> { deliveryNoteVerified = verified; deliveryNoteReason = reason; }
            case "receipt" -> { receiptVerified = verified; receiptReason = reason; }
            case "other" -> { otherVerified = verified; otherReason = reason; }
        }
    }

    public String getFieldReason(String fieldName) {
        return switch (fieldName) {
            case "khb" -> khbReason;
            case "generalCargo" -> generalCargoReason;
            case "blSoNo" -> blSoNoReason;
            case "eirOut" -> eirOutReason;
            case "eirIn" -> eirInReason;
            case "deliveryNote" -> deliveryNoteReason;
            case "receipt" -> receiptReason;
            case "other" -> otherReason;
            default -> null;
        };
    }

    // Getters and Setters

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public DestinationInvoice getInvoice() { return invoice; }
    public void setInvoice(DestinationInvoice invoice) { this.invoice = invoice; }

    public Boolean getKhbVerified() { return khbVerified; }
    public void setKhbVerified(Boolean khbVerified) { this.khbVerified = khbVerified; }
    public String getKhbReason() { return khbReason; }
    public void setKhbReason(String khbReason) { this.khbReason = khbReason; }

    public Boolean getGeneralCargoVerified() { return generalCargoVerified; }
    public void setGeneralCargoVerified(Boolean v) { this.generalCargoVerified = v; }
    public String getGeneralCargoReason() { return generalCargoReason; }
    public void setGeneralCargoReason(String v) { this.generalCargoReason = v; }

    public Boolean getBlSoNoVerified() { return blSoNoVerified; }
    public void setBlSoNoVerified(Boolean v) { this.blSoNoVerified = v; }
    public String getBlSoNoReason() { return blSoNoReason; }
    public void setBlSoNoReason(String v) { this.blSoNoReason = v; }

    public Boolean getEirOutVerified() { return eirOutVerified; }
    public void setEirOutVerified(Boolean v) { this.eirOutVerified = v; }
    public String getEirOutReason() { return eirOutReason; }
    public void setEirOutReason(String v) { this.eirOutReason = v; }

    public Boolean getEirInVerified() { return eirInVerified; }
    public void setEirInVerified(Boolean v) { this.eirInVerified = v; }
    public String getEirInReason() { return eirInReason; }
    public void setEirInReason(String v) { this.eirInReason = v; }

    public Boolean getDeliveryNoteVerified() { return deliveryNoteVerified; }
    public void setDeliveryNoteVerified(Boolean v) { this.deliveryNoteVerified = v; }
    public String getDeliveryNoteReason() { return deliveryNoteReason; }
    public void setDeliveryNoteReason(String v) { this.deliveryNoteReason = v; }

    public Boolean getReceiptVerified() { return receiptVerified; }
    public void setReceiptVerified(Boolean v) { this.receiptVerified = v; }
    public String getReceiptReason() { return receiptReason; }
    public void setReceiptReason(String v) { this.receiptReason = v; }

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
