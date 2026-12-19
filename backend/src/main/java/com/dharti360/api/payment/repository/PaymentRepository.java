package com.dharti360.api.payment.repository;

import com.dharti360.api.payment.model.Payment;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;

public interface PaymentRepository extends JpaRepository<Payment, UUID> {
    /** SELECT ... FOR UPDATE: webhook, client confirm and the expiry job serialize on the payment row. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Payment p where p.id = :id")
    Optional<Payment> lock(@Param("id") UUID id);
    Optional<Payment> findByProviderAndProviderOrderId(String provider, String providerOrderId);
    Optional<Payment> findByIdempotencyKey(String idempotencyKey);
    List<Payment> findByOrderIdOrderByInstalmentNo(Long orderId);
    List<Payment> findByOrderIdInOrderByCreatedAtDescInstalmentNoAsc(Collection<Long> orderIds);
    List<Payment> findTop300ByOrderByUpdatedAtDesc();
}
