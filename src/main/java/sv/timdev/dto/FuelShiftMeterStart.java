package sv.timdev.dto;
import java.math.BigDecimal;
public record FuelShiftMeterStart(int cabinetNo,int meterNo,BigDecimal reading,String previousShiftNo) {}
