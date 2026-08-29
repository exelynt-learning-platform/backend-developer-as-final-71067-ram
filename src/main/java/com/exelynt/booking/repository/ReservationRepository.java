package com.exelynt.booking.repository;

import com.exelynt.booking.entity.Reservation;
import com.exelynt.booking.entity.ReservationStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.LocalDateTime;
import java.util.List;

public interface ReservationRepository extends JpaRepository<Reservation, Long>,
        JpaSpecificationExecutor<Reservation> {

    // Used for overlap/conflict checking: any reservation on the same resource
    // whose [startTime, endTime) overlaps the requested window, excluding a given
    // set of statuses (e.g. CANCELLED reservations do not block new bookings).
    @org.springframework.data.jpa.repository.Query(
        "select r from Reservation r " +
        "where r.resource.id = :resourceId " +
        "and r.status <> :excludedStatus " +
        "and r.startTime < :endTime and r.endTime > :startTime " +
        "and (:excludeReservationId is null or r.id <> :excludeReservationId)"
    )
    List<Reservation> findOverlapping(
            @org.springframework.data.repository.query.Param("resourceId") Long resourceId,
            @org.springframework.data.repository.query.Param("startTime") LocalDateTime startTime,
            @org.springframework.data.repository.query.Param("endTime") LocalDateTime endTime,
            @org.springframework.data.repository.query.Param("excludedStatus") ReservationStatus excludedStatus,
            @org.springframework.data.repository.query.Param("excludeReservationId") Long excludeReservationId
    );
}
