package com.exelynt.booking.controller;

import com.exelynt.booking.dto.common.PageResponse;
import com.exelynt.booking.dto.reservation.ReservationCreateRequest;
import com.exelynt.booking.dto.reservation.ReservationResponse;
import com.exelynt.booking.dto.reservation.ReservationStatusUpdateRequest;
import com.exelynt.booking.dto.reservation.ReservationUpdateRequest;
import com.exelynt.booking.entity.ReservationStatus;
import com.exelynt.booking.service.ReservationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/reservations")
@RequiredArgsConstructor
@Tag(name = "Reservations", description = "Reservation booking, filtering, pagination and ownership-scoped access")
@SecurityRequirement(name = "bearerAuth")
public class ReservationController {

    private final ReservationService reservationService;

    @PostMapping
    @PreAuthorize("hasAnyRole('USER','ADMIN')")
    @Operation(summary = "Create a reservation. The owner is always the authenticated user (from the JWT).")
    public ResponseEntity<ReservationResponse> create(
            @Valid @RequestBody ReservationCreateRequest request,
            Authentication authentication) {
        return ResponseEntity.status(HttpStatus.CREATED).body(reservationService.create(request, authentication));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('USER','ADMIN')")
    @Operation(summary = "List reservations. USER sees only their own; ADMIN sees all. Supports filtering, pagination and sorting.")
    public ResponseEntity<PageResponse<ReservationResponse>> search(
            @Parameter(description = "Filter by status") @RequestParam(required = false) ReservationStatus status,
            @Parameter(description = "Filter by minimum price") @RequestParam(required = false) BigDecimal minPrice,
            @Parameter(description = "Filter by maximum price") @RequestParam(required = false) BigDecimal maxPrice,
            @Parameter(description = "Zero-based page index") @RequestParam(defaultValue = "0") int page,
            @Parameter(description = "Page size (1-100)") @RequestParam(defaultValue = "10") int size,
            @Parameter(description = "Sort as field,direction e.g. price,desc. Allowed fields: id, price, startTime, endTime, createdAt, status")
            @RequestParam(required = false) String sort,
            Authentication authentication) {
        return ResponseEntity.ok(reservationService.search(status, minPrice, maxPrice, page, size, sort, authentication));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('USER','ADMIN')")
    @Operation(summary = "Get a single reservation. USER may only fetch their own; ADMIN may fetch any.")
    public ResponseEntity<ReservationResponse> findById(@PathVariable Long id, Authentication authentication) {
        return ResponseEntity.ok(reservationService.findById(id, authentication));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Fully update a reservation (ADMIN only)")
    public ResponseEntity<ReservationResponse> update(@PathVariable Long id, @Valid @RequestBody ReservationUpdateRequest request) {
        return ResponseEntity.ok(reservationService.update(id, request));
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('USER','ADMIN')")
    @Operation(summary = "Update reservation status. USER may only cancel their own reservation; ADMIN may set any status on any reservation.")
    public ResponseEntity<ReservationResponse> updateStatus(
            @PathVariable Long id,
            @Valid @RequestBody ReservationStatusUpdateRequest request,
            Authentication authentication) {
        return ResponseEntity.ok(reservationService.updateStatus(id, request, authentication));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Delete a reservation (ADMIN only)")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        reservationService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
