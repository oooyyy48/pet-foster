package com.pawneighbors.foster.notification.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.notification.dto.NotificationResponse;
import com.pawneighbors.foster.notification.mapper.NotificationMapper;
import org.springframework.stereotype.Service;
import org.springframework.context.ApplicationEventPublisher;
import com.pawneighbors.foster.chat.ChatEvents;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {
    private final NotificationMapper notifications;

    private final ApplicationEventPublisher events;
    public NotificationService(NotificationMapper notifications, ApplicationEventPublisher events) {
        this.events = events;
        this.notifications = notifications;
    }

    public PageResult<NotificationResponse> list(long account, long page, long size, boolean unreadOnly,String category) {
        var result = notifications.list(new Page<>(page, size), account, unreadOnly,category);
        return new PageResult<>(result.getRecords().stream().map(NotificationMapper.Row::toResponse).toList(),
                result.getTotal(), page, size);
    }

    public long unread(long account) {
        return notifications.unread(account);
    }

    @Transactional
    public NotificationResponse read(long account, long id) {
        if (notifications.read(id, account)>0) events.publishEvent(new ChatEvents.Notice(account,"NOTIFICATION_READ"));
        var row = notifications.find(id, account);
        if (row == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return row.toResponse();
    }

    @Transactional
    public int readAll(long account) {
        int count=notifications.readAll(account);
        if (count>0) events.publishEvent(new ChatEvents.Notice(account,"NOTIFICATION_READ"));
        return count;
    }
}
