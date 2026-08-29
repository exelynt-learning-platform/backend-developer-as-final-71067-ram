package com.exelynt.booking.dto.reservation;

import com.exelynt.booking.entity.ReservationStatus;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/**
 * Lightweight request used for status-only transitions, e.g. a USER cancelling
 * their own PENDING reservation.
 */
@Getter
@Setter
public class ReservationStatusUpdateRequest {

    @NotNull(message = "status is required")
    private ReservationStatus status;
}
