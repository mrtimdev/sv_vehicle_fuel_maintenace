package sv.timdev.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.servlet.mvc.support.RedirectAttributesModelMap;
import sv.timdev.dto.TruckRequestDTO;
import sv.timdev.entity.*;
import sv.timdev.service.*;

class TruckModelFormControllerTest {
    private final TruckService trucks=mock(TruckService.class);
    private final TruckModelService models=mock(TruckModelService.class);
    private final TruckWebController controller=new TruckWebController(trucks,models,mock(TruckDistanceService.class));
    @Test void savesBlankOptionalFieldsAndSelectedModelAndYear() {
        var dto=new TruckRequestDTO();dto.setLicensePlate("TEST-1");dto.setGroup("Group");
        var model=new ExtendedModelMap();var flash=new RedirectAttributesModelMap();
        assertEquals("redirect:/admin/trucks",controller.createOrUpdateTruck(null,dto,new BeanPropertyBindingResult(dto,"truck"),model,flash));
        var captor=org.mockito.ArgumentCaptor.forClass(Truck.class);verify(trucks).save(captor.capture());
        assertNull(captor.getValue().getModel());assertNull(captor.getValue().getYear());
        var option=new TruckModel();option.setId(5L);option.setName("HYUNDAI");when(models.resolve(5L)).thenReturn(option);
        dto.setModelId(5L);dto.setYear(2000);clearInvocations(trucks);
        controller.createOrUpdateTruck(null,dto,new BeanPropertyBindingResult(dto,"truck"),model,flash);verify(trucks).save(captor.capture());
        assertSame(option,captor.getValue().getModel());assertEquals(2000,captor.getValue().getYear());
    }
    @Test void editingLoadsSelectionsAndUnknownModelRendersErrorWithoutSaving() {
        var truck=new Truck();truck.setId(2L);truck.setLicensePlate("TEST-2");var option=new TruckModel();option.setId(5L);truck.setModel(option);truck.setYear(1999);when(trucks.findById(2L)).thenReturn(Optional.of(truck));
        var view=new ExtendedModelMap();controller.editForm(2L,view);var dto=(TruckRequestDTO)view.get("truck");assertEquals(5L,dto.getModelId());assertEquals(1999,dto.getYear());
        dto.setModelId(999L);when(models.resolve(999L)).thenThrow(new IllegalArgumentException("Selected model does not exist."));
        assertEquals("trucks/form",controller.createOrUpdateTruck(2L,dto,new BeanPropertyBindingResult(dto,"truck"),view,new RedirectAttributesModelMap()));
        assertTrue(view.get("error").toString().contains("Selected model"));verify(trucks,never()).save(any());assertEquals(2L,dto.getId());
    }
}
