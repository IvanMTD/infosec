package net.security.infosec.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.security.infosec.models.dto.FileDownload;
import net.security.infosec.models.entity.DepartmentRole;
import net.security.infosec.models.entity.DocumentFile;
import net.security.infosec.models.entity.DocumentNode;
import net.security.infosec.models.entity.DocumentVisibility;
import net.security.infosec.models.entity.Implementer;
import net.security.infosec.models.entity.Role;
import net.security.infosec.repositories.DocumentFileRepository;
import net.security.infosec.repositories.DocumentNodeRepository;
import org.apache.commons.io.FilenameUtils;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.MediaType;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class DocumentService {
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("docx", "pdf", "xlsx");
    private static final long MAX_SIZE = 100 * 1024 * 1024L;

    private final DocumentNodeRepository nodeRepository;
    private final DocumentFileRepository fileRepository;
    private final MinioService minioService;
    private final OrgTreeCache orgTreeCache;

    // ==== navigation ====

    public Mono<List<DocumentNode>> getChildren(UUID parentId, Implementer user) {
        return nodeRepository.findAll()
                .filter(node -> Objects.equals(node.getParentId(), parentId))
                .filter(node -> canView(user, node))
                .collectList()
                .map(list -> {
                    list.sort(Comparator.comparing(DocumentNode::getName, String.CASE_INSENSITIVE_ORDER));
                    return list;
                });
    }

    public Mono<List<DocumentFile>> getFiles(UUID nodeId, String sort, Implementer user) {
        return requireNode(nodeId)
                .flatMap(node -> {
                    if (!canView(user, node)) {
                        return Mono.error(new IllegalArgumentException("Нет доступа к папке"));
                    }
                    return fileRepository.findAll()
                            .filter(file -> file.getNodeId().equals(nodeId))
                            .collectList()
                            .map(list -> {
                                list.sort(fileComparator(sort));
                                return list;
                            });
                });
    }

    public Mono<List<DocumentNode>> getBreadcrumbs(UUID nodeId) {
        if (nodeId == null) {
            return Mono.just(Collections.emptyList());
        }
        return nodeRepository.findAll().collectList().map(all -> {
            Map<UUID, DocumentNode> byId = new HashMap<>();
            for (DocumentNode node : all) {
                byId.put(node.getId(), node);
            }
            Deque<DocumentNode> chain = new ArrayDeque<>();
            UUID current = nodeId;
            while (current != null && byId.containsKey(current)) {
                DocumentNode node = byId.get(current);
                chain.addFirst(node);
                current = node.getParentId();
            }
            return new ArrayList<>(chain);
        });
    }

    public Mono<DocumentNode> getNode(UUID nodeId) {
        return nodeRepository.findById(nodeId)
                .switchIfEmpty(Mono.error(new NoSuchElementException("Папка не найдена")));
    }

    public Mono<DocumentFile> getFile(UUID id) {
        return fileRepository.findById(id)
                .switchIfEmpty(Mono.error(new NoSuchElementException("Файл не найден")));
    }

    public boolean canCreate(Implementer user) {
        return user.getRole() == Role.ADMIN || user.getRole() == Role.MANAGER;
    }

    // ==== folders ====

    public Mono<DocumentNode> createNode(String name, UUID parentId, DocumentVisibility visibility, Implementer user) {
        if (!canCreate(user)) {
            return Mono.error(new IllegalArgumentException("Создавать папки могут только руководитель или администратор"));
        }
        if (name == null || name.isBlank()) {
            return Mono.error(new IllegalArgumentException("Укажите название папки"));
        }
        return checkParent(parentId, user)
                .then(resolveUnitId(parentId, user))
                .flatMap(unitId -> checkNameUnique(name, parentId, unitId)
                        .then(Mono.defer(() -> {
                            DocumentNode node = new DocumentNode();
                            node.setName(name.trim());
                            node.setParentId(parentId);
                            node.setOrgUnitId(unitId);
                            node.setVisibility(visibility);
                            node.setCreatorId(user.getId());
                            node.setCreatedAt(LocalDateTime.now());
                            return nodeRepository.save(node);
                        })))
                .doOnNext(saved -> log.info("Папка '{}' создана ({})", saved.getName(), saved.getId()));
    }

    public Mono<DocumentNode> renameNode(UUID id, String newName, Implementer user) {
        if (newName == null || newName.isBlank()) {
            return Mono.error(new IllegalArgumentException("Укажите название папки"));
        }
        return requireNode(id)
                .flatMap(node -> {
                    if (!canManage(user, node)) {
                        return Mono.error(new IllegalArgumentException("Нет прав на изменение папки"));
                    }
                    return checkNameUnique(newName, node.getParentId(), node.getOrgUnitId())
                            .then(Mono.defer(() -> {
                                node.setName(newName.trim());
                                node.setUpdatedAt(LocalDateTime.now());
                                return nodeRepository.save(node);
                            }));
                });
    }

    public Mono<Void> deleteNode(UUID id, Implementer user) {
        return requireNode(id)
                .flatMap(node -> {
                    if (!canManage(user, node)) {
                        return Mono.error(new IllegalArgumentException("Нет прав на удаление папки"));
                    }
                    return nodeRepository.findAll().collectList().flatMap(all -> {
                        List<UUID> subtree = collectSubtree(node.getId(), all);
                        return deleteFilesOfNodes(subtree).then(deleteNodes(subtree));
                    });
                })
                .doOnSuccess(v -> log.info("Папка удалена: {}", id));
    }

    // ==== files ====

    public Mono<DocumentFile> uploadFile(UUID nodeId, FilePart file, String description, Implementer user) {
        if (!canCreate(user)) {
            return Mono.error(new IllegalArgumentException("Загружать файлы могут только руководитель или администратор"));
        }
        if (file == null || file.filename() == null || file.filename().isBlank()) {
            return Mono.error(new IllegalArgumentException("Выберите файл"));
        }
        if (!ALLOWED_EXTENSIONS.contains(extension(file.filename()))) {
            return Mono.error(new IllegalArgumentException("Разрешены только файлы .docx, .pdf, .xlsx"));
        }
        if (description != null && description.length() > 1000) {
            return Mono.error(new IllegalArgumentException("Описание не должно превышать 1000 символов"));
        }
        return requireNode(nodeId)
                .flatMap(node -> {
                    if (!canView(user, node)) {
                        return Mono.error(new IllegalArgumentException("Нет доступа к папке"));
                    }
                    return readBytes(file)
                            .flatMap(bytes -> {
                                if (bytes.length > MAX_SIZE) {
                                    return Mono.error(new IllegalArgumentException("Файл превышает 100 МБ"));
                                }
                                return buildObjectName(node)
                                        .flatMap(objectName -> minioService.upload(objectName, bytes, contentType(file))
                                                .then(saveFileRecord(file, description, node, bytes, user, objectName))
                                                .doOnNext(saved -> log.info("Файл '{}' загружен ({})", saved.getName(), saved.getId()))
                                                .onErrorResume(e -> Mono.fromRunnable(() -> minioService.deleteFile(objectName))
                                                        .subscribeOn(Schedulers.boundedElastic())
                                                        .then(Mono.error(e))));
                            });
                });
    }

    public Mono<FileDownload> downloadFile(UUID id, Implementer user) {
        return fileRepository.findById(id)
                .switchIfEmpty(Mono.error(new NoSuchElementException("Файл не найден")))
                .flatMap(file -> requireNode(file.getNodeId())
                        .flatMap(node -> {
                            if (!canView(user, node)) {
                                return Mono.error(new IllegalArgumentException("Нет доступа к файлу"));
                            }
                            return minioService.downloadBytes(file.getObjectName())
                                    .map(bytes -> new FileDownload(
                                            bytes,
                                            file.getName(),
                                            file.getMimeType() != null ? file.getMimeType() : MediaType.APPLICATION_OCTET_STREAM_VALUE));
                        }))
                .doOnNext(f -> log.info("Скачивание файла: {}", id));
    }

    public Mono<Void> deleteFile(UUID id, Implementer user) {
        return fileRepository.findById(id)
                .switchIfEmpty(Mono.error(new NoSuchElementException("Файл не найден")))
                .flatMap(file -> requireNode(file.getNodeId())
                        .flatMap(node -> {
                            if (!canManageFile(user, node, file)) {
                                return Mono.error(new IllegalArgumentException("Нет прав на удаление файла"));
                            }
                            return Mono.fromRunnable(() -> minioService.deleteFile(file.getObjectName()))
                                    .subscribeOn(Schedulers.boundedElastic())
                                    .then(fileRepository.deleteById(id));
                        }))
                .doOnSuccess(v -> log.info("Файл удалён: {}", id));
    }

    // ==== access checks ====

    private boolean canView(Implementer user, DocumentNode node) {
        if (user.getRole() == Role.ADMIN) {
            return true;
        }
        if (!orgTreeCache.canViewContent(user, node.getOrgUnitId())) {
            return false;
        }
        return switch (node.getVisibility()) {
            case COMMON -> true;
            case PRIVATE -> node.getCreatorId() == user.getId();
            case MANAGER -> user.getRole() == Role.MANAGER || user.getRole() == Role.ADMIN;
        };
    }

    private boolean canManage(Implementer user, DocumentNode node) {
        if (user.getRole() == Role.ADMIN) {
            return true;
        }
        if (node.getCreatorId() == user.getId()) {
            return true;
        }
        return user.getRole() == Role.MANAGER
                && orgTreeCache.canViewContent(user, node.getOrgUnitId())
                && node.getVisibility() != DocumentVisibility.PRIVATE;
    }

    private boolean canManageFile(Implementer user, DocumentNode node, DocumentFile file) {
        if (user.getRole() == Role.ADMIN) {
            return true;
        }
        if (file.getCreatorId() == user.getId()) {
            return true;
        }
        return user.getRole() == Role.MANAGER
                && orgTreeCache.canViewContent(user, node.getOrgUnitId())
                && node.getVisibility() != DocumentVisibility.PRIVATE;
    }

    // ==== helpers ====

    private Mono<Void> checkParent(UUID parentId, Implementer user) {
        if (parentId == null) {
            return Mono.empty();
        }
        return requireNode(parentId).flatMap(parent -> {
            if (!canView(user, parent)) {
                return Mono.error(new IllegalArgumentException("Нет доступа к родительской папке"));
            }
            return Mono.empty();
        });
    }

    private Mono<Void> checkNameUnique(String name, UUID parentId, Long orgUnitId) {
        String trimmed = name.trim();
        return nodeRepository.findAll()
                .filter(node -> Objects.equals(node.getParentId(), parentId))
                .filter(node -> Objects.equals(node.getOrgUnitId(), orgUnitId))
                .filter(node -> node.getName().equalsIgnoreCase(trimmed))
                .hasElements()
                .flatMap(has -> has
                        ? Mono.error(new IllegalArgumentException("Папка с таким названием уже существует"))
                        : Mono.empty());
    }

    private Mono<Long> resolveUnitId(UUID parentId, Implementer user) {
        if (parentId == null) {
            return user.getOrgUnitId() == null
                    ? Mono.error(new IllegalArgumentException("Пользователь не привязан к подразделению"))
                    : Mono.just(user.getOrgUnitId());
        }
        return requireNode(parentId).map(DocumentNode::getOrgUnitId);
    }

    private Mono<String> buildObjectName(DocumentNode targetNode) {
        return nodeRepository.findAll().collectList().map(all -> {
            Map<UUID, DocumentNode> byId = new HashMap<>();
            for (DocumentNode node : all) {
                byId.put(node.getId(), node);
            }
            Deque<String> ids = new ArrayDeque<>();
            UUID current = targetNode.getId();
            while (current != null && byId.containsKey(current)) {
                DocumentNode node = byId.get(current);
                ids.addFirst(node.getId().toString());
                current = node.getParentId();
            }
            String path = String.join("/", ids);
            return "doc/" + (targetNode.getOrgUnitId() == null ? "global" : targetNode.getOrgUnitId()) + "/" + path + "/" + UUID.randomUUID();
        });
    }

    private List<UUID> collectSubtree(UUID rootId, List<DocumentNode> all) {
        Map<UUID, List<DocumentNode>> children = all.stream()
                .filter(node -> node.getParentId() != null)
                .collect(Collectors.groupingBy(DocumentNode::getParentId));
        List<UUID> result = new ArrayList<>();
        Deque<UUID> stack = new ArrayDeque<>();
        stack.push(rootId);
        while (!stack.isEmpty()) {
            UUID id = stack.pop();
            result.add(id);
            for (DocumentNode child : children.getOrDefault(id, Collections.emptyList())) {
                stack.push(child.getId());
            }
        }
        return result;
    }

    private Mono<Void> deleteFilesOfNodes(List<UUID> nodeIds) {
        return fileRepository.findAll()
                .filter(file -> nodeIds.contains(file.getNodeId()))
                .collectList()
                .flatMap(files -> Flux.fromIterable(files)
                        .flatMap(file -> Mono.fromRunnable(() -> minioService.deleteFile(file.getObjectName()))
                                .subscribeOn(Schedulers.boundedElastic()))
                        .then(fileRepository.deleteAll(files))
                        .then());
    }

    private Mono<Void> deleteNodes(List<UUID> nodeIds) {
        return nodeRepository.findAll()
                .filter(node -> nodeIds.contains(node.getId()))
                .collectList()
                .flatMap(nodes -> nodeRepository.deleteAll(nodes).then());
    }

    private Mono<byte[]> readBytes(FilePart file) {
        return DataBufferUtils.join(file.content())
                .map(buffer -> {
                    byte[] bytes = new byte[buffer.readableByteCount()];
                    buffer.read(bytes);
                    DataBufferUtils.release(buffer);
                    return bytes;
                })
                .flatMap(bytes -> bytes.length == 0
                        ? Mono.error(new IllegalArgumentException("Файл пуст"))
                        : Mono.just(bytes));
    }

    private String contentType(FilePart file) {
        MediaType type = file.headers().getContentType();
        return type != null ? type.toString() : MediaType.APPLICATION_OCTET_STREAM_VALUE;
    }

    private String extension(String filename) {
        return FilenameUtils.getExtension(filename).toLowerCase();
    }

    private Comparator<DocumentFile> fileComparator(String sort) {
        return switch (sort == null ? "" : sort) {
            case "date" -> Comparator.comparing(DocumentFile::getCreatedAt);
            case "size" -> Comparator.comparingLong(DocumentFile::getSize);
            default -> Comparator.comparing(DocumentFile::getName, String.CASE_INSENSITIVE_ORDER);
        };
    }

    private Mono<DocumentFile> saveFileRecord(FilePart file, String description, DocumentNode node,
                                              byte[] bytes, Implementer user, String objectName) {
        DocumentFile document = new DocumentFile();
        document.setName(file.filename());
        document.setObjectName(objectName);
        document.setDescription(description);
        document.setNodeId(node.getId());
        document.setOrgUnitId(node.getOrgUnitId());
        document.setMimeType(contentType(file));
        document.setSize(bytes.length);
        document.setCreatorId(user.getId());
        document.setCreatedAt(LocalDateTime.now());
        return fileRepository.save(document);
    }

    private Mono<DocumentNode> requireNode(UUID nodeId) {
        return nodeRepository.findById(nodeId)
                .switchIfEmpty(Mono.error(new NoSuchElementException("Папка не найдена")));
    }
}
