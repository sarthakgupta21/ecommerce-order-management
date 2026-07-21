package com.example.ecommerce.order.event;

/** Published after a checkout transaction commits; listeners re-fetch by id rather than carrying detached entities across threads. */
public record OrderPlacedEvent(Long orderId) {
}
