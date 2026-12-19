package com.dharti360.api.payment.gateway;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import java.util.*;

/** All providers by name, and the one farmers pay online with (dharti.payments.provider, default SANDBOX). */
@Component
public class Gateways {
    private final Map<String, PaymentGateway> byName = new HashMap<>();
    private final PaymentGateway online;

    public Gateways(List<PaymentGateway> all, RazorpayGateway razorpay,
                    @Value("${dharti.payments.provider:SANDBOX}") String provider) {
        for (PaymentGateway g : all) byName.put(g.name(), g);
        this.online = byName.get(provider.toUpperCase(Locale.ROOT));
        if (online == null) throw new IllegalStateException("Unknown payment provider " + provider);
        if (online == razorpay && !razorpay.configured()) {
            throw new IllegalStateException("dharti.payments.provider=RAZORPAY but the Razorpay keys are not set.");
        }
    }

    public PaymentGateway online() { return online; }

    public Optional<PaymentGateway> byName(String name) {
        return Optional.ofNullable(name == null ? null : byName.get(name.toUpperCase(Locale.ROOT)));
    }
}
