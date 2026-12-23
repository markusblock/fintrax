package org.fintrax.fintx;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.nio.file.Path;

@Configuration(proxyBeanMethods = false)
public class FintxConfiguration {
    @Bean
    @ConditionalOnProperty(name = "fintrax.demo", havingValue = "false", matchIfMissing = true)
    BankingProtocol bankingProtocol() {
        return new FinTsAdapter();
    }

    @Bean
    @ConditionalOnProperty(name = "fintrax.demo", havingValue = "true")
    BankingProtocol demoBankingProtocol() {
        return new DemoBankingProtocol();
    }

    @Bean
    PinStorage pinStorage(@Qualifier("storagePath") Path storagePath) {
        return new PinStorage(storagePath);
    }
}
