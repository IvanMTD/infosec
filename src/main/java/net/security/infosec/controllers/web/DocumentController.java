package net.security.infosec.controllers.web;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.security.infosec.models.dto.FileDownload;
import net.security.infosec.models.entity.DocumentNode;
import net.security.infosec.models.entity.DocumentVisibility;
import net.security.infosec.models.entity.Implementer;
import net.security.infosec.services.DocumentService;
import net.security.infosec.services.OrgTreeCache;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.http.codec.multipart.FormFieldPart;
import org.springframework.http.codec.multipart.Part;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.reactive.result.view.Rendering;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.util.UriComponentsBuilder;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.UUID;

@Slf4j
@Controller
@RequiredArgsConstructor
@RequestMapping("/documents")
public class DocumentController {
    private final DocumentService documentService;
    private final OrgTreeCache orgTreeCache;

    @GetMapping
    @PreAuthorize("@securityCheck.canAccessDocuments(principal)")
    public Mono<Rendering> documents(@RequestParam(required = false) UUID node,
                                     @RequestParam(defaultValue = "name") String sort,
                                     @AuthenticationPrincipal Implementer user) {
        Mono<List<DocumentNode>> folders = documentService.getChildren(node, user);
        Mono<List<net.security.infosec.models.entity.DocumentFile>> files = node == null
                ? Mono.just(List.of())
                : documentService.getFiles(node, sort, user);
        Mono<List<DocumentNode>> breadcrumbs = documentService.getBreadcrumbs(node);
        Mono<String> currentName = node == null
                ? Mono.just("Корень")
                : documentService.getNode(node).map(DocumentNode::getName);

        return Mono.zip(folders, files, breadcrumbs, currentName)
                .map(tuple -> Rendering.view("template")
                        .modelAttribute("title", "Документы")
                        .modelAttribute("index", "documents-page")
                        .modelAttribute("folders", tuple.getT1())
                        .modelAttribute("files", tuple.getT2())
                        .modelAttribute("breadcrumbs", tuple.getT3())
                        .modelAttribute("currentName", tuple.getT4())
                        .modelAttribute("currentId", node)
                        .modelAttribute("sort", sort)
                        .modelAttribute("canCreate", documentService.canCreate(user))
                        .modelAttribute("unitTitles", orgTreeCache.titles())
                        .build());
    }

    @PostMapping("/folder/create")
    @PreAuthorize("@securityCheck.canAccessDocuments(principal)")
    public Mono<Rendering> createFolder(ServerWebExchange exchange,
                                        @AuthenticationPrincipal Implementer user) {
        return exchange.getFormData().flatMap(form -> {
            String name = form.getFirst("name");
            UUID parentId = optionalUuid(form.getFirst("parentId"));
            DocumentVisibility visibility = parseVisibility(form.getFirst("visibility"));
            return documentService.createNode(name, parentId, visibility, user)
                    .thenReturn(redirect(parentId));
        });
    }

    @PostMapping("/folder/rename")
    @PreAuthorize("@securityCheck.canAccessDocuments(principal)")
    public Mono<Rendering> renameFolder(ServerWebExchange exchange,
                                        @AuthenticationPrincipal Implementer user) {
        return exchange.getFormData().flatMap(form -> {
            UUID id = requiredUuid(form.getFirst("id"));
            String name = form.getFirst("name");
            return documentService.renameNode(id, name, user)
                    .flatMap(node -> Mono.just(redirect(node.getParentId())));
        });
    }

    @PostMapping("/folder/delete")
    @PreAuthorize("@securityCheck.canAccessDocuments(principal)")
    public Mono<Rendering> deleteFolder(ServerWebExchange exchange,
                                        @AuthenticationPrincipal Implementer user) {
        return exchange.getFormData().flatMap(form -> {
            UUID id = requiredUuid(form.getFirst("id"));
            return documentService.getNode(id)
                    .flatMap(node -> documentService.deleteNode(id, user)
                            .thenReturn(redirect(node.getParentId())))
                    .defaultIfEmpty(redirect(null));
        });
    }

    @PostMapping("/file/upload")
    @PreAuthorize("@securityCheck.canAccessDocuments(principal)")
    public Mono<ResponseEntity<Map<String, String>>> uploadFile(ServerWebExchange exchange,
                                                                @AuthenticationPrincipal Implementer user) {
        return exchange.getMultipartData().flatMap(multipart -> {
                    Part filePart = multipart.getFirst("file");
                    FilePart file = filePart instanceof FilePart fp ? fp : null;
                    UUID nodeId = requiredUuid(fieldValue(multipart.getFirst("nodeId")));
                    String description = fieldValue(multipart.getFirst("description"));
                    return documentService.uploadFile(nodeId, file, description, user)
                            .map(saved -> ResponseEntity.ok(Map.of("redirect", "/documents?node=" + nodeId)));
                })
                .onErrorResume(IllegalArgumentException.class, e -> Mono.just(errorResponse(e)))
                .onErrorResume(NoSuchElementException.class, e -> Mono.just(errorResponse(e)));
    }

    @GetMapping("/file/download/{id}")
    @PreAuthorize("@securityCheck.canAccessDocuments(principal)")
    public Mono<ResponseEntity<byte[]>> downloadFile(@PathVariable UUID id,
                                                     @AuthenticationPrincipal Implementer user) {
        return documentService.downloadFile(id, user).map(this::toResponse);
    }

    @GetMapping("/file/preview/{id}")
    @PreAuthorize("@securityCheck.canAccessDocuments(principal)")
    public Mono<ResponseEntity<byte[]>> previewFile(@PathVariable UUID id,
                                                    @AuthenticationPrincipal Implementer user) {
        return documentService.downloadFile(id, user).map(this::toInlineResponse);
    }

    @PostMapping("/file/delete")
    @PreAuthorize("@securityCheck.canAccessDocuments(principal)")
    public Mono<Rendering> deleteFile(ServerWebExchange exchange,
                                      @AuthenticationPrincipal Implementer user) {
        return exchange.getFormData().flatMap(form -> {
            UUID id = requiredUuid(form.getFirst("id"));
            return documentService.getFile(id)
                    .flatMap(file -> documentService.deleteFile(id, user)
                            .thenReturn(redirect(file.getNodeId())));
        });
    }

    @ExceptionHandler({IllegalArgumentException.class, NoSuchElementException.class})
    public Mono<Rendering> handleBadRequest(RuntimeException e) {
        log.warn("Ошибка операции с документами: {}", e.getMessage());
        String message = e.getMessage() != null ? e.getMessage() : "Ошибка операции";
        String redirect = UriComponentsBuilder.fromPath("/documents")
                .queryParam("error", message)
                .encode(StandardCharsets.UTF_8)
                .build()
                .toUriString();
        return Mono.just(Rendering.redirectTo(redirect).build());
    }

    private Rendering redirect(UUID nodeId) {
        return nodeId == null
                ? Rendering.redirectTo("/documents").build()
                : Rendering.redirectTo("/documents?node=" + nodeId).build();
    }

    private UUID requiredUuid(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Не указан идентификатор");
        }
        return UUID.fromString(value);
    }

    private UUID optionalUuid(String value) {
        return (value == null || value.isBlank()) ? null : UUID.fromString(value);
    }

    private DocumentVisibility parseVisibility(String value) {
        if (value == null || value.isBlank()) {
            return DocumentVisibility.COMMON;
        }
        return DocumentVisibility.valueOf(value);
    }

    private String fieldValue(Part part) {
        return part instanceof FormFieldPart fieldPart ? fieldPart.value() : null;
    }

    private ResponseEntity<Map<String, String>> errorResponse(RuntimeException e) {
        Map<String, String> body = new HashMap<>();
        body.put("error", e.getMessage() != null ? e.getMessage() : "Ошибка операции");
        return ResponseEntity.badRequest().body(body);
    }

    private ResponseEntity<byte[]> toResponse(FileDownload file) {
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(file.getContentType());
        } catch (Exception e) {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment()
                                .filename(file.getFilename(), StandardCharsets.UTF_8)
                                .build()
                                .toString())
                .contentType(mediaType)
                .body(file.getContent());
    }

    private ResponseEntity<byte[]> toInlineResponse(FileDownload file) {
        MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(file.getContentType());
        } catch (Exception e) {
            mediaType = MediaType.APPLICATION_OCTET_STREAM;
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline()
                                .filename(file.getFilename(), StandardCharsets.UTF_8)
                                .build()
                                .toString())
                .contentType(mediaType)
                .body(file.getContent());
    }
}
