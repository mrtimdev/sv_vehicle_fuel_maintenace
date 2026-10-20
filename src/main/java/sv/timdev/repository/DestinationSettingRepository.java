package sv.timdev.repository;

import java.util.List;

import org.springframework.boot.actuate.autoconfigure.metrics.MetricsProperties.Distribution;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import sv.timdev.entity.DestinationSetting;

@Repository
public interface DestinationSettingRepository extends JpaRepository<DestinationSetting, Long>, JpaSpecificationExecutor<Distribution> {

    @Query("SELECT d.code FROM DestinationSetting d")
    List<String> findAllCodes();

    DestinationSetting findByCode(String code);
    DestinationSetting findByName(String name);

    @Query("SELECT s FROM DestinationSetting s WHERE LOWER(TRIM(s.code)) = LOWER(:value) OR LOWER(TRIM(s.name)) = LOWER(:value)")
    List<DestinationSetting> findByCodeOrName(@Param("value") String value);


    // Pagination + Search
    @Query("""
        SELECT d FROM DestinationSetting d
        WHERE LOWER(d.name) LIKE LOWER(CONCAT('%', :search, '%'))
           OR LOWER(d.code) LIKE LOWER(CONCAT('%', :search, '%'))
    """)
    Page<DestinationSetting> searchWithPage(String search, Pageable pageable);

    // Show all + Sort
    @Query("""
        SELECT d FROM DestinationSetting d
        WHERE LOWER(d.name) LIKE LOWER(CONCAT('%', :search, '%'))
           OR LOWER(d.code) LIKE LOWER(CONCAT('%', :search, '%'))
    """)
    List<DestinationSetting> searchAll(String search, Sort sort);


    @Query("""
        SELECT d FROM DestinationSetting d
        
        WHERE (
                LOWER(d.code) LIKE LOWER(CONCAT('%', :q, '%'))
                OR LOWER(d.name) LIKE LOWER(CONCAT('%', :q, '%'))
                OR CAST(d.distance AS string) LIKE CONCAT('%', :q, '%')
        )
        
        ORDER BY d.code DESC
        """)
        List<DestinationSetting> searchSettingsByCodeAndName(
                @Param("q") String q
        );
    
}
