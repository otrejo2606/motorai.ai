package ai.motoria.listing.service;

import ai.motoria.common.domain.ListingStatus;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.listing.domain.ContactChannel;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.ListingCategory;
import ai.motoria.listing.repository.ListingViewRepository;
import io.quarkus.redis.datasource.RedisDataSource;
import io.quarkus.redis.datasource.set.SetCommands;
import io.quarkus.redis.datasource.value.ValueCommands;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * add-plan-maestro-comercial D2 and D3: the WhatsApp of the seller is optional, normalized and only reached through the
 * backend (published listings), with the name and code in the text; counting a click never breaks the button.
 */
class ListingContactServiceTest {

    private final ListingAccess access = mock(ListingAccess.class);
    private final RedisDataSource redis = mock(RedisDataSource.class);
    private final ai.motoria.common.security.CurrentUser currentUser = mock(ai.motoria.common.security.CurrentUser.class);
    private final UUID buyer = UUID.randomUUID();
    private ListingContactService service;
    private Listing listing;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() throws Exception {
        service = new ListingContactService();
        service.listingAccess = access;
        service.listingViewRepository = mock(ListingViewRepository.class);
        service.redisDataSource = redis;
        service.defaultCountryCode = "506";
        service.currentUser = currentUser;
        service.dailyLimitPerUser = 2;
        when(currentUser.optionalId()).thenReturn(java.util.Optional.of(buyer));
        listing = Listing.create(UUID.randomUUID(), UUID.randomUUID(), "CR", ListingCategory.CAR, "Toyota RAV4 2019",
                "d", BigDecimal.TEN, "CRC", 1000);
        Field code = Listing.class.getDeclaredField("publicCode");
        code.setAccessible(true);
        code.set(listing, "MOT-2587");
        when(access.find(listing.getId())).thenReturn(listing);
        // Listings each buyer opened today: an in-memory Redis set (SADD, SCARD, SREM).
        SetCommands<String, String> sets = mock(SetCommands.class);
        when(redis.set(String.class)).thenReturn(sets);
        when(redis.key()).thenReturn(mock(io.quarkus.redis.datasource.keys.KeyCommands.class));
        when(sets.sadd(anyString(), any(String[].class))).thenAnswer(invocation -> {
            Set<String> set = opened.computeIfAbsent(invocation.getArgument(0), key -> new HashSet<>());
            return set.add(invocation.getArgument(1)) ? 1 : 0;
        });
        when(sets.scard(anyString())).thenAnswer(invocation ->
                (long) opened.getOrDefault(invocation.getArgument(0), Set.of()).size());
        when(sets.srem(anyString(), any(String[].class))).thenAnswer(invocation ->
                opened.getOrDefault(invocation.getArgument(0), new HashSet<>()).remove(invocation.getArgument(1)) ? 1 : 0);
    }

    private final Map<String, Set<String>> opened = new HashMap<>();

    @Test
    @SuppressWarnings("unchecked")
    void verifiedBuyersOnlyClosesThePublicExitButNotTheCheckedOne() throws Exception {
        listing.changeContactWhatsapp("50688887777");
        Field status = Listing.class.getDeclaredField("status");
        status.setAccessible(true);
        status.set(listing, ListingStatus.PUBLISHED);
        when(redis.value(String.class)).thenThrow(new IllegalStateException("redis down"));
        ai.motoria.common.port.ListingContactGatePort gate = mock(ai.motoria.common.port.ListingContactGatePort.class);
        when(gate.verifiedBuyersOnly(listing.getId())).thenReturn(true);
        jakarta.enterprise.inject.Instance<ai.motoria.common.port.ListingContactGatePort> gates =
                mock(jakarta.enterprise.inject.Instance.class);
        when(gates.iterator()).thenAnswer(invocation -> java.util.List.of(gate).iterator());
        service.contactGates = gates;

        ai.motoria.common.exception.ForbiddenOperationException closed = assertThrows(
                ai.motoria.common.exception.ForbiddenOperationException.class,
                () -> service.sellerWhatsappUrl(listing.getId(), "1.2.3.4", "ua"));
        assertEquals("HIGH_END_VERIFIED_BUYERS_ONLY", closed.getCode());
        assertTrue(service.verifiedBuyerWhatsappUrl(listing.getId(), null, null).startsWith("https://wa.me/50688887777"));
    }

    @Test
    void aBuyerOpensALimitedNumberOfSellersPerDay() throws Exception {
        publishWithWhatsapp();
        String key = "listing:wa:opened:" + buyer + ":" + java.time.LocalDate.now(ListingViewCounter.COSTA_RICA);
        opened.put(key, new HashSet<>(List.of(UUID.randomUUID().toString())));

        // Second seller of the day (limit 2): allowed, and opening it again does not count twice.
        assertTrue(service.sellerWhatsappUrl(listing.getId(), "1.2.3.4", "ua").startsWith("https://wa.me/"));
        assertTrue(service.sellerWhatsappUrl(listing.getId(), "1.2.3.4", "ua").startsWith("https://wa.me/"));
        assertEquals(2, opened.get(key).size());

        when(currentUser.optionalId()).thenReturn(java.util.Optional.empty());
        assertThrows(ai.motoria.common.exception.ForbiddenOperationException.class,
                () -> service.sellerWhatsappUrl(listing.getId(), "1.2.3.4", "ua"));
    }

    @Test
    void aRefusedSellerStaysRefusedWhenAskedAgain() throws Exception {
        publishWithWhatsapp();
        String key = "listing:wa:opened:" + buyer + ":" + java.time.LocalDate.now(ListingViewCounter.COSTA_RICA);
        opened.put(key, new HashSet<>(List.of(UUID.randomUUID().toString(), UUID.randomUUID().toString())));

        // The former check (a "seen" mark with SETNX: true the first time, false the second) let the second try pass.
        for (int attempt = 0; attempt < 2; attempt++) {
            ai.motoria.common.exception.QuotaExceededException limit = assertThrows(
                    ai.motoria.common.exception.QuotaExceededException.class,
                    () -> service.sellerWhatsappUrl(listing.getId(), "1.2.3.4", "ua"));
            assertEquals("LISTING_WHATSAPP_LIMIT", limit.getCode());
        }
        assertEquals(2, opened.get(key).size());
    }

    @Test
    void withoutRedisTheLinkIsNotGiven() throws Exception {
        publishWithWhatsapp();
        when(redis.set(String.class)).thenThrow(new IllegalStateException("redis down"));

        ai.motoria.common.exception.DependencyUnavailableException down = assertThrows(
                ai.motoria.common.exception.DependencyUnavailableException.class,
                () -> service.sellerWhatsappUrl(listing.getId(), "1.2.3.4", "ua"));
        assertEquals("LISTING_WHATSAPP_LIMIT_UNAVAILABLE", down.getCode());
        assertEquals(503, down.getStatus());

        // The seller is not limited: they still get their own link.
        when(currentUser.optionalId()).thenReturn(java.util.Optional.of(listing.getSellerId()));
        assertTrue(service.sellerWhatsappUrl(listing.getId(), "1.2.3.4", "ua").startsWith("https://wa.me/"));
    }

    private void publishWithWhatsapp() throws Exception {
        listing.changeContactWhatsapp("50688887777");
        Field status = Listing.class.getDeclaredField("status");
        status.setAccessible(true);
        status.set(listing, ListingStatus.PUBLISHED);
    }

    @Test
    void normalizesTheNumberOrRemovesIt() {
        assertEquals("50688887777", ListingContactService.normalize("8888-7777", "506"));
        assertEquals("50688887777", ListingContactService.normalize("+506 8888 7777", "506"));
        assertEquals("14155550100", ListingContactService.normalize("+1 (415) 555-0100", "506"));
        assertNull(ListingContactService.normalize("  ", "506"));
        assertThrows(InvalidRequestException.class, () -> ListingContactService.normalize("8888", "506"));
        assertThrows(InvalidRequestException.class, () -> ListingContactService.normalize("llame al 88887777", "506"));
    }

    @Test
    void onlyAPublishedListingWithWhatsappHasALinkWithItsCodeAndName() throws Exception {
        listing.changeContactWhatsapp("50688887777");
        assertThrows(NotFoundException.class, () -> service.sellerWhatsappUrl(listing.getId(), "1.2.3.4", "ua"));
        Field status = Listing.class.getDeclaredField("status");
        status.setAccessible(true);
        status.set(listing, ListingStatus.PUBLISHED);
        when(redis.value(String.class)).thenThrow(new IllegalStateException("redis down"));
        String url = service.sellerWhatsappUrl(listing.getId(), "1.2.3.4", "ua");
        assertTrue(url.startsWith("https://wa.me/50688887777?text="), url);
        assertTrue(url.contains("MOT-2587") && url.contains("Toyota%20RAV4%202019"), url);
        listing.changeContactWhatsapp(null);
        assertThrows(NotFoundException.class, () -> service.sellerWhatsappUrl(listing.getId(), "1.2.3.4", "ua"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void aFailedCountIsIgnored() {
        ValueCommands<String, String> values = mock(ValueCommands.class);
        when(redis.value(String.class)).thenReturn(values);
        doThrow(new IllegalStateException("down")).when(values).setnx(anyString(), anyString());
        service.record(listing.getId(), ContactChannel.VERIFY, "1.2.3.4", null);
        assertEquals(ListingStatus.DRAFT, listing.getStatus());
    }
}
