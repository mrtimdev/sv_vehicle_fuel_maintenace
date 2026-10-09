package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import sv.timdev.entity.TruckModel;
import sv.timdev.repository.TruckModelRepository;

class TruckModelServiceTest {
    private final TruckModelRepository repository=mock(TruckModelRepository.class);
    private final TruckModelService service=new TruckModelService(repository);
    @Test void optionalSelectionAllowsNullAndRejectsUnknownIds() {
        assertNull(service.resolve(null));
        assertThrows(IllegalArgumentException.class,()->service.resolve(999L));
    }
    @Test void validatesNameAndRejectsDuplicatesIgnoringCase() {
        assertThrows(IllegalArgumentException.class,()->service.save(null," "));
        assertThrows(IllegalArgumentException.class,()->service.save(null,"x".repeat(101)));
        var existing=new TruckModel();existing.setId(1L);existing.setName("HINO");
        when(repository.findFirstByNameIgnoreCase("hino")).thenReturn(Optional.of(existing));
        assertThrows(IllegalArgumentException.class,()->service.save(null," hino "));
        verify(repository,never()).save(any());
    }
    @Test void trimsNewNamesAndEditsExistingModelWithoutChangingId() {
        when(repository.save(any())).thenAnswer(i->i.getArgument(0));
        assertEquals("HINO",service.save(null," HINO ").getName());
        var existing=new TruckModel();existing.setId(1L);existing.setName("HINO");
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.findFirstByNameIgnoreCase("HINO")).thenReturn(Optional.of(existing));
        assertSame(existing,service.save(1L,"HINO"));
        assertEquals(1L,existing.getId());
    }
}
