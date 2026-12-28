package ai.motoria.user.service;

import ai.motoria.common.security.CurrentUser;
import ai.motoria.user.domain.UserProfile;
import ai.motoria.user.repository.UserProfileRepository;
import io.quarkus.hibernate.orm.panache.PanacheQuery;
import jakarta.json.JsonValue;
import org.eclipse.microprofile.jwt.JsonWebToken;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Security audit P2: the profile stores (and users are found by) an e-mail only when the identity provider verified
 * it. An address typed at registration and never confirmed may be someone else's.
 */
class VerifiedEmailTest {

    private final UUID userId = UUID.randomUUID();
    private final JsonWebToken jwt = mock(JsonWebToken.class);
    private final UserProfileRepository repository = mock(UserProfileRepository.class);
    private final UserProfileCreator creator = mock(UserProfileCreator.class);
    private CurrentUser currentUser;
    private UserProfileService service;

    @BeforeEach
    void setUp() throws Exception {
        currentUser = new CurrentUser();
        Field field = CurrentUser.class.getDeclaredField("jwt");
        field.setAccessible(true);
        field.set(currentUser, jwt);
        when(jwt.getSubject()).thenReturn(userId.toString());
        when(jwt.getClaim("email")).thenReturn("victima@example.com");

        service = new UserProfileService();
        service.userProfileRepository = repository;
        service.userProfileCreator = creator;
        service.currentUser = currentUser;
        service.defaultCountry = "CR";
    }

    @Test
    void tokenWithoutTheClaimOrWithFalseHasNoVerifiedEmail() {
        assertTrue(currentUser.verifiedEmail().isEmpty());
        when(jwt.getClaim("email_verified")).thenReturn(false);
        assertTrue(currentUser.verifiedEmail().isEmpty());
        when(jwt.getClaim("email_verified")).thenReturn(JsonValue.FALSE);
        assertTrue(currentUser.verifiedEmail().isEmpty());
        when(jwt.getClaim("email_verified")).thenReturn("yes");
        assertTrue(currentUser.verifiedEmail().isEmpty());
        // The label for audit notes is still available.
        assertEquals("victima@example.com", currentUser.email().orElseThrow());
    }

    @Test
    void verifiedClaimIsAcceptedAsBooleanAndAsJsonValue() {
        when(jwt.getClaim("email_verified")).thenReturn(true);
        assertEquals("victima@example.com", currentUser.verifiedEmail().orElseThrow());
        when(jwt.getClaim("email_verified")).thenReturn(JsonValue.TRUE);
        assertEquals("victima@example.com", currentUser.verifiedEmail().orElseThrow());
    }

    @Test
    void profileOfAnUnverifiedAccountIsCreatedWithoutEmail() {
        when(jwt.getClaim("email_verified")).thenReturn(false);
        when(repository.findByIdOptional(userId)).thenReturn(Optional.of(UserProfile.create(userId, null, "CR")));

        service.createOrLoad(userId);

        verify(creator).create(userId, null, "CR");
    }

    @Test
    void profileOfAVerifiedAccountIsCreatedWithItsEmail() {
        when(jwt.getClaim("email_verified")).thenReturn(true);
        when(repository.findByIdOptional(userId)).thenReturn(Optional.of(UserProfile.create(userId, null, "CR")));

        service.createOrLoad(userId);

        verify(creator).create(userId, "victima@example.com", "CR");
    }

    @Test
    void profileCreatedBeforeTheVerificationGetsTheEmailOnceVerified() {
        UserProfile profile = UserProfile.create(userId, null, "CR");
        when(repository.findByIdOptional(userId)).thenReturn(Optional.of(profile));

        when(jwt.getClaim("email_verified")).thenReturn(false);
        assertNull(service.findOrCreate(userId).getEmail());

        when(jwt.getClaim("email_verified")).thenReturn(true);
        assertEquals("victima@example.com", service.findOrCreate(userId).getEmail());
    }

    @Test
    void anEmailAlreadyStoredIsNotReplaced() {
        UserProfile profile = UserProfile.create(userId, "antes@example.com", "CR");
        when(repository.findByIdOptional(userId)).thenReturn(Optional.of(profile));
        when(jwt.getClaim("email_verified")).thenReturn(true);

        assertEquals("antes@example.com", service.findOrCreate(userId).getEmail());
    }

    @Test
    void theDemoSwitchKeepsTheOldBehaviour() {
        service.requireVerifiedEmail = false;
        when(jwt.getClaim("email_verified")).thenReturn(false);
        when(repository.findByIdOptional(userId)).thenReturn(Optional.of(UserProfile.create(userId, null, "CR")));

        service.createOrLoad(userId);

        verify(creator).create(userId, "victima@example.com", "CR");
    }

    @Test
    @SuppressWarnings("unchecked")
    void lookupByEmailIgnoresAnAddressSharedByTwoProfiles() {
        UserLookupQueryService lookup = new UserLookupQueryService();
        lookup.userProfileRepository = repository;
        PanacheQuery<UserProfile> query = mock(PanacheQuery.class);
        when(repository.find(anyString(), any(Object[].class))).thenReturn(query);
        when(query.page(anyInt(), anyInt())).thenReturn(query);
        UserProfile first = UserProfile.create(UUID.randomUUID(), "ana@example.com", "CR");
        UserProfile second = UserProfile.create(UUID.randomUUID(), "Ana@example.com", "CR");

        when(query.list()).thenReturn(List.of(first));
        assertEquals(first.getId(), lookup.findUserIdByEmail(" Ana@Example.com ").orElseThrow());

        when(query.list()).thenReturn(List.of(first, second));
        assertTrue(lookup.findUserIdByEmail("ana@example.com").isEmpty());

        when(query.list()).thenReturn(List.of());
        assertTrue(lookup.findUserIdByEmail("ana@example.com").isEmpty());
    }
}
