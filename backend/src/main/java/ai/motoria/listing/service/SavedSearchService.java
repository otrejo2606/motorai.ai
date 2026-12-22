package ai.motoria.listing.service;

import ai.motoria.common.exception.BusinessRuleException;
import ai.motoria.common.exception.InvalidRequestException;
import ai.motoria.common.exception.MotoriaException;
import ai.motoria.common.exception.NotFoundException;
import ai.motoria.common.port.NotificationPort;
import ai.motoria.common.port.NotificationPort.NotificationType;
import ai.motoria.common.security.CurrentUser;
import ai.motoria.listing.domain.Listing;
import ai.motoria.listing.domain.ListingFilter;
import ai.motoria.listing.domain.ListingSort;
import ai.motoria.listing.domain.SavedSearch;
import ai.motoria.listing.dto.SavedSearchViews.CreateSavedSearch;
import ai.motoria.listing.dto.SavedSearchViews.SavedSearchItem;
import ai.motoria.listing.dto.SavedSearchViews.UpdateSavedSearch;
import ai.motoria.listing.exception.ListingErrorCodes;
import ai.motoria.listing.repository.ListingRepository;
import ai.motoria.listing.repository.SavedSearchRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.owasp.html.HtmlPolicyBuilder;
import org.owasp.html.PolicyFactory;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Search alerts (add-captacion-mercado D4): at most {@value #MAX_PER_USER} per person, checked with the public search
 * parser when saved; the alert job tells the owner about listings published since the last check, never their own.
 */
@ApplicationScoped
public class SavedSearchService {

    static final int MAX_PER_USER = 10;
    static final int MAX_LINK = 300;
    private static final PolicyFactory PLAIN_TEXT = new HtmlPolicyBuilder().toFactory();
    private static final TypeReference<Map<String, List<String>>> PARAMS = new TypeReference<>() {
    };

    @Inject
    SavedSearchRepository savedSearchRepository;

    @Inject
    ListingRepository listingRepository;

    @Inject
    CurrentUser currentUser;

    @Inject
    NotificationPort notificationPort;

    @Inject
    ObjectMapper objectMapper;

    @ConfigProperty(name = "motoria.listing.default-currency", defaultValue = "CRC")
    String defaultCurrency;

    @Transactional
    public List<SavedSearchItem> list() {
        return savedSearchRepository.forUser(currentUser.id()).stream().map(this::view).toList();
    }

    @Transactional
    public SavedSearchItem create(CreateSavedSearch request) {
        UUID userId = currentUser.id();
        if (savedSearchRepository.countForUser(userId) >= MAX_PER_USER) {
            throw new BusinessRuleException(ListingErrorCodes.SAVED_SEARCH_LIMIT,
                    "At most " + MAX_PER_USER + " saved searches");
        }
        Map<String, List<String>> params = validate(request.params());
        SavedSearch search = SavedSearch.create(userId, cleanName(request.name()), write(params), Instant.now());
        savedSearchRepository.persist(search);
        return view(search);
    }

    @Transactional
    public SavedSearchItem update(UUID id, UpdateSavedSearch request) {
        SavedSearch search = owned(id);
        if (request.name() != null) {
            search.rename(cleanName(request.name()));
        }
        if (request.active() != null) {
            search.setActive(request.active(), Instant.now());
        }
        return view(search);
    }

    @Transactional
    public void delete(UUID id) {
        savedSearchRepository.delete(owned(id));
    }

    /**
     * Checks one saved search in its own transaction.
     *
     * @return the number of new listings the owner was told about
     */
    @Transactional(Transactional.TxType.REQUIRES_NEW)
    public int check(UUID id, Instant now) {
        SavedSearch search = savedSearchRepository.findById(id);
        if (search == null || !search.isActive()) {
            return 0;
        }
        Instant since = search.getLastCheckedAt();
        Map<String, List<String>> params = read(search.getParams());
        search.checked(now);
        ListingFilter filter;
        try {
            filter = ListingSearchParser.parse(SearchParams.toRequest(params), defaultCurrency);
        } catch (RuntimeException exception) {
            // A value the catalog no longer accepts: the alert stays but cannot run.
            return 0;
        }
        List<UUID> ids = listingRepository.searchIds(filter, ListingSort.NEWEST, 0, 20);
        List<Listing> fresh = listingRepository.findByIds(ids).stream()
                .filter(listing -> listing.getPublishedAt() != null && listing.getPublishedAt().isAfter(since))
                .filter(listing -> !listing.getSellerId().equals(search.getUserId()))
                .sorted(Comparator.comparing(Listing::getPublishedAt).reversed())
                .toList();
        if (fresh.isEmpty()) {
            return 0;
        }
        Listing first = fresh.get(0);
        String title = fresh.size() == 1
                ? "Nuevo para su alerta «" + search.getName() + "»"
                : fresh.size() + " nuevos para su alerta «" + search.getName() + "»";
        BigDecimal price = first.publicPrice();
        String body = first.getTitle() + " · " + (price == null ? "Precio a consultar"
                : ListingAvailabilityService.money(price, first.getCurrency()))
                + (fresh.size() > 1 ? " y " + (fresh.size() - 1) + " más." : ".");
        String link = fresh.size() == 1 ? "/listings/" + first.getId() : searchLink(params);
        notificationPort.notify(search.getUserId(), NotificationType.SAVED_SEARCH_MATCH, title, body, link);
        return fresh.size();
    }

    // ---------- internals ----------

    private Map<String, List<String>> validate(Map<String, List<String>> raw) {
        Map<String, List<String>> params;
        try {
            params = SearchParams.normalize(raw);
            if (raw != null && raw.keySet().stream().anyMatch(name -> !params.containsKey(name)
                    && raw.get(name) != null && raw.get(name).stream().anyMatch(v -> v != null && !v.isBlank()))) {
                throw new IllegalArgumentException("unknown");
            }
            ListingSearchParser.parse(SearchParams.toRequest(params), defaultCurrency);
        } catch (IllegalArgumentException exception) {
            throw new InvalidRequestException(ListingErrorCodes.SAVED_SEARCH_INVALID,
                    "Unknown or invalid search parameter: " + exception.getMessage());
        } catch (MotoriaException exception) {
            throw new InvalidRequestException(ListingErrorCodes.SAVED_SEARCH_INVALID,
                    "Invalid search: " + exception.getCode());
        }
        if (params.isEmpty()) {
            throw new InvalidRequestException(ListingErrorCodes.SAVED_SEARCH_INVALID,
                    "A saved search needs at least one filter");
        }
        String json = write(params);
        if (json.length() > 4000) {
            throw new InvalidRequestException(ListingErrorCodes.SAVED_SEARCH_INVALID, "The search is too long");
        }
        return params;
    }

    private SavedSearch owned(UUID id) {
        SavedSearch search = savedSearchRepository.findById(id);
        if (search == null || !search.getUserId().equals(currentUser.id())) {
            throw new NotFoundException(ListingErrorCodes.SAVED_SEARCH_NOT_FOUND, "Saved search not found");
        }
        return search;
    }

    private static String cleanName(String name) {
        String clean = PLAIN_TEXT.sanitize(name == null ? "" : name).trim();
        if (clean.isEmpty()) {
            throw new InvalidRequestException(ListingErrorCodes.SAVED_SEARCH_INVALID, "The name is required");
        }
        return clean.length() > 80 ? clean.substring(0, 80) : clean;
    }

    static String searchLink(Map<String, List<String>> params) {
        String link = "/search?" + SearchParams.queryString(params);
        return link.length() <= MAX_LINK ? link : "/alerts";
    }

    private SavedSearchItem view(SavedSearch search) {
        return new SavedSearchItem(search.getId(), search.getName(), read(search.getParams()), search.isActive(),
                search.getCreatedAt(), search.getLastCheckedAt());
    }

    private String write(Map<String, List<String>> params) {
        try {
            return objectMapper.writeValueAsString(params);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private Map<String, List<String>> read(String json) {
        try {
            return objectMapper.readValue(json, PARAMS);
        } catch (JsonProcessingException exception) {
            return Map.of();
        }
    }
}
