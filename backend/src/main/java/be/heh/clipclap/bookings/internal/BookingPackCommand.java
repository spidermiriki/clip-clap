package be.heh.clipclap.bookings.internal;

import java.util.List;
import java.util.Set;

/** Corps de création d'un pack : une prestation, plusieurs créneaux, des options communes (#41). */
record BookingPackCommand(Long offeringId, List<Long> slotIds, Set<Long> optionIds) {}
