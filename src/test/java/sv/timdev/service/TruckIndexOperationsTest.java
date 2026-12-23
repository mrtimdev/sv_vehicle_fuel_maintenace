package sv.timdev.service;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.time.LocalDate;
import java.util.*;
import org.junit.jupiter.api.*;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.domain.*;
import sv.timdev.dto.Status;
import sv.timdev.entity.*;
import sv.timdev.enums.ReviseStatus;
import sv.timdev.repository.*;

class TruckIndexOperationsTest {
    final CompanyTruckService big=mock(CompanyTruckService.class);
    final CompanySmallTruckService small=mock(CompanySmallTruckService.class);
    final CompanyTruckRepository bigRepo=mock(CompanyTruckRepository.class);
    final CompanySmallTruckRepository smallRepo=mock(CompanySmallTruckRepository.class);
    final TruckIndexOperations operations=new TruckIndexOperations(big,small,bigRepo,smallRepo);
    final TruckIndexOperations.Filter filter=new TruckIndexOperations.Filter(LocalDate.of(2026,10,1),LocalDate.of(2026,10,20),"KHB","3H",Status.PENDING);
    List<CompanyTruck> bigRows=new ArrayList<>();List<CompanySmallTruck> smallRows=new ArrayList<>();
    @BeforeEach void setup(){
        for(long id=10;id>=1;id--){var b=new CompanyTruck();b.setId(id);bigRows.add(b);var s=new CompanySmallTruck();s.setId(id);smallRows.add(s);}
        when(big.findReportWithLicensePlate(eq(filter.startDate()),eq(filter.endDate()),eq("KHB"),eq("3H"),any(),eq(Status.PENDING))).thenAnswer(i->page(bigRows,i.getArgument(4)));
        when(small.findByFilterQueriesPageAndStatus(eq(filter.startDate()),eq(filter.endDate()),eq("KHB"),any(),eq(Status.PENDING))).thenAnswer(i->page(smallRows,i.getArgument(3)));
    }
    <T> Page<T> page(List<T> data,Pageable pageable){int from=(int)Math.min(data.size(),pageable.getOffset());int to=Math.min(data.size(),from+pageable.getPageSize());assertEquals(Sort.by(Sort.Direction.DESC,"id"),pageable.getSort());return new PageImpl<>(data.subList(from,to),pageable,data.size());}
    List<Long> ids(boolean isSmall,String scope,int page,String size){return isSmall?operations.smallExport(filter,scope,page,size,List.of()).stream().map(CompanySmallTruck::getId).toList():operations.bigExport(filter,scope,page,size,List.of()).stream().map(CompanyTruck::getId).toList();}
    @ParameterizedTest @ValueSource(booleans={false,true}) void rangesUseExactCurrentPageBoundariesAndKeepFilters(boolean isSmall){
        assertEquals(List.of(6L,5L),ids(isSmall,"page",2,"2"));
        assertEquals(List.of(10L,9L,8L,7L,6L,5L),ids(isSmall,"first",2,"2"));
        assertEquals(List.of(6L,5L,4L,3L,2L,1L),ids(isSmall,"last",2,"2"));
        assertEquals(10,ids(isSmall,"page",0,"all").size());
        assertEquals(10,ids(isSmall,"page",1,"all").size());
        assertEquals(10,ids(isSmall,"all",1,"2").size());
        assertEquals(10,ids(isSmall,"page",0,"").size());
        assertTrue(ids(isSmall,"page",50,"2").isEmpty());
    }
    @ParameterizedTest @ValueSource(booleans={false,true}) void selectedExportUsesOnlySelectedIdsAndDeduplicates(boolean isSmall){
        when(bigRepo.findAllById(List.of(2L,8L))).thenReturn(List.of(bigRows.get(8),bigRows.get(2)));
        when(smallRepo.findAllById(List.of(2L,8L))).thenReturn(List.of(smallRows.get(8),smallRows.get(2)));
        var selection=List.of(8L,2L,8L);
        var selected=isSmall?operations.smallExport(filter,"selected",0,"20",selection).stream().map(CompanySmallTruck::getId).toList():operations.bigExport(filter,"selected",0,"20",selection).stream().map(CompanyTruck::getId).toList();
        assertEquals(List.of(8L,2L),selected);
        verifyNoInteractions(big,small);
    }
    @Test void exportsReadLargeRangesInBoundedBatches(){
        bigRows.clear();for(long id=505;id>=1;id--){var b=new CompanyTruck();b.setId(id);bigRows.add(b);}
        assertEquals(505,ids(false,"last",0,"20").size());
        verify(big,times(3)).findReportWithLicensePlate(any(),any(),any(),any(),argThat(p->p.getPageSize()<=200),any());
    }
    @ParameterizedTest @ValueSource(booleans={false,true}) void protectedDeleteFailsBeforeDeletingAnyRecord(boolean isSmall){
        var b1=new CompanyTruck();b1.setId(1L);var b2=new CompanyTruck();b2.setId(2L);b2.setStatus(Status.DEDUCTED);
        var s1=new CompanySmallTruck();s1.setId(1L);var s2=new CompanySmallTruck();s2.setId(2L);s2.setReviseStatus(ReviseStatus.REVISED);
        when(bigRepo.lockForGarageArrival(1L)).thenReturn(Optional.of(b1));when(bigRepo.lockForGarageArrival(2L)).thenReturn(Optional.of(b2));
        when(smallRepo.lockForGarageArrival(1L)).thenReturn(Optional.of(s1));when(smallRepo.lockForGarageArrival(2L)).thenReturn(Optional.of(s2));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->{if(isSmall)operations.deleteSmall(List.of(2L,1L));else operations.deleteBig(List.of(2L,1L));});
        verify(big,never()).deleteById(any());verify(small,never()).deleteById(any());
    }
    @ParameterizedTest @ValueSource(booleans={false,true}) void allExportRangesCarryBothStatusFilters(boolean isSmall) {
        var filtered = new TruckIndexOperations.Filter(filter.startDate(),filter.endDate(),"KHB","3H",Status.PENDING,ReviseStatus.REVISED,sv.timdev.enums.ClearStatus.CLEARED,null);
        when(big.findIndexFiltered(eq(filter.startDate()),eq(filter.endDate()),eq("KHB"),eq("3H"),any(),eq(Status.PENDING),eq(ReviseStatus.REVISED),eq(sv.timdev.enums.ClearStatus.CLEARED),isNull())).thenAnswer(i->page(bigRows,i.getArgument(4)));
        when(small.findIndexFiltered(eq(filter.startDate()),eq(filter.endDate()),eq("KHB"),any(),eq(Status.PENDING),eq(ReviseStatus.REVISED),eq(sv.timdev.enums.ClearStatus.CLEARED),isNull())).thenAnswer(i->page(smallRows,i.getArgument(3)));
        for (String scope : List.of("page","first","last")) {
            var rows = isSmall ? operations.smallExport(filtered,scope,1,"2",List.of()) : operations.bigExport(filtered,scope,1,"2",List.of());
            assertEquals(scope.equals("page") ? 2 : scope.equals("first") ? 4 : 8,rows.size());
        }
        verify(big,never()).findReportWithLicensePlate(any(),any(),any(),any(),any(),any());
        verify(small,never()).findByFilterQueriesPageAndStatus(any(),any(),any(),any(),any());
    }
    @Test void malformedScopesSizesAndDateRangesAreRejected(){
        assertThrows(RuntimeException.class,()->ids(false,"other",0,"20"));assertThrows(RuntimeException.class,()->ids(false,"page",-1,"20"));assertThrows(RuntimeException.class,()->ids(false,"page",0,"0"));
        assertThrows(RuntimeException.class,()->operations.deleteBig(List.of()));
        assertThrows(RuntimeException.class,()->new TruckIndexOperations.Filter(LocalDate.now(),LocalDate.now().minusDays(1),null,null,null));
    }
}
