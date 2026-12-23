package sv.timdev.entity;

import org.hibernate.envers.Audited;
import com.fasterxml.jackson.annotation.JsonBackReference;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonManagedReference;
import org.hibernate.envers.NotAudited;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotNull;
import sv.timdev.dto.Status;

import org.springframework.data.jpa.domain.support.AuditingEntityListener;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
@Entity
@Audited
@EntityListeners(AuditingEntityListener.class)
@Table(name = "destinations")
@JsonIgnoreProperties({ "hibernateLazyInitializer", "handler" })
public class Destination extends AuditableUser {
    @jakarta.persistence.Transient
    private boolean imported;
    public void markImported() { imported = true; }
    public boolean fromImport() { return imported; }


    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @DateTimeFormat(pattern = "MMM dd, yyyy")
    private LocalDate date;

    // ==========================
    // BASIC FIELDS
    // ==========================

    @NotNull(message = "The Destination Code is required")
    @Column(name = "destination_code", nullable = false, unique = false, length = 50)
    private String code;

    @NotNull(message = "The Destination Name is required")
    @Column(name = "destination_name", nullable = false, unique = false, columnDefinition = "TEXT")
    private String name;

    @Column(name = "distance", nullable = false)
    private double distance;

    @Column(columnDefinition = "TEXT")
    private String note;

    // Truck Relationship
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "truck_id")
    @JsonBackReference
    private Truck truck;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "setting_id")
    @JsonManagedReference
    private DestinationSetting setting;

    @Enumerated(EnumType.STRING)
    private Status status = Status.PENDING;

    // ==========================
    // CARGO TICKETS (ចំនួនបុងដឹកទំនិញ) — moved to destination_invoices table
    // ==========================

    @OneToOne(mappedBy = "destination", cascade = CascadeType.ALL, fetch = FetchType.EAGER)
    @NotAudited
    @JsonManagedReference
    private DestinationInvoice invoice;

    // ==========================
    // GETTERS/SETTERS
    // ==========================

    public Long getId() {
        return id;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public double getDistance() {
        return distance;
    }

    public void setDistance(double distance) {
        this.distance = distance;
    }

    public Truck getTruck() {
        return truck;
    }

    public void setTruck(Truck truck) {
        this.truck = truck;
    }

    public void setId(Long id) {
        this.id = id;
    }

    @Transient
    public String getDistanceFormat() {
        return String.format("%,.0f km", distance);
    }

    public DestinationSetting getSetting() {
        return setting;
    }

    public void setSetting(DestinationSetting setting) {
        this.setting = setting;
    }

    public LocalDate getDate() {
        return date;
    }

    public void setDate(LocalDate date) {
        this.date = date;
    }

    public Status getStatus() {
        return status;
    }

    public void setStatus(Status status) {
        this.status = status;
    }

    public String getNote() {
        return note;
    }

    public void setNote(String note) {
        this.note = note;
    }

    // ==========================
    // INVOICE ACCESSOR
    // ==========================

    public DestinationInvoice getInvoice() {
        return invoice;
    }

    public void setInvoice(DestinationInvoice invoice) {
        this.invoice = invoice;
    }

    private DestinationInvoice ensureInvoice() {
        if (invoice == null) {
            invoice = new DestinationInvoice();
            invoice.setDestination(this);
        }
        return invoice;
    }

    // ==========================
    // DELEGATE GETTERS/SETTERS for backward compatibility
    // ==========================

    @Transient
    public Integer getKhb() { return invoice != null ? invoice.getKhb() : null; }
    public void setKhb(Integer khb) { ensureInvoice().setKhb(khb); }

    @Transient
    public Integer getGeneralCargo() { return invoice != null ? invoice.getGeneralCargo() : null; }
    public void setGeneralCargo(Integer v) { ensureInvoice().setGeneralCargo(v); }

    @Transient
    public Integer getBlSoNo() { return invoice != null ? invoice.getBlSoNo() : null; }
    public void setBlSoNo(Integer v) { ensureInvoice().setBlSoNo(v); }

    @Transient
    public Integer getEirOut() { return invoice != null ? invoice.getEirOut() : null; }
    public void setEirOut(Integer v) { ensureInvoice().setEirOut(v); }

    @Transient
    public Integer getEirIn() { return invoice != null ? invoice.getEirIn() : null; }
    public void setEirIn(Integer v) { ensureInvoice().setEirIn(v); }

    @Transient
    public Integer getDeliveryNote() { return invoice != null ? invoice.getDeliveryNote() : null; }
    public void setDeliveryNote(Integer v) { ensureInvoice().setDeliveryNote(v); }

    @Transient
    public Integer getReceipt() { return invoice != null ? invoice.getReceipt() : null; }
    public void setReceipt(Integer v) { ensureInvoice().setReceipt(v); }

    @Transient
    public Integer getOther() { return invoice != null ? invoice.getOther() : null; }
    public void setOther(Integer v) { ensureInvoice().setOther(v); }

    @Transient
    public Integer getTotal() { return invoice != null ? invoice.getTotal() : null; }
    public void setTotal(Integer v) { ensureInvoice().setTotal(v); }

    @Transient
    public int calculateTotal() {
        return invoice != null ? invoice.calculateTotal() : 0;
    }
}
