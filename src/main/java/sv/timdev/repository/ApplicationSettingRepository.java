package sv.timdev.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import sv.timdev.entity.ApplicationSetting;

public interface ApplicationSettingRepository extends JpaRepository<ApplicationSetting, Long> {
    Optional<ApplicationSetting> findFirstByOrderByIdAsc();
}
