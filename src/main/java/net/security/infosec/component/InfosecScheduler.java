package net.security.infosec.component;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.security.infosec.services.LdapSyncService;
import net.security.infosec.services.VaultService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.scheduler.enabled", havingValue = "true", matchIfMissing = true)
public class InfosecScheduler {
    private final LdapSyncService ldapSyncService;
    private final VaultService vaultService;

    @Scheduled(cron = "0 0 * * * *")
    public void scheduleLdapSync() {
        ldapSyncService.scheduledSync();
    }

    @Scheduled(cron = "0 0 3 * * *")
    public void scheduleDeleteExpiredEcp() {
        vaultService.deleteExpired().subscribe(
                null,
                e -> log.error("Ошибка автоудаления истёкших ЭЦП", e)
        );
    }
}
