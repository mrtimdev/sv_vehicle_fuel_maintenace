package sv.timdev.config;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import lombok.RequiredArgsConstructor;
import sv.timdev.service.PermissionService;

@Component
@RequiredArgsConstructor
public class MenuPermissionInitializer implements ApplicationRunner {
    private final PermissionService permissionService;

    @Override
    public void run(ApplicationArguments args) { permissionService.ensureMenuPermissions(); }
}
