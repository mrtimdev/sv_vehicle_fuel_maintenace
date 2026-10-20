package sv.timdev.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import sv.timdev.entity.DestinationSetting;
import sv.timdev.repository.DestinationSettingRepository;

class DestinationSettingCodeTest {
    final DestinationSettingRepository repository = mock(DestinationSettingRepository.class);
    final DestinationSettingService service = new DestinationSettingService(repository);
    @Test void nextCodeUsesNumericMaximumAndShowsOnlyMissingNumbersWithinExistingRange() {
        when(repository.findAllCodes()).thenReturn(Arrays.asList("D-5510", "D-5512", "D-5513", "D-99", "OTHER", "D-bad", null));
        var options = service.codeOptions(0);
        assertEquals("D-5514", options.nextCode());
        assertEquals("D-100", options.availableCodes().get(0));
        assertTrue(options.more());
        var last = service.codeOptions(5410);
        assertEquals(List.of("D-5511"), last.availableCodes());
        assertFalse(last.more());
    }
    @Test void exactRequestedExampleAndEmptySequence() {
        when(repository.findAllCodes()).thenReturn(List.of("D-5510", "D-5512"));
        assertEquals("D-5513", service.codeOptions(0).nextCode());
        assertEquals(List.of("D-5511"), service.codeOptions(0).availableCodes());
        when(repository.findAllCodes()).thenReturn(List.of());
        assertEquals("D-1", service.codeOptions(0).nextCode());
        assertEquals(0, service.codeOptions(0).missingCount());
    }
    @Test void automaticCreateRechecksCodeAtSaveAndSupportsExplicitGapReuse() {
        when(repository.findAllCodes()).thenReturn(List.of("D-5510", "D-5512"));
        when(repository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        var auto = service.saveFromEditor(null, "D-1", true, "New route", 20, null);
        assertEquals("D-5513", auto.getCode());
        var gap = service.saveFromEditor(null, "D-5511", false, "Gap route", 30, null);
        assertEquals("D-5511", gap.getCode());
    }
    @Test void rejectsDuplicateCodeInvalidDistanceAndInvalidCode() {
        when(repository.findByCode("D-5511")).thenReturn(new DestinationSetting());
        assertThrows(IllegalArgumentException.class, () -> service.saveFromEditor(null,"D-5511",false,"Route",10,null));
        assertThrows(IllegalArgumentException.class, () -> service.saveFromEditor(null,"D-1",false,"Route",Double.NaN,null));
        assertThrows(IllegalArgumentException.class, () -> service.saveFromEditor(null,"X-1",false,"Route",10,null));
        verify(repository, never()).saveAndFlush(any());
    }
    @Test void editChangesDistanceOnly() {
        var existing = new DestinationSetting(); existing.setCode("D-5511"); existing.setName("Original");
        when(repository.findById(1L)).thenReturn(Optional.of(existing));
        when(repository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));
        var result = service.saveFromEditor(1L,"D-2",true,"Changed",100,null);
        assertEquals("D-5511", result.getCode()); assertEquals("Original", result.getName()); assertEquals(100, result.getDistance());
        verify(repository, never()).findAllCodes();
    }
}
