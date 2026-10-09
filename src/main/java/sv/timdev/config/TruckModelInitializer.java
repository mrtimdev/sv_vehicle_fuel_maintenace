package sv.timdev.config;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.ApplicationArguments;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import sv.timdev.repository.TruckModelRepository;
import sv.timdev.entity.TruckModel;

@Component @RequiredArgsConstructor
public class TruckModelInitializer implements ApplicationRunner {
    private final TruckModelRepository repository;
    @Override @Transactional public void run(ApplicationArguments args) {
        for(String name:java.util.List.of("MISUBISHI FUSO","HYUNDAI","HINO","HINO-PROFIA")) {
            if(repository.findFirstByNameIgnoreCase(name).isEmpty()) {
                var model=new TruckModel();model.setName(name);repository.save(model);
            }
        }
    }
}
