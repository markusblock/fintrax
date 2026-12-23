package org.fintrax.store;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.ComponentScan;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

import java.nio.file.Path;

@Slf4j
@Configuration(proxyBeanMethods = false)
@ComponentScan(basePackageClasses = StoreConfiguration.class)
public class StoreConfiguration {
    @Bean
    FintraxProperties fintraxProperties(Environment environment) {
        String configurationFile = environment.getProperty("fintrax.config.path", FintraxProperties.DEFAULT_FILE);
        return new FintraxProperties(Path.of(configurationFile),
                environment.getProperty("fintrax.storage.path"), environment.getProperty("fintrax.backup.path"),
                environment.getProperty("fintrax.demo", Boolean.class, false));
    }

    @Bean
    Path storagePath(FintraxProperties properties) {
        return StoragePathResolver.resolve(properties.storagePath().toString());
    }

    /** Delegates to ServiceConfiguration which provides the PersistenceService adaptation. */
}
