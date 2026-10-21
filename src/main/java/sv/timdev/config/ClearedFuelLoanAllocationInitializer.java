package sv.timdev.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import sv.timdev.service.FuelLoanService;

/** Repair legacy allocations once; subsequent startups find no cleared usages. */
@Component
public class ClearedFuelLoanAllocationInitializer implements ApplicationRunner {
    private final FuelLoanService loans;

    public ClearedFuelLoanAllocationInitializer(FuelLoanService loans) { this.loans = loans; }

    @Override
    public void run(ApplicationArguments arguments) {
        for (Long truckId : loans.trucksWithClearedLoanAllocations()) {
            loans.calculateForTruck(truckId, "system-cleared-loan-reconciliation");
        }
    }
}
