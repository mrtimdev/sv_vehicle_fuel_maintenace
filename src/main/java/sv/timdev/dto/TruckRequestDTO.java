package sv.timdev.dto;

import io.micrometer.common.lang.Nullable;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Null;
import sv.timdev.enums.TruckSize;

public class TruckRequestDTO {
    
    private Long id;
    private Long modelId;
    @jakarta.validation.constraints.Min(value=1,message="Year must be between 1 and 9999")
    @jakarta.validation.constraints.Max(value=9999,message="Year must be between 1 and 9999")
    private Integer year;
    public Long getModelId() { return modelId; }
    public void setModelId(Long modelId) { this.modelId=modelId; }
    public Integer getYear() { return year; }
    public void setYear(Integer year) { this.year=year; }

    @NotBlank(message = "License plate is required")
    private String licensePlate;

    @NotBlank(message = "Group is required")
    private String group;


    @Nullable
    private TruckSize size;

    @Nullable
    private String sizeOfTruck;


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
