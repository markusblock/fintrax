package org.fintrax.service;

import lombok.extern.slf4j.Slf4j;
import org.fintrax.store.FintraxProperties;
import org.fintrax.store.StoreManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;

import java.nio.file.Path;

@Slf4j
@Configuration(proxyBeanMethods = false)
@ComponentScan(basePackageClasses = ServiceConfiguration.class)
public class ServiceConfiguration {
    @Bean(destroyMethod = "")
    StoreManager storeManager(Path storagePath, FintraxProperties fintraxProperties) {
        if (!fintraxProperties.isAvailable()) {
            log.warn("Automatic backups are unavailable: {}",
                    fintraxProperties.startupWarning().orElse("unknown error"));
            return new StoreManager(storagePath);
        }
        try {
            return new StoreManager(storagePath, fintraxProperties.continuousBackupDirectory());
        } catch (StoreManager.ContinuousBackupStartException exception) {
            String warning = "Unable to start continuous backup: " + exception.getMessage();
            fintraxProperties.disableForSession(warning);
            log.warn("{}; starting active store without backup", warning, exception);
            return new StoreManager(storagePath);
        }
    }

    @Bean(destroyMethod = "shutdown")
    PersistenceService persistenceService(StoreManager storeManager) {
        return new ProductionPersistence(storeManager);
    }
}
