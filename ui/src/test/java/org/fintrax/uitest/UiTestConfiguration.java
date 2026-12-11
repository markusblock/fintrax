package org.fintrax.uitest;

import org.fintrax.service.BackupService;
import org.fintrax.service.InMemoryPersistence;
import org.fintrax.service.PersistenceService;
import org.fintrax.service.ServiceConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.FilterType;
import org.springframework.context.annotation.ComponentScan.Filter;

@Configuration(proxyBeanMethods = false)
@ComponentScan(basePackageClasses = ServiceConfiguration.class,
        excludeFilters = @Filter(type = FilterType.ASSIGNABLE_TYPE,
                classes = {ServiceConfiguration.class, BackupService.class}))
public class UiTestConfiguration {
    @Bean(destroyMethod = "shutdown")
    PersistenceService persistenceService() {
        return new InMemoryPersistence();
    }
}
