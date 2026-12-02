package com.example.demo.service.exchange;

import com.example.demo.model.enums.ExchangeType;
import com.example.demo.service.exception.BusinessRuleException;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Registry resolving the ExchangeClient implementation by ExchangeType.
 */
@Component
public class ExchangeClientRegistry {

    private final Map<ExchangeType, ExchangeClient> clients = new EnumMap<>(ExchangeType.class);

    public ExchangeClientRegistry(List<ExchangeClient> exchangeClients) {
        for (ExchangeClient client : exchangeClients) {
            clients.put(client.getExchangeType(), client);
        }
    }

    public ExchangeClient getClient(ExchangeType exchangeType) {
        ExchangeClient client = clients.get(exchangeType);
        if (client == null) {
            throw new BusinessRuleException("Unsupported exchange: " + exchangeType);
        }
        return client;
    }
}
