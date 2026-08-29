package com.exelynt.booking.service;

import com.exelynt.booking.dto.reservation.ReservationCreateRequest;
import com.exelynt.booking.dto.reservation.ReservationResponse;
import com.exelynt.booking.dto.reservation.ReservationStatusUpdateRequest;
import com.exelynt.booking.dto.reservation.ReservationUpdateRequest;
import com.exelynt.booking.entity.Reservation;
import com.exelynt.booking.entity.ReservationStatus;
import com.exelynt.booking.entity.Resource;
import com.exelynt.booking.entity.User;
import com.exelynt.booking.exception.ForbiddenOperationException;
import com.exelynt.booking.exception.InvalidReservationException;
import com.exelynt.booking.exception.InvalidSortFieldException;
import com.exelynt.booking.exception.ReservationConflictException;
import com.exelynt.booking.exception.ReservationNotFoundException;
import com.exelynt.booking.repository.ReservationRepository;
import com.exelynt.booking.repository.UserRepository;
import com.exelynt.booking.security.AuthenticatedUser;
import com.exelynt.booking.specification.ReservationSpecification;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ReservationService {

    // Only these fields may be used for sorting -- prevents arbitrary property
    // injection into the JPA order-by clause.
    private static final Set<String> ALLOWED_SORT_FIELDS =
            Set.of("id", "price", "startTime", "endTime", "createdAt", "status");

    private static final int MAX_PAGE_SIZE = 100;

    private final ReservationRepository reservationRepository;
    private final UserRepository userRepository;
    private final ResourceService resourceService;

    @Transactional
    public ReservationResponse create(ReservationCreateRequest request, Authentication authentication) {
        User currentUser = resolveCurrentUser(authentication);
        Resource resource = resourceService.getOrThrow(request.getResourceId());

        validateTimeWindow(request.getStartTime(), request.getEndTime());
        assertNoConflict(resource.getId(), request.getStartTime(), request.getEndTime(), null);

        Reservation reservation = Reservation.builder()
                .user(currentUser)
                .resource(resource)
                // Price is taken from the trusted Resource entity on the server,
                // never accepted from the client, so a caller cannot under-pay by
                // spoofing a price in the request body.
                .price(resource.getPrice())
                .startTime(request.getStartTime())
                .endTime(request.getEndTime())
                .status(ReservationStatus.PENDING)
                .build();

        return ReservationResponse.from(reservationRepository.save(reservation));
    }

    @Transactional(readOnly = true)
    public com.exelynt.booking.dto.common.PageResponse<ReservationResponse> search(
            ReservationStatus status,
            BigDecimal minPrice,
            BigDecimal maxPrice,
            int page,
            int size,
            String sort,
            Authentication authentication) {

        validatePagination(page, size);
        Pageable pageable = PageRequest.of(page, size, resolveSort(sort));

        boolean isAdmin = isAdmin(authentication);
        Long ownerId = isAdmin ? null : resolveCurrentUser(authentication).getId();

        Specification<Reservation> spec = Specification.where(ReservationSpecification.ownedByUser(ownerId))
                .and(ReservationSpecification.hasStatus(status))
                .and(ReservationSpecification.minPrice(minPrice))
                .and(ReservationSpecification.maxPrice(maxPrice));

        Page<ReservationResponse> result = reservationRepository.findAll(spec, pageable)
                .map(ReservationResponse::from);

        return com.exelynt.booking.dto.common.PageResponse.from(result);
    }

    @Transactional(readOnly = true)
    public ReservationResponse findById(Long id, Authentication authentication) {
        Reservation reservation = getOrThrow(id);
        assertOwnershipOrAdmin(reservation, authentication);
        return ReservationResponse.from(reservation);
    }

    // Full update: ADMIN only (enforced at controller/security level too).
    @Transactional
    public ReservationResponse update(Long id, ReservationUpdateRequest request) {
        Reservation reservation = getOrThrow(id);
        Resource resource = resourceService.getOrThrow(request.getResourceId());

        validateTimeWindow(request.getStartTime(), request.getEndTime());
        assertNoConflict(resource.getId(), request.getStartTime(), request.getEndTime(), reservation.getId());

        reservation.setResource(resource);
        reservation.setStartTime(request.getStartTime());
        reservation.setEndTime(request.getEndTime());
        reservation.setStatus(request.getStatus());
        // Re-snapshot price from the (possibly new) resource.
        reservation.setPrice(resource.getPrice());

        return ReservationResponse.from(reservationRepository.save(reservation));
    }

    // Status-only update: USER may cancel their own reservation; ADMIN may set any status.
    @Transactional
    public ReservationResponse updateStatus(Long id, ReservationStatusUpdateRequest request, Authentication authentication) {
        Reservation reservation = getOrThrow(id);
        boolean isAdmin = isAdmin(authentication);

        if (!isAdmin) {
            assertOwnershipOrAdmin(reservation, authentication);
            if (request.getStatus() != ReservationStatus.CANCELLED) {
                throw new ForbiddenOperationException("Users may only cancel their own reservations");
            }
        }

        reservation.setStatus(request.getStatus());
        return ReservationResponse.from(reservationRepository.save(reservation));
    }

    @Transactional
    public void delete(Long id) {
        if (!reservationRepository.existsById(id)) {
            throw new ReservationNotFoundException("Reservation not found with id: " + id);
        }
        reservationRepository.deleteById(id);
    }

    // ---- helpers -------------------------------------------------------

    private void validateTimeWindow(java.time.LocalDateTime start, java.time.LocalDateTime end) {
        if (!start.isBefore(end)) {
            throw new InvalidReservationException("startTime must be strictly before endTime");
        }
    }

    private void assertNoConflict(Long resourceId, java.time.LocalDateTime start, java.time.LocalDateTime end, Long excludeReservationId) {
        // CANCELLED reservations are intentionally ignored when checking for
        // overlaps -- a cancelled booking frees up the resource for that window.
        List<Reservation> overlapping = reservationRepository.findOverlapping(
                resourceId, start, end, ReservationStatus.CANCELLED, excludeReservationId);
        if (!overlapping.isEmpty()) {
            throw new ReservationConflictException(
                    "The resource is already booked for an overlapping time window");
        }
    }

    private void validatePagination(int page, int size) {
        if (page < 0) {
            throw new IllegalArgumentException("page must be zero or greater");
        }
        if (size <= 0 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("size must be between 1 and " + MAX_PAGE_SIZE);
        }
    }

    private Sort resolveSort(String sort) {
        if (sort == null || sort.isBlank()) {
            return Sort.by(Sort.Direction.DESC, "createdAt");
        }
        String[] parts = sort.split(",");
        String field = parts[0].trim();
        if (!ALLOWED_SORT_FIELDS.contains(field)) {
            throw new InvalidSortFieldException(
                    "Invalid sort field '" + field + "'. Allowed fields: " + ALLOWED_SORT_FIELDS);
        }
        Sort.Direction direction = (parts.length > 1 && parts[1].trim().equalsIgnoreCase("desc"))
                ? Sort.Direction.DESC : Sort.Direction.ASC;
        return Sort.by(direction, field);
    }

    private Reservation getOrThrow(Long id) {
        return reservationRepository.findById(id)
                .orElseThrow(() -> new ReservationNotFoundException("Reservation not found with id: " + id));
    }

    private void assertOwnershipOrAdmin(Reservation reservation, Authentication authentication) {
        if (isAdmin(authentication)) {
            return;
        }
        User currentUser = resolveCurrentUser(authentication);
        if (!reservation.getUser().getId().equals(currentUser.getId())) {
            // Deliberately thrown as "not found" semantics via 403 here; controller
            // maps ForbiddenOperationException to 403. We do not leak whether the
            // reservation exists for another user beyond what's necessary.
            throw new ForbiddenOperationException("You do not have access to this reservation");
        }
    }

    private boolean isAdmin(Authentication authentication) {
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch("ROLE_ADMIN"::equals);
    }

    private User resolveCurrentUser(Authentication authentication) {
        AuthenticatedUser principal = (AuthenticatedUser) authentication.getPrincipal();
        // Re-fetch from DB (rather than trusting only the JWT-derived principal)
        // to guarantee we operate on live, managed entity state.
        return userRepository.findById(principal.getId())
                .orElseThrow(() -> new ReservationNotFoundException("Authenticated user no longer exists"));
    }
}
