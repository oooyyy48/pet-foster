package com.pawneighbors.foster.media.service;

import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.admin.model.PlatformSettingKey;
import com.pawneighbors.foster.admin.service.PlatformSettingService;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.common.mapper.GeneratedIdMapper;
import com.pawneighbors.foster.institution.service.InstitutionAccess;
import com.pawneighbors.foster.media.dto.response.MediaResponse;
import com.pawneighbors.foster.media.entity.MediaFile;
import com.pawneighbors.foster.media.mapper.MediaFileMapper;
import com.pawneighbors.foster.media.model.MediaPurpose;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

@Service
public class MediaService {
    private static final int FORMAT_HEADER_BYTES = 12;

    private final MediaFileMapper files;
    private final GeneratedIdMapper ids;
    private final PlatformSettingService settings;
    private final TransactionTemplate transactions;
    private final InstitutionAccess institutions;
    private final Path root;

    public MediaService(MediaFileMapper files, GeneratedIdMapper ids, PlatformSettingService settings,
                        TransactionTemplate transactions, InstitutionAccess institutions,
                        @Value("${foster.upload-root}") String root) {
        this.files = files;
        this.ids = ids;
        this.settings = settings;
        this.transactions = transactions;
        this.institutions = institutions;
        this.root = Path.of(root).toAbsolutePath().normalize();
    }

    public MediaResponse upload(CurrentActor actor, MediaPurpose purpose, MultipartFile upload) throws IOException {
        if (purpose == MediaPurpose.CHAT_IMAGE) {
            if (actor.role() == AccountRole.ADMIN) throw new BusinessException(ErrorCode.FORBIDDEN);
        } else actor.requireRole(purpose.uploaderRole());
        if (actor.isStaff() && purpose != MediaPurpose.HEALTH_RECORD && purpose != MediaPurpose.CHAT_IMAGE) {
            throw new BusinessException(ErrorCode.FORBIDDEN);
        }
        if (upload.isEmpty()) {
            throw new BusinessException(ErrorCode.FILE_SIZE_INVALID);
        }
        Format format = validateFormat(upload, purpose);
        String limitKey = switch (format) {
            case PDF -> "documentMaxBytes";
            case MP4 -> "videoMaxBytes";
            default -> "imageMaxBytes";
        };
        long limit = settings.get(PlatformSettingKey.UPLOAD_LIMITS).path(limitKey).asLong(0);
        if (upload.getSize() > limit) {
            throw new BusinessException(ErrorCode.FILE_SIZE_INVALID);
        }
        String relative = UUID.randomUUID() + "." + format.extension;
        Files.createDirectories(root);
        Path stored = root.resolve(relative);
        try {
            upload.transferTo(stored);
            long id = transactions.execute(status -> {
                if (actor.isStaff()) institutions.lockMemberForWork(actor);
                files.insert(relative, format.mime, upload.getSize(), purpose, actor.id());
                return ids.lastInsertId();
            });
            return new MediaResponse(Long.toString(id), "/api/v1/media/" + id, format.mime, upload.getSize());
        } catch (RuntimeException | IOException exception) {
            try {
                Files.deleteIfExists(stored);
            } catch (IOException cleanupFailure) {
                exception.addSuppressed(cleanupFailure);
            }
            throw exception;
        }
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void requireOwnedUpload(long owner, long id, MediaPurpose purpose) {
        var file = files.lockReady(id);
        if (file == null || file.uploadedBy() != owner || !purpose.name().equals(file.purpose())) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
    }

    public MediaFile privateFile(CurrentActor actor, long id) {
        var file = files.find(id);
        if (file == null) throw new BusinessException(ErrorCode.NOT_FOUND);
        if (MediaPurpose.CHAT_IMAGE.name().equals(file.purpose())) {
            if (files.visibleChatImage(id, actor.id(), actor.staffInstitutionId())) return file;
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        if (actor.isStaff()) {
            long institution = institutions.memberInstitution(actor).id();
            if ((MediaPurpose.HEALTH_RECORD.name().equals(file.purpose())
                    && (file.uploadedBy() == actor.id() || files.belongsToInstitutionHealthRecord(id, institution, actor.id())))
                    || (MediaPurpose.PET_PHOTO.name().equals(file.purpose()) && files.belongsToInstitutionPet(id, institution))) {
                return file;
            }
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        if (file.uploadedBy() == actor.id()
                || (actor.role() == AccountRole.ADMIN && MediaPurpose.INSTITUTION_DOCUMENT.name().equals(file.purpose())
                && files.isSubmittedDocument(file.id(), file.uploadedBy()))
                || (actor.role() == AccountRole.CUSTOMER && MediaPurpose.HEALTH_RECORD.name().equals(file.purpose())
                && files.belongsToCustomerHealthRecord(file.id(), actor.id()))
                || (actor.role() == AccountRole.INSTITUTION && MediaPurpose.HEALTH_RECORD.name().equals(file.purpose())
                && files.belongsToInstitutionHealthRecord(id, null, actor.id()))
                || (actor.role() != AccountRole.CUSTOMER && MediaPurpose.PET_PHOTO.name().equals(file.purpose())
                && files.belongsToVisibleOrder(file.id(), actor.id(), actor.role() == AccountRole.ADMIN))) {
            return file;
        }
        throw new BusinessException(ErrorCode.NOT_FOUND);
    }

    public FileSystemResource resource(MediaFile file) {
        Path path = managedPath(file);
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return new FileSystemResource(path);
    }

    public void deleteStoredFile(MediaFile file) throws IOException {
        Files.deleteIfExists(managedPath(file));
    }

    private Path managedPath(MediaFile file) {
        if (!file.relativePath().matches("[a-f0-9-]{36}\\.(png|jpg|webp|pdf|mp4)")) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return root.resolve(file.relativePath());
    }

    public int maxFilesPerRecord() {
        return settings.get(PlatformSettingKey.UPLOAD_LIMITS).path("maxFilesPerRecord").asInt(0);
    }

    private Format validateFormat(MultipartFile file, MediaPurpose purpose) throws IOException {
        byte[] prefix;
        try (var input = file.getInputStream()) {
            prefix = input.readNBytes(FORMAT_HEADER_BYTES);
        }
        for (Format format : Format.values()) {
            if (format.matches(prefix)
                    && (format != Format.PDF || purpose == MediaPurpose.INSTITUTION_DOCUMENT)
                    && (format != Format.MP4 || purpose == MediaPurpose.HEALTH_RECORD)) {
                return format;
            }
        }
        throw new BusinessException(ErrorCode.FILE_TYPE_INVALID);
    }

    private record Signature(int offset, byte[] bytes) {
        boolean matches(byte[] content) {
            return content.length >= offset + bytes.length
                    && Arrays.equals(bytes, 0, bytes.length, content, offset, offset + bytes.length);
        }
    }

    private enum Format {
        PNG("png", MediaType.IMAGE_PNG_VALUE,
                new Signature(0, new byte[]{(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a})),
        JPEG("jpg", MediaType.IMAGE_JPEG_VALUE,
                new Signature(0, new byte[]{(byte) 0xff, (byte) 0xd8, (byte) 0xff})),
        WEBP("webp", "image/webp",
                new Signature(0, "RIFF".getBytes(StandardCharsets.US_ASCII)),
                new Signature(8, "WEBP".getBytes(StandardCharsets.US_ASCII))),
        PDF("pdf", MediaType.APPLICATION_PDF_VALUE,
                new Signature(0, "%PDF-".getBytes(StandardCharsets.US_ASCII))),
        MP4("mp4", "video/mp4",
                new Signature(4, "ftyp".getBytes(StandardCharsets.US_ASCII)));

        private final String extension;
        private final String mime;
        private final List<Signature> signatures;

        Format(String extension, String mime, Signature... signatures) {
            this.extension = extension;
            this.mime = mime;
            this.signatures = List.of(signatures);
        }

        boolean matches(byte[] bytes) {
            return signatures.stream().allMatch(signature -> signature.matches(bytes));
        }
    }}
