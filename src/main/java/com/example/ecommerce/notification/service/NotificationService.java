package com.example.ecommerce.notification.service;

import com.example.ecommerce.notification.model.Notification;
import com.example.ecommerce.notification.model.NotificationStatus;
import com.example.ecommerce.notification.repo.NotificationRepository;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Stands in for a real email/SMS/push provider - logs and persists a record instead of sending anything. */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notificationRepository;

    public NotificationService(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    @Transactional
    public void send(Long customerId, Long orderId, String type, String payload) {
        Notification notification = notificationRepository.save(Notification.builder()
                .customerId(customerId)
                .orderId(orderId)
                .type(type)
                .payload(payload)
                .status(NotificationStatus.SENT)
                .build());
        log.info("Notification [{}] sent to customer {} for order {}: {}",
                notification.getType(), customerId, orderId, payload);
    }
}
