package sv.timdev.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import java.math.BigDecimal;
import java.net.InetSocketAddress;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import sv.timdev.service.FuelDistanceSync.Result;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import sv.timdev.entity.*;
import sv.timdev.repository.FuelDistanceDeliveryRepository;

class FuelDistanceSyncTest {
    private final DistanceNotifications notifications = mock(DistanceNotifications.class);
    private final FuelDistanceDeliveryRepository repo = mock(FuelDistanceDeliveryRepository.class);
    private final ApplicationSettingService settings = mock(ApplicationSettingService.class);
    private final ApplicationSetting preferences = new ApplicationSetting();
    { when(settings.getSetting()).thenReturn(preferences); }
    private final FuelDistanceSync sync = new FuelDistanceSync(repo, settings, notifications,  true, "test", "http://localhost:8082") {
        @Override Receipt post(Trip trip) { return new Receipt(trip.recordKey(), 7L, true, 200d, 10d, -5d); }
    };
    private final LocalDate date = LocalDate.of(2026,12,15);

    @Test
    void fallbackOnlyForSmallTruckWithZeroKm() {
        var truck = new Truck();
        truck.setLicensePlate(" TEST-1 ");
        var big = new CompanyTruck();
        big.setTruck(truck);
        big.setDate(date);
        big.setId(1L);
        big.setTotalKm(0d);
        sync.syncDeduction(big);
        big.setTotalKm(42.5);
        sync.syncDeduction(big);
        var small = new CompanySmallTruck();
        small.setTruck(truck);
        small.setId(1L);
        small.setDate(date);
        small.setTotalKm(null);
        sync.syncDeduction(small, BigDecimal.valueOf(16));
        small.setId(3L);
        small.setTotalKm(0d);
        sync.syncDeduction(small, BigDecimal.ZERO);
        sync.syncDeduction(small, BigDecimal.valueOf(16));
        small.setId(2L);
        small.setTotalKm(99d);
        sync.syncDeduction(small, BigDecimal.valueOf(16));
        when(repo.existsByRecordKeyAndDistanceIdIsNotNull("SMALL-2")).thenReturn(true);
        sync.syncDeduction(small, BigDecimal.TEN);
        var rows = ArgumentCaptor.forClass(FuelDistanceDelivery.class);
        verify(repo,times(4)).save(rows.capture());
        assertThat(rows.getAllValues()).extracting(FuelDistanceDelivery::getKm).containsExactly(42.5, 53.33, 53.33, 99d);
        assertThat(rows.getAllValues()).extracting(FuelDistanceDelivery::getRecordKey)
                .containsExactly("BIG-1","SMALL-1","SMALL-3","SMALL-2");
        assertThat(rows.getAllValues()).allMatch(row -> row.getTripDate().equals(date) && row.getPlate().equals("TEST-1"));
    }

    @Test
    void disabledOrUnconfiguredSenderDoesNothing() {
        for (var disabled : List.of(new FuelDistanceSync(repo, settings, notifications, false,"test","http://localhost"),
                new FuelDistanceSync(repo, settings, notifications, true,"","http://localhost"))) {
            disabled.syncDeduction(new CompanyTruck());
            disabled.syncDeduction(new CompanySmallTruck(), BigDecimal.TEN);

        }
        preferences.setFuelDistanceSync(false);
        sync.syncDeduction(new CompanyTruck());
        sync.syncDeduction(new CompanySmallTruck(), BigDecimal.TEN);
        verifyNoInteractions(repo);
    }

    @Test
    void sendImmediatelyAndSaveOnlyMatchingReceipts() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var body = new AtomicReference<String>();
        var key = new AtomicReference<String>();
        var path = new AtomicReference<String>();
        var response = new AtomicReference<>("");
        server.createContext("/api/v1/truck-distances/fuel", exchange -> {
            path.set(exchange.getRequestURI().toString());
            key.set(exchange.getRequestHeaders().getFirst("X-Distance-Key"));
            body.set(new String(exchange.getRequestBody().readAllBytes()));
            var bytes = response.get().getBytes();
            exchange.getResponseHeaders().add("Content-Type","application/json");
            exchange.sendResponseHeaders(bytes.length == 0 ? 503 : 200,bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        try {
            var sender = new FuelDistanceSync(repo, settings, notifications, true,"test","http://127.0.0.1:"+server.getAddress().getPort());
            var truck = new Truck();
            truck.setLicensePlate("TEST-1");
            var small = new CompanySmallTruck();
            small.setTruck(truck);
            small.setDate(date);
            small.setId(1L);
            small.setTotalKm(0d);
            var fuel = BigDecimal.valueOf(16);
            preferences.setFuelDistanceSync(false);
            assertThat(sender.syncDeduction(small, fuel)).isEqualTo(Result.DISABLED);
            assertThat(body.get()).isNull();
            preferences.setFuelDistanceSync(true);
            assertThat(sender.syncDeduction(small, fuel)).isEqualTo(Result.FAILED);
            verify(repo, never()).save(any());
            assertThat(key.get()).isEqualTo("test");
            var mapper = new ObjectMapper();
            assertThat(mapper.readTree(body.get())).isEqualTo(mapper.readTree("""
                {"recordKey":"SMALL-1","plate":"TEST-1","date":"2026-12-15","km":53.33}
                """));
            response.set("{\"recordKey\":\"BIG-1\",\"distanceId\":5}");
            assertThat(sender.syncDeduction(small, fuel)).isEqualTo(Result.FAILED);
            verify(repo, never()).save(any());
            response.set("{\"recordKey\":\"SMALL-1\",\"distanceId\":6}");
            assertThat(sender.syncDeduction(small, fuel)).isEqualTo(Result.SYNCED);
            verify(repo).save(argThat(row -> row.getDistanceId() == 6L));
            var big = new CompanyTruck();
            big.setTruck(truck);
            big.setId(1L);
            big.setDate(date);
            big.setTotalKm(111d);
            response.set("""
                    {"recordKey":"BIG-1","distanceId":7,"created":true,"currentKm":1500,"oilRemainingKm":3500,"greaseRemainingKm":-150}
                    """);
            assertThat(sender.syncDeduction(big)).isEqualTo(Result.SYNCED);
            assertThat(mapper.readTree(body.get()).get("km").asDouble()).isEqualTo(111d);
            verify(repo).save(argThat(row -> row.getDistanceId() == 7L));
            verify(notifications).confirmed(any(), eq(new FuelDistanceSync.Receipt("BIG-1",7L,true,1500d,3500d,-150d)));
            response.set("{\"recordKey\":\"BIG-1\",\"distanceId\":7,\"created\":false}");
            assertThat(sender.reconcile("BIG-1","TEST-1",date,144d)).isEqualTo(Result.SYNCED);
            assertThat(path.get()).isEqualTo("/api/v1/truck-distances/fuel/trip?remove=false");
            assertThat(mapper.readTree(body.get()).get("km").asDouble()).isEqualTo(144d);
            var saved = new FuelDistanceDelivery("BIG-1","TEST-1",date,144,7L);
            when(repo.findById("BIG-1")).thenReturn(java.util.Optional.of(saved));
            response.set("{\"recordKey\":\"BIG-1\",\"distanceId\":null,\"created\":false}");
            assertThat(sender.withdraw("BIG-1")).isEqualTo(Result.SYNCED);
            assertThat(path.get()).isEqualTo("/api/v1/truck-distances/fuel/trip?remove=true");
            verify(repo).delete(saved);
        } finally {
            server.stop(0);
        }
    }
}
