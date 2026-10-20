package sv.timdev.service;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.transaction.*;
import org.springframework.transaction.annotation.*;
import sv.timdev.entity.*;
import sv.timdev.repository.*;
class TruckBulkDeleteTransactionTest {
    @Configuration @EnableTransactionManagement @Import(TruckIndexOperations.class) static class Config {
        @Bean javax.sql.DataSource dataSource(){return new DriverManagerDataSource("jdbc:h2:mem:truck-bulk-delete;DB_CLOSE_DELAY=-1","sa","");}
        @Bean PlatformTransactionManager transactionManager(){return new DataSourceTransactionManager(dataSource());}
    }
    AnnotationConfigApplicationContext context;JdbcTemplate jdbc;CompanyTruckService big;CompanySmallTruckService small;
    @BeforeEach void setup(){
        context=new AnnotationConfigApplicationContext();big=mock(CompanyTruckService.class);small=mock(CompanySmallTruckService.class);var bigRepo=mock(CompanyTruckRepository.class);var smallRepo=mock(CompanySmallTruckRepository.class);
        context.getBeanFactory().registerSingleton("big",big);context.getBeanFactory().registerSingleton("small",small);context.getBeanFactory().registerSingleton("bigRepo",bigRepo);context.getBeanFactory().registerSingleton("smallRepo",smallRepo);context.register(Config.class);context.refresh();
        jdbc=new JdbcTemplate(context.getBean(javax.sql.DataSource.class));jdbc.execute("drop table if exists records");jdbc.execute("create table records(id bigint primary key)");jdbc.update("insert into records values(1),(2)");
        for(long id:List.of(1L,2L)){var b=new CompanyTruck();b.setId(id);when(bigRepo.lockForGarageArrival(id)).thenReturn(Optional.of(b));var s=new CompanySmallTruck();s.setId(id);when(smallRepo.lockForGarageArrival(id)).thenReturn(Optional.of(s));}
        org.mockito.stubbing.Answer<Void> deletion=i->{Long id=i.getArgument(0);if(id==2)throw new IllegalStateException("Linked loan blocks deletion");jdbc.update("delete from records where id=?",id);return null;};
        doAnswer(deletion).when(big).deleteById(any());doAnswer(deletion).when(small).deleteById(any());
    }
    @AfterEach void close(){context.close();}
    @ParameterizedTest @ValueSource(booleans={false,true}) void failureInAnySelectedRecordRollsBackEarlierDeletes(boolean isSmall){
        var operations=context.getBean(TruckIndexOperations.class);
        assertThrows(IllegalStateException.class,()->{if(isSmall)operations.deleteSmall(List.of(1L,2L));else operations.deleteBig(List.of(1L,2L));});
        assertEquals(2,jdbc.queryForObject("select count(*) from records",Integer.class));
    }
}
