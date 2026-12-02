package net.security.infosec.controllers.web;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.security.infosec.models.dto.VaultFile;
import net.security.infosec.models.entity.Implementer;
import net.security.infosec.services.VaultService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.reactive.result.view.Rendering;
import org.springframework.web.util.UriComponentsBuilder;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.NoSuchElementException;
import java.util.UUID;

@Slf4j
@Controller
@RequiredArgsConstructor
@RequestMapping("/vault")
public class VaultController {
    private final VaultService vaultService;

    @GetMapping
    @PreAuthorize("@securityCheck.canAccessVault(principal)")
    public Mono<Rendering> vaultPage(@RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "12") int size,
                                     @RequestParam(defaultValue = "fullName") String sort,
                                     @AuthenticationPrincipal Implementer user) {
        return vaultService.getPage(page, size, sort, user)
                .map(vaultPage -> Rendering.view("template")
                        .modelAttribute("title", "Хранилище ЭЦП")
                        .modelAttribute("index", "vault-page")
                        .modelAttribute("certificates", vaultPage.getContent())
                        .modelAttribute("page", vaultPage.getPage())
                        .modelAttribute("totalPages", vaultPage.getTotalPages())
                        .modelAttribute("sort", sort)
                        .build());
    }

    @PostMapping("/add")
    @PreAuthorize("@securityCheck.canAccessVault(principal)")
    public Mono<Rendering> add(@RequestPart(value = "privateKey", required = false) FilePart privateKey,
                               @RequestPart(value = "publicKey", required = false) FilePart publicKey,
                               @AuthenticationPrincipal Implementer user) {
        return vaultService.create(privateKey, publicKey, user.getOrgUnitId())
                .thenReturn(Rendering.redirectTo("/vault").build());
    }

    @PostMapping("/update/{id}")
    @PreAuthorize("@securityCheck.canAccessVault(principal)")
    public Mono<Rendering> update(@PathVariable UUID id,
                                  @RequestPart(value = "privateKey", required = false) FilePart privateKey,
                                  @RequestPart(value = "publicKey", required = false) FilePart publicKey,
                                  @AuthenticationPrincipal Implementer user) {
        return vaultService.update(id, privateKey, publicKey, user)
                .thenReturn(Rendering.redirectTo("/vault").build());
    }

    @PostMapping("/delete/{id}")
    @PreAuthorize("@securityCheck.canAccessVault(principal)")
    public Mono<Rendering> delete(@PathVariable UUID id,
                                  @AuthenticationPrincipal Implementer user) {
        return vaultService.delete(id, user)
                .thenReturn(Rendering.redirectTo("/vault").build());
    }

    @GetMapping("/download/private/{id}")
    @PreAuthorize("@securityCheck.canAccessVault(principal)")
    public Mono<ResponseEntity<byte[]>> downloadPrivate(@PathVariable UUID id,
                                                        @AuthenticationPrincipal Implementer user) {
        return vaultService.downloadPrivate(id, user).map(this::toResponse);
    }

    @GetMapping("/download/public/{id}")
    @PreAuthorize("@securityCheck.canAccessVault(principal)")
    public Mono<ResponseEntity<byte[]>> downloadPublic(@PathVariable UUID id,
                                                       @AuthenticationPrincipal Implementer user) {
        return vaultService.downloadPublic(id, user).map(this::toResponse);
    }

    @ExceptionHandler({IllegalArgumentException.class, NoSuchElementException.class})
    public Mono<Rendering> handleBadRequest(RuntimeException e) {
        log.warn("Ошибка операции с ЭЦП: {}", e.getMessage());
        String message = e.getMessage() != null ? e.getMessage() : "Ошибка операции";
        String redirect = UriComponentsBuilder.fromPath("/vault")
                .queryParam("error", message)
                .encode(StandardCharsets.UTF_8)
                .build()
                .toUriString();
        return Mono.just(Rendering.redirectTo(redirect).build());
    }

    private ResponseEntity<byte[]> toResponse(VaultFile file) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(file.getFilename(), StandardCharsets.UTF_8)
                                .build()
                                .toString())
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .body(file.getContent());
    }
}
