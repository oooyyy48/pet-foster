package com.pawneighbors.foster.booking.service;

import com.pawneighbors.foster.booking.entity.FosterOrder;
import com.pawneighbors.foster.booking.mapper.OrderHoldMapper;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.common.model.StayRange;
import com.pawneighbors.foster.institution.entity.CapacityDayEntity;
import com.pawneighbors.foster.institution.mapper.ServiceCapacityDayMapper;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class OrderCapacityService {
    private final ServiceCapacityDayMapper days;
    private final OrderHoldMapper holds;

    public OrderCapacityService(ServiceCapacityDayMapper days, OrderHoldMapper holds) {
        this.days = days;
        this.holds = holds;
    }

    public List<CapacityDayEntity> lockAvailable(long service, StayRange range) {
        var rows = days.lockRange(service, range);
        if (rows.size() != range.nights() || rows.stream().anyMatch(day -> day.reserved() >= day.capacity())) {
            throw new BusinessException(ErrorCode.NO_AVAILABILITY);
        }
        return rows;
    }

    public void hold(long orderId, List<CapacityDayEntity> available) {
        for (var day : available) {
            if (days.hold(day.id()) != 1) {
                throw new BusinessException(ErrorCode.NO_AVAILABILITY);
            }
            holds.insert(orderId, day.id());
        }
    }

    public void release(FosterOrder order) {
        settle(order, null, null);
    }

    public void settleStay(FosterOrder order, LocalDateTime checkedOutAt) {
        var zone = ZoneId.of(order.stayTimeZone());
        var checkIn = order.checkedInAt().atOffset(ZoneOffset.UTC).atZoneSameInstant(zone).toLocalDate();
        var checkOut = checkedOutAt.atOffset(ZoneOffset.UTC).atZoneSameInstant(zone).toLocalDate();
        settle(order, checkIn, checkOut);
    }

    private void settle(FosterOrder order, LocalDate actualCheckIn, LocalDate actualCheckOut) {
        var held = holds.held(order.id());
        for (var day : held) {
            boolean consumed = actualCheckIn != null && !day.stayDate().isBefore(actualCheckIn)
                    && !day.stayDate().isAfter(actualCheckOut);
            if (!consumed && days.release(day.dayId()) != 1) {
                throw new IllegalStateException("Held capacity is missing its reserved count");
            }
            if (holds.settle(order.id(), day.dayId(), consumed ? "CONSUMED" : "RELEASED") != 1) {
                throw new IllegalStateException("Held capacity changed while settling the order");
            }
        }
    }
}
