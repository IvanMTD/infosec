package net.security.infosec.controllers.web;

import lombok.RequiredArgsConstructor;
import net.security.infosec.services.AccountMergeAuditService;
import net.security.infosec.services.AuditService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.reactive.result.view.Rendering;
import reactor.core.publisher.Mono;

import java.time.LocalDate;
import java.util.List;

@Controller
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AuditController {

    private final AuditService auditService;
    private final AccountMergeAuditService accountMergeAuditService;

    @GetMapping("/audit")
    @PreAuthorize("hasRole('ADMIN')")
    public Mono<Rendering> auditPage(
            @RequestParam(name = "from", required = false) String from,
            @RequestParam(name = "to", required = false) String to,
            @RequestParam(name = "type", required = false) String type,
            @RequestParam(name = "q", required = false) String q,
            @RequestParam(name = "success", required = false) String success,
            @RequestParam(name = "page", defaultValue = "0") int page,
            @RequestParam(name = "size", defaultValue = "50") int size) {

        LocalDate fromDate = parseDate(from);
        LocalDate toDate = parseDate(to);
        Boolean successValue = parseSuccess(success);

        return Mono.zip(
                        auditService.search(fromDate, toDate, type, q, successValue, page, size),
                        accountMergeAuditService.unresolved().collectList(),
                        accountMergeAuditService.history().collectList())
                .map(tuple -> Rendering.view("template")
                        .modelAttribute("title", "Аудит")
                        .modelAttribute("index", "audit-page")
                        .modelAttribute("auditPage", tuple.getT1())
                        .modelAttribute("from", from)
                        .modelAttribute("to", to)
                        .modelAttribute("type", type == null ? "" : type)
                        .modelAttribute("q", q == null ? "" : q)
                        .modelAttribute("success", success == null ? "" : success)
                        .modelAttribute("eventTypes", List.of("AUTH", "ACTION"))
                        .modelAttribute("mergeAudits", tuple.getT2())
                        .modelAttribute("mergeAuditHistory", tuple.getT3())
                        .build());
    }

    private LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return LocalDate.parse(value);
        } catch (Exception e) {
            return null;
        }
    }

    private Boolean parseSuccess(String value) {
        if ("true".equalsIgnoreCase(value)) return true;
        if ("false".equalsIgnoreCase(value)) return false;
        return null;
    }
}
