package com.pawneighbors.foster.notification.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.notification.dto.NotificationResponse;
import com.pawneighbors.foster.notification.mapper.NotificationMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {
    private final NotificationMapper notifications;

    public NotificationService(NotificationMapper notifications) {
        this.notifications = notifications;
    }

    public PageResult<NotificationResponse> list(long account, long page, long size, boolean unreadOnly) {
        var result = notifications.list(new Page<>(page, size), account, unreadOnly);
        return new PageResult<>(result.getRecords().stream().map(NotificationMapper.Row::toResponse).toList(),
                result.getTotal(), page, size);
    }

    public long unread(long account) {
        return notifications.unread(account);
    }

    @Transactional
    public NotificationResponse read(long account, long id) {
        notifications.read(id, account);
        var row = notifications.find(id, account);
        if (row == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return row.toResponse();
    }
}
