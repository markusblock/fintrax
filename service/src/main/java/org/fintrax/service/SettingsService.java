package org.fintrax.service;

import org.fintrax.model.AppSetting;
import org.fintrax.store.FintraxProperties;
import org.springframework.stereotype.Service;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

@Service
public class SettingsService {
    public static final String LANGUAGE_KEY = "language";
    public static final String THEME_KEY = "theme";
    public static final String DEFAULT_LANGUAGE = "de";
    public static final String DEFAULT_THEME = "light";

    private final PersistenceService persistence;
    private final FintraxProperties fintraxProperties;

    public SettingsService(PersistenceService persistence, FintraxProperties fintraxProperties) {
        this.persistence = persistence;
        this.fintraxProperties = Objects.requireNonNull(fintraxProperties);
    }

    public String getLanguage() {
        String value = getSettingValue(LANGUAGE_KEY);
        return isSupportedLanguage(value) ? value : DEFAULT_LANGUAGE;
    }

    public String getTheme() {
        String value = getSettingValue(THEME_KEY);
        return isSupportedTheme(value) ? value : DEFAULT_THEME;
    }

    public void saveLanguage(String language) {
        if (!isSupportedLanguage(language)) {
            throw new IllegalArgumentException("Unsupported language: " + language);
        }
        saveSettingValue(LANGUAGE_KEY, language);
    }

    public void saveTheme(String theme) {
        if (!isSupportedTheme(theme)) {
            throw new IllegalArgumentException("Unsupported theme: " + theme);
        }
        saveSettingValue(THEME_KEY, theme);
    }

    public Locale getLocale() {
        return Locale.forLanguageTag(getLanguage());
    }

    public Path getBackupDestination() {
        return fintraxProperties.configuredDestination();
    }

    public Path getStoragePath() {
        return fintraxProperties.configuredStoragePath();
    }

    public boolean isDemoMode() {
        return fintraxProperties.isDemoMode();
    }

    public Optional<String> getBackupWarning() {
        return fintraxProperties.startupWarning();
    }

    public void saveBackupDestination(Path destination) {
        fintraxProperties.saveDestination(destination);
    }

    public void saveStoragePath(Path path) {
        fintraxProperties.saveStoragePath(path);
    }

    public String getSettingValue(String key) {
        AppSetting setting = persistence.root().getSettings().get(key);
        return setting == null ? null : setting.getValue();
    }

    public void saveSettingValue(String key, String value) {
        AppSetting setting = persistence.root().getSettings().computeIfAbsent(
                key, ignored -> AppSetting.builder().key(key).build());
        setting.setValue(value);
        persistence.save(setting);
        persistence.save(persistence.root().getSettings());
    }

    private boolean isSupportedLanguage(String language) {
        return DEFAULT_LANGUAGE.equals(language) || "en".equals(language);
    }

    private boolean isSupportedTheme(String theme) {
        return DEFAULT_THEME.equals(theme) || "dark".equals(theme);
    }

}
