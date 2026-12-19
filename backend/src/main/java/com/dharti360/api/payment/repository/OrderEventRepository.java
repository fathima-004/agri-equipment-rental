package com.dharti360.api.payment.repository;

import com.dharti360.api.payment.model.OrderEvent;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface OrderEventRepository extends JpaRepository<OrderEvent, Long> {
    List<OrderEvent> findByOrderIdInOrderByHappenedAtAscIdAsc(Collection<Long> orderIds);
}
