package net.security.infosec.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.security.infosec.repositories.AppSettingsRepository;
import org.springframework.ldap.core.LdapTemplate;
import org.springframework.ldap.core.support.LdapContextSource;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;
import javax.naming.Context;

/**
 * Создаёт LdapTemplate динамически из настроек БД.
 * Не падает при старте если LDAP недоступен.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DynamicLdapTemplate {

    private final AppSettingsService appSettingsService;
    private final AppSettingsRepository appSettingsRepository;
    private final LdapPasswordCrypto crypto;

    /**
     * Создаёт LdapTemplate на основе настроек из БД.
     * Возвращает null если настройки неполные.
     */
    public LdapTemplate createTemplate() {
        Map<String, String> config = appSettingsService.getLdapConfig().block();
        if (config == null) return null;

        String enabled = config.getOrDefault("ldap.sync.enabled", "false");
        if (!"true".equalsIgnoreCase(enabled)) return null;

        String url = config.getOrDefault("ldap.url", "");
        String base = config.getOrDefault("ldap.base", "");
        String bindDn = config.getOrDefault("ldap.bind.dn", "");
        // Пароль читаем напрямую из БД (getLdapConfig его маскирует)
        String encryptedPass = appSettingsRepository.findByKey("ldap.bind.pass")
            .map(settings -> settings.getValue()).defaultIfEmpty("").block();
        String bindPass = crypto.decrypt(encryptedPass != null ? encryptedPass : "");

        if (url.isBlank() || base.isBlank()) {
            log.warn("LDAP настройки неполные: url={}, base={}", url, base);
            return null;
        }

        log.info("Создаю LdapContextSource: url={}, base={}, bindDn={}", url, base, bindDn);
        LdapContextSource contextSource = new LdapContextSource();
        contextSource.setUrl(url);
        contextSource.setBase(base);
        if (!bindDn.isBlank() && !bindPass.isBlank()) {
            contextSource.setUserDn(bindDn);
            contextSource.setPassword(bindPass);
        } else {
            log.warn("LDAP bind DN/пароль не заданы — используется анонимный поиск");
        }
        contextSource.setBaseEnvironmentProperties(ldapEnvironment());
        try {
            contextSource.afterPropertiesSet();
            log.info("LdapContextSource создан успешно");
            return new LdapTemplate(contextSource);
        } catch (Exception e) {
            log.error("Не удалось создать LdapTemplate: {}", e.getMessage(), e);
            return null;
        }
    }

    /**
     * Контекст для bind под конкретным пользователем (проверка пароля AD).
     */
    public LdapContextSource createUserContextSource(String userDn, String password) {
        Map<String, String> config = appSettingsService.getLdapConfig().block();
        if (config == null || config.getOrDefault("ldap.url", "").isBlank()) {
            throw new IllegalStateException("LDAP не настроен");
        }
        LdapContextSource contextSource = new LdapContextSource();
        contextSource.setUrl(config.get("ldap.url"));
        contextSource.setBase(config.getOrDefault("ldap.base", ""));
        contextSource.setUserDn(userDn);
        contextSource.setPassword(password);
        contextSource.setPooled(false);
        contextSource.setBaseEnvironmentProperties(ldapEnvironment());
        contextSource.afterPropertiesSet();
        return contextSource;
    }

    public boolean isEnabled() {
        Map<String, String> config = appSettingsService.getLdapConfig().block();
        return config != null && "true".equalsIgnoreCase(config.getOrDefault("ldap.sync.enabled", "false"));
    }

    private Map<String, Object> ldapEnvironment() {
        Map<String, Object> env = new HashMap<>();
        env.put("com.sun.jndi.ldap.connect.timeout", "3000");
        env.put("com.sun.jndi.ldap.read.timeout", "5000");
        env.put(Context.REFERRAL, "ignore");
        return env;
    }

    /**
     * Проверяет соединение с LDAP, возвращает null если OK, или сообщение об ошибке.
     */
    public String testConnection() {
        LdapTemplate template = createTemplate();
        if (template == null) return "Не удалось создать подключение — проверьте настройки";
        try {
            // Реальный поиск — проверяет что base DN существует
            template.search("", "(objectClass=*)", (org.springframework.ldap.core.AttributesMapper<Object>) attrs -> null);
            return null; // OK
        } catch (Exception e) {
            log.warn("LDAP test failed: {}", e.getMessage(), e);
            return e.getMessage();
        }
    }
}
