package com.exelynt.booking.dto.reservation;

import com.exelynt.booking.entity.ReservationStatus;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Used by ADMIN to fully manage a reservation (resource, time window, status).
 */
@Getter
@Setter
public class ReservationUpdateRequest {

    @NotNull(message = "resourceId is required")
    private Long resourceId;

    @NotNull(message = "startTime is required")
    private LocalDateTime startTime;

    @NotNull(message = "endTime is required")
    private LocalDateTime endTime;

    @NotNull(message = "status is required")
    private ReservationStatus status;
}
