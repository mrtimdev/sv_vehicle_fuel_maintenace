package sv.timdev.config;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.*;
import org.springframework.stereotype.Component;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import sv.timdev.entity.FuelShiftCabinetLease;
import sv.timdev.repository.*;
import sv.timdev.enums.FuelShiftStatus;
@Component @RequiredArgsConstructor
public class FuelShiftInitializer implements ApplicationRunner {
    private final FuelShiftStationRepository repository;
    private final FuelShiftCabinetLeaseRepository leases;
    private final FuelShiftRepository shifts;
    private final org.springframework.jdbc.core.JdbcTemplate jdbc;
    private final PlatformTransactionManager transactions;
    private final FuelCabinetRepository cabinets;
    @Override public void run(ApplicationArguments arguments) {
        if (!repository.existsById(1L)) {
            try { jdbc.update("INSERT INTO fuel_shift_stations (id, sequence_number, cabinet_assignments_initialized) VALUES (1, 0, false)"); }
            catch (DataIntegrityViolationException duplicateStartup) { if (!repository.existsById(1L)) throw duplicateStartup; }
        }
        new TransactionTemplate(transactions).executeWithoutResult(tx -> {
            var station=repository.lockStation().orElseThrow();
            // Keep legacy cabinet IDs and assignments intact on upgrade.
            java.util.Set<Integer> legacy=new java.util.TreeSet<>(java.util.List.of(1,2));
            legacy.addAll(jdbc.queryForList("SELECT DISTINCT cabinet_no FROM user_fuel_cabinets",Integer.class));
            legacy.addAll(jdbc.queryForList("SELECT DISTINCT cabinet_no FROM fuel_shift_meters",Integer.class));
            for(int id:legacy) if(!cabinets.existsById(id)) {
                var cabinet=new sv.timdev.entity.FuelCabinet();cabinet.setId(id);cabinet.setName("Cabinet "+id);cabinets.save(cabinet);
            }
            for(var definition:cabinets.findAllByOrderByIdAsc()) if(!leases.existsById(definition.getId())) {
                int cabinet=definition.getId();
                var lease=new FuelShiftCabinetLease();lease.setCabinetNo(cabinet);leases.save(lease);
            }
            // Preserve only assignments demonstrably saved through the admin setup screen.
            jdbc.update("UPDATE users SET fuel_shift_setup_confirmed=true WHERE fuel_shift_setup_confirmed=false AND EXISTS (SELECT 1 FROM audit_logs a WHERE a.entity_name='UserFuelShiftSetup' AND a.entity_id=users.id AND a.action='UPDATE')");
            // Do not grant cabinet access from roles/permissions or legacy defaults.
            // Administrators must explicitly save each account in Fuel Shift Setup.
            station.setCabinetAssignmentsInitialized(true);
            for(var shift:shifts.findAllByStatusAndDeletedAtIsNullOrderByIdAsc(FuelShiftStatus.OPEN)) for(var meter:shift.getMeters()) {
                var lease=leases.findById(meter.getCabinetNo()).orElseThrow();
                if(lease.getActiveShift()!=null && !lease.getActiveShift().getId().equals(shift.getId())) throw new IllegalStateException("Overlapping active cabinet shifts require review.");
                lease.setActiveShift(shift);
            }
        });
    }
}
