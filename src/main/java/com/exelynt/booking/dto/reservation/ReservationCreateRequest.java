package com.exelynt.booking.dto.reservation;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDateTime;

/**
 * Note: no userId field on purpose. The reservation owner is always resolved
 * from the authenticated JWT/SecurityContext on the server side, never from
 * client input, to prevent IDOR-style identity spoofing.
 */
@Getter
@Setter
public class ReservationCreateRequest {

    @NotNull(message = "resourceId is required")
    private Long resourceId;

    @NotNull(message = "startTime is required")
    @Future(message = "startTime must be in the future")
    private LocalDateTime startTime;

    @NotNull(message = "endTime is required")
    @Future(message = "endTime must be in the future")
    private LocalDateTime endTime;
}
