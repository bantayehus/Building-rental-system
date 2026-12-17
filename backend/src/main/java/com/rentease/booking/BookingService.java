package com.rentease.booking;

import com.rentease.billing.BillingService;
import com.rentease.billing.Invoice;
import com.rentease.billing.InvoiceStatus;
import com.rentease.common.ApiException;
import com.rentease.common.Money;
import com.rentease.common.PageResponse;
import com.rentease.common.Pages;
import com.rentease.common.Templates;
import com.rentease.lease.LeaseDtos.InitialPayment;
import com.rentease.property.EventPriceUnit;
import com.rentease.property.PropertyService;
import com.rentease.property.Unit;
import com.rentease.property.UnitKind;
import com.rentease.property.UnitStatus;
import com.rentease.renter.Renter;
import com.rentease.renter.RenterRepository;
import com.rentease.renter.RenterService;
import com.rentease.renter.RenterService.RenterRequest;
import com.rentease.setting.PlatformSettingsService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/** Bookings of event spaces (weddings, meetings...) priced per event, day, half day or hour. */
@Service
public class BookingService {

    private final EventBookingRepository bookings;
    private final PropertyService property;
    private final RenterService renterService;
    private final RenterRepository renters;
    private final BillingService billing;
    private final PlatformSettingsService platform;

    public BookingService(EventBookingRepository bookings, PropertyService property, RenterService renterService,
                          RenterRepository renters, BillingService billing, PlatformSettingsService platform) {
        this.bookings = bookings;
        this.property = property;
        this.renterService = renterService;
        this.renters = renters;
        this.billing = billing;
        this.platform = platform;
    }

    /**
     * {@code quantity} = how many events/days/half days/hours are charged; when empty it is worked out from the
     * dates (per day) or the times (per hour). {@code price} = the agreed total; empty = the space's rate × quantity.
     */
    public record BookingRequest(@NotNull UUID unitId, UUID renterId, @Valid RenterRequest customer,
                                 @Size(max = 100) String eventType, @NotBlank @Size(max = 200) String title,
                                 @NotNull LocalDate eventDate, LocalDate endDate, LocalTime startTime, LocalTime endTime,
                                 @Min(0) @Max(100000) Integer guests, @DecimalMin("0.5") @DecimalMax("1000") BigDecimal quantity,
                                 @DecimalMin("0") BigDecimal price, Boolean applyTax, @Size(max = 2000) String notes,
                                 @Valid InitialPayment payment) {}

    public record CancelRequest(@Size(max = 1000) String reason) {}

    public record BookingResponse(UUID id, UUID unitId, String spaceName, String floorName, UUID buildingId,
                                  String buildingName, UUID renterId, String customerName, String customerPhone,
                                  String eventType, String title, LocalDate eventDate, LocalDate endDate,
                                  LocalTime startTime, LocalTime endTime, Integer guests, BigDecimal listPrice,
                                  BigDecimal price, BookingStatus status, String notes, UUID invoiceId,
                                  String invoiceNumber, InvoiceStatus invoiceStatus, BigDecimal paid, BigDecimal balance,
                                  Instant createdAt) {
        static BookingResponse from(EventBooking b) {
            Unit u = b.getUnit();
            Invoice i = b.getInvoice();
            return new BookingResponse(b.getId(), u.getId(), u.getUnitNumber(), u.getFloor().getName(),
                    u.getBuilding().getId(), u.getBuilding().getName(), b.getRenter().getId(), b.getRenter().getFullName(),
                    b.getRenter().getPhone(), b.getEventType(), b.getTitle(), b.getEventDate(), b.getEndDate(),
                    b.getStartTime(), b.getEndTime(), b.getGuests(), b.getListPrice(), b.getPrice(), b.getStatus(),
                    b.getNotes(), i == null ? null : i.getId(), i == null ? null : i.getInvoiceNumber(),
                    i == null ? null : i.getStatus(), i == null ? BigDecimal.ZERO : i.getPaidAmount(),
                    i == null ? BigDecimal.ZERO : i.balance(), b.getCreatedAt());
        }
    }

    public record PriceQuote(BigDecimal rate, EventPriceUnit per, BigDecimal quantity, BigDecimal listPrice) {}

    @Transactional(readOnly = true)
    public PageResponse<BookingResponse> list(UUID unitId, UUID buildingId, BookingStatus status, LocalDate from,
                                              LocalDate to, String q, int page, int size) {
        var p = bookings.search(unitId, buildingId, status, from, to, Pages.like(q),
                Pages.of(page, size, Sort.by("eventDate").and(Sort.by("startTime"))));
        return PageResponse.of(p, BookingResponse::from);
    }

    @Transactional(readOnly = true)
    public BookingResponse get(UUID id) {
        return BookingResponse.from(booking(id));
    }

    @Transactional(readOnly = true)
    public PriceQuote quote(UUID unitId, LocalDate eventDate, LocalDate endDate, LocalTime start, LocalTime end, BigDecimal quantity) {
        Unit u = space(unitId);
        BigDecimal q = quantity(u, eventDate, endDate == null ? eventDate : endDate, start, end, quantity);
        return new PriceQuote(u.getEventPrice(), u.getEventPriceUnit(), q, Money.of(u.getEventPrice().multiply(q)));
    }

    @Transactional
    public BookingResponse create(BookingRequest r, UUID receivedBy) {
        Unit u = space(r.unitId());
        if (u.getStatus() == UnitStatus.MAINTENANCE) {
            throw ApiException.conflict("UNIT_UNDER_MAINTENANCE", u.getUnitNumber() + " is marked under maintenance");
        }
        EventBooking b = new EventBooking();
        b.setUnit(u);
        b.setRenter(customer(r));
        apply(b, r, null);
        b = bookings.save(b);
        Invoice inv = billing.createSimpleInvoice(b.getRenter(), invoiceText(b), b.getPrice(), dueDate(b),
                r.applyTax() == null || r.applyTax(), "Event booking");
        b.setInvoice(inv);
        if (r.payment() != null) {
            LocalDate paidOn = r.payment().paidOn() == null ? LocalDate.now() : r.payment().paidOn();
            billing.payInOrder(java.util.List.of(inv), r.payment().amount(), r.payment().method(), r.payment().reference(),
                    paidOn, "Event booking", receivedBy);
        }
        return BookingResponse.from(b);
    }

    @Transactional
    public BookingResponse update(UUID id, BookingRequest r) {
        EventBooking b = booking(id);
        if (b.getStatus() != BookingStatus.CONFIRMED) {
            throw ApiException.badRequest("BOOKING_CLOSED", "Only confirmed bookings can be changed");
        }
        if (!b.getUnit().getId().equals(r.unitId())) b.setUnit(space(r.unitId()));
        if (r.renterId() != null && !r.renterId().equals(b.getRenter().getId())) b.setRenter(renterService.renter(r.renterId()));
        apply(b, r, id);
        if (b.getInvoice() != null && b.getInvoice().getStatus() != InvoiceStatus.VOID) {
            billing.repriceSimpleInvoice(b.getInvoice(), invoiceText(b), b.getPrice(), dueDate(b), r.applyTax() == null || r.applyTax());
        }
        return BookingResponse.from(b);
    }

    /** Cancels the booking; an unpaid invoice is voided, a paid one is kept for refund handling. */
    @Transactional
    public BookingResponse cancel(UUID id, CancelRequest r) {
        EventBooking b = booking(id);
        if (b.getStatus() == BookingStatus.CANCELLED) throw ApiException.badRequest("ALREADY_CANCELLED", "This booking is already cancelled");
        b.setStatus(BookingStatus.CANCELLED);
        String reason = r == null || r.reason() == null ? "" : r.reason().trim();
        b.setNotes(((b.getNotes() == null ? "" : b.getNotes() + "\n") + "Cancelled " + LocalDate.now() + (reason.isEmpty() ? "" : ": " + reason)).trim());
        Invoice inv = b.getInvoice();
        if (inv != null && inv.getStatus() != InvoiceStatus.VOID && inv.getPaidAmount().signum() == 0) {
            billing.voidInvoice(inv.getId(), "booking cancelled");
        }
        return BookingResponse.from(b);
    }

    @Transactional
    public BookingResponse complete(UUID id) {
        EventBooking b = booking(id);
        if (b.getStatus() != BookingStatus.CONFIRMED) throw ApiException.badRequest("BOOKING_CLOSED", "Only confirmed bookings can be completed");
        b.setStatus(BookingStatus.COMPLETED);
        return BookingResponse.from(b);
    }

    /** Daily: confirmed bookings whose last day has passed are marked completed. */
    @Transactional
    public int completePast(LocalDate today) {
        int n = 0;
        for (EventBooking b : bookings.search(null, null, BookingStatus.CONFIRMED, null, today.minusDays(1), null,
                Pages.of(0, 1000, Sort.by("eventDate"))).getContent()) {
            if (b.getEndDate().isBefore(today)) {
                b.setStatus(BookingStatus.COMPLETED);
                n++;
            }
        }
        return n;
    }

    @Transactional
    public void delete(UUID id) {
        EventBooking b = booking(id);
        if (b.getStatus() != BookingStatus.CANCELLED) throw ApiException.badRequest("BOOKING_ACTIVE", "Cancel the booking before deleting it");
        if (b.getInvoice() != null && b.getInvoice().getPaidAmount().signum() > 0) {
            throw ApiException.badRequest("BOOKING_HAS_PAYMENTS", "This booking has payments and is kept for the records");
        }
        bookings.delete(b);
    }

    // ---------- Helpers ----------

    private void apply(EventBooking b, BookingRequest r, UUID selfId) {
        LocalDate end = r.endDate() == null ? r.eventDate() : r.endDate();
        if (end.isBefore(r.eventDate())) throw ApiException.badRequest("INVALID_DATES", "The last day is before the first day");
        if (ChronoUnit.DAYS.between(r.eventDate(), end) > 60) throw ApiException.badRequest("INVALID_DATES", "A booking can cover at most 60 days");
        if ((r.startTime() == null) != (r.endTime() == null)) {
            throw ApiException.badRequest("INVALID_TIMES", "Enter both the start and end time, or neither");
        }
        if (r.startTime() != null && end.equals(r.eventDate()) && !r.endTime().isAfter(r.startTime())) {
            throw ApiException.badRequest("INVALID_TIMES", "The end time must be after the start time");
        }
        Unit u = b.getUnit();
        if (r.guests() != null && u.getCapacity() != null && r.guests() > u.getCapacity()) {
            throw ApiException.badRequest("OVER_CAPACITY", u.getUnitNumber() + " holds at most " + u.getCapacity() + " guests");
        }
        for (EventBooking other : bookings.findOverlapping(u.getId(), r.eventDate(), end, selfId == null ? new UUID(0, 0) : selfId)) {
            if (!timesAllowSharing(r.eventDate(), end, r.startTime(), r.endTime(), other)) {
                throw ApiException.conflict("SPACE_BOOKED", u.getUnitNumber() + " is already booked on "
                        + Templates.date(other.getEventDate()) + " (" + other.getTitle() + ")");
            }
        }
        BigDecimal qty = quantity(u, r.eventDate(), end, r.startTime(), r.endTime(), r.quantity());
        BigDecimal list = Money.of(u.getEventPrice().multiply(qty));
        b.setEventType(r.eventType());
        b.setTitle(r.title().trim());
        b.setEventDate(r.eventDate());
        b.setEndDate(end);
        b.setStartTime(r.startTime());
        b.setEndTime(r.endTime());
        b.setGuests(r.guests());
        b.setListPrice(list);
        b.setPrice(r.price() == null ? list : Money.of(r.price()));
        b.setNotes(r.notes());
    }

    /** Two bookings on the same single day may share the space if both have times that do not overlap. */
    private static boolean timesAllowSharing(LocalDate start, LocalDate end, LocalTime from, LocalTime to, EventBooking o) {
        boolean sameSingleDay = start.equals(end) && o.getEventDate().equals(o.getEndDate()) && start.equals(o.getEventDate());
        if (!sameSingleDay || from == null || o.getStartTime() == null) return false;
        return !from.isBefore(o.getEndTime()) || !to.isAfter(o.getStartTime());
    }

    private static BigDecimal quantity(Unit u, LocalDate start, LocalDate end, LocalTime from, LocalTime to, BigDecimal given) {
        if (given != null) return given;
        long days = ChronoUnit.DAYS.between(start, end) + 1;
        return switch (u.getEventPriceUnit()) {
            case EVENT -> BigDecimal.ONE;
            case DAY -> BigDecimal.valueOf(days);
            case HALF_DAY -> BigDecimal.valueOf(days);
            case HOUR -> {
                if (from == null) throw ApiException.badRequest("TIMES_REQUIRED", "This space is charged per hour: enter the start and end time");
                long minutes = Duration.between(from, to).toMinutes();
                if (minutes <= 0) minutes += 24 * 60;
                BigDecimal hours = BigDecimal.valueOf(minutes).divide(BigDecimal.valueOf(60), 2, java.math.RoundingMode.UP);
                yield hours.multiply(BigDecimal.valueOf(days));
            }
        };
    }

    private Renter customer(BookingRequest r) {
        if (r.renterId() != null) return renterService.renter(r.renterId());
        if (r.customer() == null) throw ApiException.badRequest("CUSTOMER_REQUIRED", "Choose a customer or enter the new customer's details");
        var existing = renters.findFirstByPhone(platform.phone(r.customer().phone()));
        return existing.orElseGet(() -> renterService.createEntity(r.customer()));
    }

    private static String invoiceText(EventBooking b) {
        String days = b.getEventDate().equals(b.getEndDate()) ? Templates.date(b.getEventDate())
                : Templates.date(b.getEventDate()) + " to " + Templates.date(b.getEndDate());
        return (b.getEventType() == null ? "Event" : b.getEventType()) + ": " + b.getTitle() + " - "
                + b.getUnit().getUnitNumber() + ", " + b.getUnit().getBuilding().getName() + " (" + days + ")";
    }

    private static LocalDate dueDate(EventBooking b) {
        LocalDate today = LocalDate.now();
        return b.getEventDate().isBefore(today) ? today : b.getEventDate();
    }

    private Unit space(UUID id) {
        Unit u = property.unit(id);
        if (u.getKind() != UnitKind.EVENT_SPACE) {
            throw ApiException.badRequest("NOT_EVENT_SPACE", u.getUnitNumber() + " is not an event space");
        }
        return u;
    }

    public EventBooking booking(UUID id) {
        return bookings.findById(id).orElseThrow(() -> ApiException.notFound("Booking"));
    }
}
