package ai.motoria.appointment.service;

import ai.motoria.appointment.domain.Appointment;
import ai.motoria.appointment.domain.SafePoint;
import ai.motoria.appointment.domain.WeeklyWindow;
import ai.motoria.appointment.dto.AppointmentResponse;
import ai.motoria.appointment.dto.ContactResponse;
import ai.motoria.appointment.dto.SafePointResponse;
import ai.motoria.appointment.dto.WeeklyWindowDto;
import ai.motoria.appointment.repository.SafePointRepository;
import ai.motoria.common.port.ListingSalePort;
import ai.motoria.common.port.ListingSaleSnapshot;
import ai.motoria.common.port.UserContactPort;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Builds the appointment views and applies the privacy rule (add-citas-y-compraventa, design D8): a party sees the other
 * party's contact only while the appointment shares it (CONFIRMED or COMPLETED) and never their own copy; the backoffice
 * sees both. Contacts come from the user module through {@link UserContactPort}.
 */
@ApplicationScoped
public class AppointmentViews {

    public static final String BUYER = "BUYER";
    public static final String SELLER = "SELLER";
    public static final String MOTORIA = "MOTORIA";

    @Inject
    SafePointRepository safePointRepository;

    @Inject
    ListingSalePort listingSalePort;

    @Inject
    UserContactPort userContactPort;

    /** Views of one page: the listings and safe points are read once per page. */
    public List<AppointmentResponse> forParty(List<Appointment> appointments, UUID viewerId) {
        Lookups lookups = new Lookups();
        return appointments.stream().map(appointment -> forParty(appointment, viewerId, lookups)).toList();
    }

    public AppointmentResponse forParty(Appointment appointment, UUID viewerId) {
        return forParty(appointment, viewerId, new Lookups());
    }

    public List<AppointmentResponse> forBackoffice(List<Appointment> appointments) {
        Lookups lookups = new Lookups();
        return appointments.stream().map(appointment -> forBackoffice(appointment, lookups)).toList();
    }

    public AppointmentResponse forBackoffice(Appointment appointment) {
        return forBackoffice(appointment, new Lookups());
    }

    private AppointmentResponse forParty(Appointment appointment, UUID viewerId, Lookups lookups) {
        boolean viewerIsBuyer = Objects.equals(viewerId, appointment.getBuyerId());
        boolean shares = appointment.sharesContact();
        ContactResponse sellerContact = viewerIsBuyer && shares ? contact(appointment.getSellerId()) : null;
        ContactResponse buyerContact = !viewerIsBuyer && shares ? contact(appointment.getBuyerId()) : null;
        return build(appointment, viewerIsBuyer ? BUYER : SELLER, sellerContact, buyerContact, lookups);
    }

    private AppointmentResponse forBackoffice(Appointment appointment, Lookups lookups) {
        return build(appointment, MOTORIA, contact(appointment.getSellerId()), contact(appointment.getBuyerId()),
                lookups);
    }

    private AppointmentResponse build(Appointment appointment, String viewerRole, ContactResponse sellerContact,
                                      ContactResponse buyerContact, Lookups lookups) {
        SafePoint point = lookups.points.computeIfAbsent(appointment.getSafePointId(),
                id -> safePointRepository.findByIdOptional(id).orElse(null));
        String title = lookups.titles.computeIfAbsent(appointment.getListingId(),
                id -> listingSalePort.findSale(id).map(AppointmentViews::titleOf).orElse(""));
        return new AppointmentResponse(
                appointment.getId(),
                appointment.getListingId(),
                title.isEmpty() ? null : title,
                point == null ? null : toResponse(point),
                appointment.getStartsAt(),
                appointment.getEndsAt(),
                appointment.getStatus(),
                appointment.getProposedStartsAt(),
                appointment.getProposedEndsAt(),
                appointment.getCancellationReason(),
                viewerRole,
                sellerContact,
                buyerContact,
                appointment.getStatusChangedAt(),
                appointment.getCreatedAt());
    }

    private ContactResponse contact(UUID userId) {
        return userContactPort.findContact(userId)
                .map(snapshot -> new ContactResponse(snapshot.fullName(), snapshot.phone(), snapshot.email()))
                .orElse(null);
    }

    static String titleOf(ListingSaleSnapshot sale) {
        if (sale.title() != null && !sale.title().isBlank()) {
            return sale.title();
        }
        return Stream.of(sale.brand(), sale.model(),
                        sale.modelYear() == null ? null : String.valueOf(sale.modelYear()))
                .filter(Objects::nonNull)
                .collect(Collectors.joining(" "));
    }

    public static SafePointResponse toResponse(SafePoint point) {
        return new SafePointResponse(
                point.getId(),
                point.getName(),
                point.getProvince(),
                point.getCanton(),
                point.getAddress(),
                toDtos(point.hours()),
                point.isActive(),
                point.getUpdatedAt());
    }

    public static List<WeeklyWindowDto> toDtos(List<WeeklyWindow> windows) {
        return windows.stream()
                .map(window -> new WeeklyWindowDto(window.day(), WeeklyWindow.format(window.startsAt()),
                        WeeklyWindow.format(window.endsAt())))
                .toList();
    }

    /** Per-call caches so a page reads each listing and safe point once. */
    private static final class Lookups {
        private final Map<UUID, SafePoint> points = new HashMap<>();
        private final Map<UUID, String> titles = new HashMap<>();
    }
}
