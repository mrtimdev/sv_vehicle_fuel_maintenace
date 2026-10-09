package sv.timdev.entity;


import org.hibernate.envers.Audited;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import sv.timdev.enums.TruckSize;
import sv.timdev.listener.AuditListener;


@Entity
@Table(name = "trucks", uniqueConstraints = {
    @UniqueConstraint(columnNames = "license_plate")
})
@Audited
@EntityListeners(AuditListener.class)
public class Truck {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "license_plate", nullable = false, unique = true)
    private String licensePlate;

    @Column(name = "truck_group", nullable = true)
    private String group;

    
    @Enumerated(EnumType.STRING)
    @Column(nullable = true)
    private TruckSize size = null;


    @Column(name = "size_of_truck", length=50)
    private String sizeOfTruck; // 3T, 5T, 10T, etc.


    @jakarta.persistence.ManyToOne
    @jakarta.persistence.JoinColumn(name="model_id",foreignKey=@jakarta.persistence.ForeignKey(name="fk_trucks_model"))
    @org.hibernate.envers.Audited(targetAuditMode=org.hibernate.envers.RelationTargetAuditMode.NOT_AUDITED)
    private TruckModel model;

    @Column(name="vehicle_year")
    private Integer year;

    public TruckModel getModel() { return model; }
    public void setModel(TruckModel model) { this.model=model; }
    public Integer getYear() { return year; }
    public void setYear(Integer year) { this.year=year; }

    public Long getId() {
        return id;
    }


    public void setId(Long id) {
        this.id = id;
    }


    public String getLicensePlate() {
        return licensePlate;
    }


    public void setLicensePlate(String licensePlate) {
        this.licensePlate = licensePlate;
    }


    public String getGroup() {
        return group;
    }


    public void setGroup(String group) {
        this.group = group;
    }


    public TruckSize getSize() {
        return size;
    }


    public void setSize(TruckSize size) {
        this.size = size;
    }


    public String getSizeOfTruck() {
        return sizeOfTruck;
    }


    public void setSizeOfTruck(String sizeOfTruck) {
        this.sizeOfTruck = sizeOfTruck;
    }

    
}