package com.dharti360.api.payment.repository;

import com.dharti360.api.payment.model.PaymentEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentEventRepository extends JpaRepository<PaymentEvent, Long> {
    boolean existsByProviderAndEventId(String provider, String eventId);
}
