package sv.timdev.entity;

import java.util.List;

import jakarta.persistence.*;
import org.hibernate.envers.Audited;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@Entity
@Audited
@EntityListeners(AuditingEntityListener.class)
@Table(name = "destination_invoices")
@JsonIgnoreProperties({"hibernateLazyInitializer", "handler"})
public class DestinationInvoice extends AuditableUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "destination_id", nullable = false, unique = true)
    @JsonBackReference
    private Destination destination;

    @Column(name = "khb")
    private Integer khb;

    @Column(name = "general_cargo")
    private Integer generalCargo;

    @Column(name = "bl_so_no")
    private Integer blSoNo;

    @Column(name = "eir_out")
    private Integer eirOut;

    @Column(name = "eir_in")
    private Integer eirIn;

    @Column(name = "delivery_note")
    private Integer deliveryNote;

    @Column(name = "receipt")
    private Integer receipt;

    @Column(name = "other_ticket")
    private Integer other;

    @Column(name = "total")
    private Integer total;

    @OneToOne(mappedBy = "invoice", cascade = CascadeType.ALL, fetch = FetchType.EAGER)
    private DestinationInvoiceVerify verify;

    @Transient
    public List<String> getPositiveFields() {
        return List.of("khb", "generalCargo", "blSoNo", "eirOut", "eirIn", "deliveryNote", "receipt", "other")
                .stream().filter(field -> getFieldQuantity(field) > 0).toList();
    }

    @Transient
    public int getRequiredVerificationCount() {
        return getRequiredFields().size();
    }

    @Transient
    public boolean isCustomReasonRequired() { return getFieldQuantity("other") <= 0; }

    @Transient
    public List<String> getRequiredFields() {
        var fields = new java.util.ArrayList<>(getPositiveFields());
        if (isCustomReasonRequired()) fields.add("other");
        return fields;
    }

    public int getFieldQuantity(String field) {
        Integer quantity = switch (field) {
            case "khb" -> khb;
            case "generalCargo" -> generalCargo;
            case "blSoNo" -> blSoNo;
            case "eirOut" -> eirOut;
            case "eirIn" -> eirIn;
            case "deliveryNote" -> deliveryNote;
            case "receipt" -> receipt;
            case "other" -> other;
            default -> null;
        };
        return quantity == null ? 0 : quantity;
    }

    public int calculateTotal() {
        int sum = 0;
        if (khb != null) sum += khb;
        if (generalCargo != null) sum += generalCargo;
        if (blSoNo != null) sum += blSoNo;
        if (eirOut != null) sum += eirOut;
        if (eirIn != null) sum += eirIn;
        if (deliveryNote != null) sum += deliveryNote;
        if (receipt != null) sum += receipt;
        if (other != null) sum += other;
        return sum;
    }

    @PrePersist
    @PreUpdate
    public void syncTotal() {
        if (total == null || total == 0) {
            int calculated = calculateTotal();
            if (calculated > 0) {
                total = calculated;
            }
        }
    }

    // Getters and Setters

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Destination getDestination() { return destination; }
    public void setDestination(Destination destination) { this.destination = destination; }

    public Integer getKhb() { return khb; }
    public void setKhb(Integer khb) { this.khb = khb; }

    public Integer getGeneralCargo() { return generalCargo; }
    public void setGeneralCargo(Integer generalCargo) { this.generalCargo = generalCargo; }

    public Integer getBlSoNo() { return blSoNo; }
    public void setBlSoNo(Integer blSoNo) { this.blSoNo = blSoNo; }

    public Integer getEirOut() { return eirOut; }
    public void setEirOut(Integer eirOut) { this.eirOut = eirOut; }

    public Integer getEirIn() { return eirIn; }
    public void setEirIn(Integer eirIn) { this.eirIn = eirIn; }

    public Integer getDeliveryNote() { return deliveryNote; }
    public void setDeliveryNote(Integer deliveryNote) { this.deliveryNote = deliveryNote; }

    public Integer getReceipt() { return receipt; }
    public void setReceipt(Integer receipt) { this.receipt = receipt; }

    public Integer getOther() { return other; }
    public void setOther(Integer other) { this.other = other; }

    public Integer getTotal() { return total; }
    public void setTotal(Integer total) { this.total = total; }

    public DestinationInvoiceVerify getVerify() { return verify; }
    public void setVerify(DestinationInvoiceVerify verify) { this.verify = verify; }
}
