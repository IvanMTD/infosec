package net.security.infosec.services;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.security.infosec.models.dto.CertificateInfo;
import net.security.infosec.models.dto.VaultFile;
import net.security.infosec.models.dto.VaultPage;
import net.security.infosec.models.entity.EcpCertificate;
import net.security.infosec.models.entity.Implementer;
import net.security.infosec.repositories.EcpCertificateRepository;
import net.security.infosec.utils.CertificateParser;
import org.apache.commons.io.FilenameUtils;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.http.MediaType;
import org.springframework.http.codec.multipart.FilePart;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class VaultService {
    private static final String PRIVATE_EXTENSION = "pfx";
    private static final String PUBLIC_EXTENSION = "cer";

    private final EcpCertificateRepository repository;
    private final MinioService minioService;
    private final OrgTreeCache orgTreeCache;

    public Mono<VaultPage> getPage(int page, int size, String sort, Implementer user) {
        return deleteExpired()
                .then(repository.findAll()
                        .filter(cert -> orgTreeCache.canViewEcp(user, cert.getOrgUnitId()))
                        .collectList()
                        .map(all -> {
                            all.sort(comparatorFor(sort));
                            int total = all.size();
                            int totalPages = total == 0 ? 0 : (int) Math.ceil((double) total / size);
                            int from = Math.max(0, Math.min(page * size, total));
                            int to = Math.min(from + size, total);
                            List<EcpCertificate> content = all.subList(from, to);
                            return new VaultPage(content, page, totalPages, total);
                        }));
    }

    public Mono<EcpCertificate> create(FilePart privateKey, FilePart publicKey, Long orgUnitId) {
        if (orgUnitId == null) {
            return Mono.error(new IllegalArgumentException("Пользователь не привязан к подразделению"));
        }
        if (isBlank(privateKey) || isBlank(publicKey)) {
            return Mono.error(new IllegalArgumentException("Необходимо загрузить оба файла: закрытый и открытый ключ"));
        }
        if (!PRIVATE_EXTENSION.equalsIgnoreCase(FilenameUtils.getExtension(privateKey.filename()))) {
            return Mono.error(new IllegalArgumentException("Закрытый ключ должен быть в формате .pfx"));
        }
        if (!PUBLIC_EXTENSION.equalsIgnoreCase(FilenameUtils.getExtension(publicKey.filename()))) {
            return Mono.error(new IllegalArgumentException("Открытый ключ должен быть в формате .cer"));
        }
        return Mono.zip(readNonEmpty(privateKey), readNonEmpty(publicKey))
                .flatMap(tuple -> {
                    byte[] privateBytes = tuple.getT1();
                    byte[] publicBytes = tuple.getT2();
                    CertificateInfo info = CertificateParser.parse(publicBytes);
                    if (info.getExpirationDate().isBefore(LocalDate.now())) {
                        return Mono.error(new IllegalArgumentException("Вы пытаетесь загрузить не валидный КЭП"));
                    }
                    String privateObject = objectName(info.getFullName(), privateKey.filename(), "pfx");
                    String publicObject = objectName(info.getFullName(), publicKey.filename(), "cer");
                    return uploadPair(privateObject, privateBytes, privateKey, publicObject, publicBytes, publicKey)
                            .then(Mono.defer(() -> repository.save(toEntity(info, privateObject, publicObject, orgUnitId))))
                            .doOnNext(saved -> log.info("ЭЦП добавлена: {} ({})", saved.getFullName(), saved.getId()))
                            .onErrorResume(e -> cleanup(privateObject, publicObject).then(Mono.error(e)));
                });
    }

    public Mono<EcpCertificate> update(UUID id, FilePart privateKey, FilePart publicKey, Implementer user) {
        if (isBlank(privateKey) || isBlank(publicKey)) {
            return Mono.error(new IllegalArgumentException("Необходимо загрузить оба файла: закрытый и открытый ключ"));
        }
        if (!PRIVATE_EXTENSION.equalsIgnoreCase(FilenameUtils.getExtension(privateKey.filename()))) {
            return Mono.error(new IllegalArgumentException("Закрытый ключ должен быть в формате .pfx"));
        }
        if (!PUBLIC_EXTENSION.equalsIgnoreCase(FilenameUtils.getExtension(publicKey.filename()))) {
            return Mono.error(new IllegalArgumentException("Открытый ключ должен быть в формате .cer"));
        }
        return repository.findById(id)
                .filter(cert -> orgTreeCache.canViewEcp(user, cert.getOrgUnitId()))
                .switchIfEmpty(Mono.error(new NoSuchElementException("ЭЦП не найдена: " + id)))
                .flatMap(existing -> {
                    String oldPrivate = existing.getPrivateKeyPath();
                    String oldPublic = existing.getPublicKeyPath();
                    return Mono.zip(readNonEmpty(privateKey), readNonEmpty(publicKey))
                            .flatMap(tuple -> {
                                byte[] privateBytes = tuple.getT1();
                                byte[] publicBytes = tuple.getT2();
                                CertificateInfo info = CertificateParser.parse(publicBytes);
                                if (info.getExpirationDate().isBefore(LocalDate.now())) {
                                    return Mono.error(new IllegalArgumentException("Вы пытаетесь загрузить не валидный КЭП"));
                                }
                                String newPrivate = objectName(info.getFullName(), privateKey.filename(), "pfx");
                                String newPublic = objectName(info.getFullName(), publicKey.filename(), "cer");
                                return uploadPair(newPrivate, privateBytes, privateKey, newPublic, publicBytes, publicKey)
                                        .then(Mono.defer(() -> {
                                            applyInfo(existing, info);
                                            existing.setPrivateKeyPath(newPrivate);
                                            existing.setPublicKeyPath(newPublic);
                                            existing.setUpdatedAt(LocalDateTime.now());
                                            return repository.save(existing);
                                        }))
                                        .flatMap(saved -> {
                                            log.info("ЭЦП обновлена: {} ({})", saved.getFullName(), saved.getId());
                                            return cleanup(oldPrivate, oldPublic).thenReturn(saved);
                                        });
                            });
                });
    }

    public Mono<Void> delete(UUID id, Implementer user) {
        return repository.findById(id)
                .filter(cert -> orgTreeCache.canViewEcp(user, cert.getOrgUnitId()))
                .switchIfEmpty(Mono.error(new NoSuchElementException("ЭЦП не найдена: " + id)))
                .flatMap(cert -> cleanup(cert.getPrivateKeyPath(), cert.getPublicKeyPath())
                        .then(repository.deleteById(id))
                        .then(Mono.fromRunnable(() -> log.info("ЭЦП удалена: {} ({})", cert.getFullName(), id))));
    }

    public Mono<VaultFile> downloadPrivate(UUID id, Implementer user) {
        return repository.findById(id)
                .filter(cert -> orgTreeCache.canViewEcp(user, cert.getOrgUnitId()))
                .switchIfEmpty(Mono.error(new NoSuchElementException("ЭЦП не найдена: " + id)))
                .flatMap(cert -> minioService.downloadBytes(cert.getPrivateKeyPath())
                        .map(bytes -> new VaultFile(
                                bytes,
                                cert.getFullName() + "_private" + extensionOf(cert.getPrivateKeyPath()),
                                MediaType.APPLICATION_OCTET_STREAM_VALUE)))
                .doOnNext(file -> log.info("Скачивание закрытого ключа ЭЦП: {}", id));
    }

    public Mono<VaultFile> downloadPublic(UUID id, Implementer user) {
        return repository.findById(id)
                .filter(cert -> orgTreeCache.canViewEcp(user, cert.getOrgUnitId()))
                .switchIfEmpty(Mono.error(new NoSuchElementException("ЭЦП не найдена: " + id)))
                .flatMap(cert -> minioService.downloadBytes(cert.getPublicKeyPath())
                        .map(bytes -> new VaultFile(
                                bytes,
                                cert.getFullName() + "_public" + extensionOf(cert.getPublicKeyPath()),
                                MediaType.APPLICATION_OCTET_STREAM_VALUE)))
                .doOnNext(file -> log.info("Скачивание открытого ключа ЭЦП: {}", id));
    }

    private Mono<Void> uploadPair(String privateObject, byte[] privateBytes, FilePart privateKey,
                                  String publicObject, byte[] publicBytes, FilePart publicKey) {
        return minioService.upload(privateObject, privateBytes, contentType(privateKey))
                .then(minioService.upload(publicObject, publicBytes, contentType(publicKey)));
    }

    private Mono<Void> cleanup(String... objectNames) {
        return Flux.fromArray(objectNames)
                .flatMap(name -> Mono.fromRunnable(() -> minioService.deleteFile(name))
                        .subscribeOn(Schedulers.boundedElastic()))
                .then();
    }

    private Mono<byte[]> readNonEmpty(FilePart file) {
        return DataBufferUtils.join(file.content())
                .map(buffer -> {
                    byte[] bytes = new byte[buffer.readableByteCount()];
                    buffer.read(bytes);
                    DataBufferUtils.release(buffer);
                    return bytes;
                })
                .flatMap(bytes -> bytes.length == 0
                        ? Mono.error(new IllegalArgumentException("Файл '" + file.filename() + "' пуст"))
                        : Mono.just(bytes));
    }

    private boolean isBlank(FilePart file) {
        return file == null || file.filename() == null || file.filename().isBlank();
    }

    private String contentType(FilePart file) {
        MediaType type = file.headers().getContentType();
        return type != null ? type.toString() : MediaType.APPLICATION_OCTET_STREAM_VALUE;
    }

    private String objectName(String fullName, String filename, String fallbackExtension) {
        String extension = FilenameUtils.getExtension(filename);
        String ext = extension.isBlank() ? fallbackExtension : extension;
        return "ecp/" + fullName + "/" + UUID.randomUUID() + "." + ext;
    }

    private String extensionOf(String objectName) {
        int index = objectName.lastIndexOf('.');
        return index >= 0 ? objectName.substring(index) : "";
    }

    private EcpCertificate toEntity(CertificateInfo info, String privateObject, String publicObject, Long orgUnitId) {
        EcpCertificate certificate = new EcpCertificate();
        applyInfo(certificate, info);
        certificate.setOrgUnitId(orgUnitId);
        certificate.setPrivateKeyPath(privateObject);
        certificate.setPublicKeyPath(publicObject);
        certificate.setCreatedAt(LocalDateTime.now());
        return certificate;
    }

    private void applyInfo(EcpCertificate certificate, CertificateInfo info) {
        certificate.setFullName(info.getFullName());
        certificate.setSurname(info.getSurname());
        certificate.setGivenName(info.getGivenName());
        certificate.setEmail(info.getEmail());
        certificate.setSnils(info.getSnils());
        certificate.setOgrn(info.getOgrn());
        certificate.setOrganization(info.getOrganization());
        certificate.setPosition(info.getPosition());
        certificate.setRegion(info.getRegion());
        certificate.setCountry(info.getCountry());
        certificate.setSubject(info.getSubject());
        certificate.setIssuer(info.getIssuer());
        certificate.setSerialNumber(info.getSerialNumber());
        certificate.setIssueDate(info.getIssueDate());
        certificate.setExpirationDate(info.getExpirationDate());
    }

    private Comparator<EcpCertificate> comparatorFor(String sort) {
        return switch (sort == null ? "" : sort) {
            case "issueDate" -> Comparator.comparing(EcpCertificate::getIssueDate);
            case "expirationDate" -> Comparator.comparing(EcpCertificate::getExpirationDate);
            default -> Comparator.comparing(EcpCertificate::getFullName, String.CASE_INSENSITIVE_ORDER);
        };
    }

    public Mono<Long> countExpiring(Implementer user) {
        LocalDate threshold = LocalDate.now().plusDays(30);
        return deleteExpired()
                .then(repository.findAll()
                        .filter(cert -> orgTreeCache.canViewEcp(user, cert.getOrgUnitId()))
                        .filter(cert -> cert.getExpirationDate() != null && !cert.getExpirationDate().isAfter(threshold))
                        .count());
    }

    public Mono<Void> deleteExpired() {
        LocalDate today = LocalDate.now();
        return repository.findAll()
                .filter(cert -> cert.getExpirationDate() != null && cert.getExpirationDate().isBefore(today))
                .collectList()
                .flatMap(expired -> Flux.fromIterable(expired)
                        .flatMap(cert -> {
                            String privatePath = cert.getPrivateKeyPath();
                            String publicPath = cert.getPublicKeyPath();
                            return Mono.fromRunnable(() -> {
                                        minioService.deleteFile(privatePath);
                                        minioService.deleteFile(publicPath);
                                    })
                                    .subscribeOn(Schedulers.boundedElastic())
                                    .then(repository.deleteById(cert.getId()))
                                    .doOnSuccess(v -> log.info("ЭЦП удалена (истёк срок): {} ({})", cert.getFullName(), cert.getId()));
                        })
                        .then());
    }
}
