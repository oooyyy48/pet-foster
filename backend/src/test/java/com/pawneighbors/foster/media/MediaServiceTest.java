package com.pawneighbors.foster.media;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.admin.model.PlatformSettingKey;
import com.pawneighbors.foster.admin.service.PlatformSettingService;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.common.mapper.GeneratedIdMapper;
import com.pawneighbors.foster.media.entity.MediaFile;
import com.pawneighbors.foster.media.mapper.MediaFileMapper;
import com.pawneighbors.foster.media.model.MediaPurpose;
import com.pawneighbors.foster.media.service.MediaService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.Base64;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.ObjectMapper;

class MediaServiceTest {
    private static final String PNG = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aFxsAAAAASUVORK5CYII=";
    private static final CurrentActor OWNER = new CurrentActor(3, "19900009002", AccountRole.INSTITUTION);

    @TempDir Path uploads;

    private final MediaFileMapper files = mock(MediaFileMapper.class);
    private final GeneratedIdMapper ids = mock(GeneratedIdMapper.class);
    private final PlatformSettingService settings = mock(PlatformSettingService.class);
    private final TransactionTemplate transactions = mock(TransactionTemplate.class);
    private MediaService media;

    @BeforeEach
    void setUp() {
        var limits = new ObjectMapper().createObjectNode()
                .put("imageMaxBytes", 10 * 1024 * 1024)
                .put("videoMaxBytes", 50 * 1024 * 1024)
                .put("documentMaxBytes", 10 * 1024 * 1024)
                .put("maxFilesPerRecord", 8);
        when(settings.get(PlatformSettingKey.UPLOAD_LIMITS)).thenReturn(limits);
        doAnswer(invocation -> ((TransactionCallback<?>) invocation.getArgument(0)).doInTransaction(null))
                .when(transactions).execute(any(TransactionCallback.class));
        when(files.insert(anyString(), anyString(), anyLong(), any(MediaPurpose.class), anyLong())).thenReturn(1);
        when(ids.lastInsertId()).thenReturn(7L);
        media = new MediaService(files, ids, settings, transactions,
                mock(com.pawneighbors.foster.institution.service.InstitutionAccess.class), uploads.toString());
    }

    @Test
    void acceptsPngJpegAndWebpImagesForEnvironmentMedia() throws Exception {
        var webp = media.upload(OWNER, MediaPurpose.INSTITUTION_ENVIRONMENT,
                file("room.webp", "image/webp", webp()));
        var jpeg = media.upload(OWNER, MediaPurpose.INSTITUTION_ENVIRONMENT,
                file("lobby.jpg", "image/jpeg", new byte[]{(byte) 0xff, (byte) 0xd8, (byte) 0xff, 0}));
        var png = media.upload(OWNER, MediaPurpose.INSTITUTION_ENVIRONMENT,
                file("yard.png", "image/png", Base64.getDecoder().decode(PNG)));

        assertThat(webp.mimeType()).isEqualTo("image/webp");
        assertThat(jpeg.mimeType()).isEqualTo("image/jpeg");
        assertThat(png.mimeType()).isEqualTo("image/png");
        assertThat(webp.url()).isEqualTo("/api/v1/media/7");
    }

    @Test
    void storesWebpWithExtensionAndServesIt() throws Exception {
        var bytes = webp();
        media.upload(OWNER, MediaPurpose.INSTITUTION_ENVIRONMENT, file("room.webp", "image/webp", bytes));

        ArgumentCaptor<String> path = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> mime = ArgumentCaptor.forClass(String.class);
        verify(files).insert(path.capture(), mime.capture(), eq((long) bytes.length),
                eq(MediaPurpose.INSTITUTION_ENVIRONMENT), eq(OWNER.id()));
        assertThat(path.getValue()).endsWith(".webp");
        assertThat(mime.getValue()).isEqualTo("image/webp");
        assertThat(media.resource(new MediaFile(9, path.getValue(), "image/webp", bytes.length,
                "INSTITUTION_ENVIRONMENT", OWNER.id())).exists()).isTrue();
    }

    @Test
    void acceptsWebpBytesNamedAsJpeg() throws Exception {
        var response = media.upload(OWNER, MediaPurpose.INSTITUTION_ENVIRONMENT,
                file("1.jpeg", "image/jpeg", webp()));

        ArgumentCaptor<String> path = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> mime = ArgumentCaptor.forClass(String.class);
        verify(files).insert(path.capture(), mime.capture(), anyLong(),
                eq(MediaPurpose.INSTITUTION_ENVIRONMENT), eq(OWNER.id()));
        assertThat(response.mimeType()).isEqualTo("image/webp");
        assertThat(path.getValue()).endsWith(".webp");
        assertThat(mime.getValue()).isEqualTo("image/webp");
    }

    @Test
    void acceptsImageWithoutDeclaredContentType() throws Exception {
        var response = media.upload(OWNER, MediaPurpose.INSTITUTION_ENVIRONMENT,
                file("room.webp", null, webp()));

        assertThat(response.mimeType()).isEqualTo("image/webp");
    }

    @Test
    void rejectsStoredFileOutsideManagedExtensions() {
        assertThatThrownBy(() -> media.resource(new MediaFile(9,
                "01234567-89ab-cdef-0123-456789abcdef.gif", "image/gif", 1, "AVATAR", OWNER.id())))
                .isInstanceOfSatisfying(BusinessException.class,
                        failure -> assertThat(failure.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }

    @Test
    void rejectsUnsupportedImageFormats() {
        assertThatThrownBy(() -> media.upload(OWNER, MediaPurpose.INSTITUTION_ENVIRONMENT,
                file("room.gif", "image/gif", new byte[]{'G', 'I', 'F', '8', '9', 'a', 0})))
                .isInstanceOfSatisfying(BusinessException.class,
                        failure -> assertThat(failure.code()).isEqualTo(ErrorCode.FILE_TYPE_INVALID));
    }

    @Test
    void keepsPdfAndMp4RestrictedToTheirPurposes() throws Exception {
        byte[] pdf = "%PDF-1.4\n%%EOF\n".getBytes(StandardCharsets.US_ASCII);
        byte[] mp4 = {'\0', '\0', '\0', '\0', 'f', 't', 'y', 'p', 'i', 's', 'o', 'm'};
        assertThat(media.upload(OWNER, MediaPurpose.INSTITUTION_DOCUMENT,
                file("license.pdf", "application/pdf", pdf)).mimeType()).isEqualTo("application/pdf");
        assertThatThrownBy(() -> media.upload(OWNER, MediaPurpose.INSTITUTION_ENVIRONMENT,
                file("license.pdf", "application/pdf", pdf)))
                .isInstanceOfSatisfying(BusinessException.class,
                        failure -> assertThat(failure.code()).isEqualTo(ErrorCode.FILE_TYPE_INVALID));
        assertThatThrownBy(() -> media.upload(OWNER, MediaPurpose.INSTITUTION_ENVIRONMENT,
                file("tour.mp4", "video/mp4", mp4)))
                .isInstanceOfSatisfying(BusinessException.class,
                        failure -> assertThat(failure.code()).isEqualTo(ErrorCode.FILE_TYPE_INVALID));
    }

    private static MockMultipartFile file(String name, String contentType, byte[] bytes) {
        return new MockMultipartFile("file", name, contentType, bytes);
    }

    private static byte[] webp() {
        byte[] bytes = new byte[16];
        System.arraycopy("RIFF".getBytes(StandardCharsets.US_ASCII), 0, bytes, 0, 4);
        System.arraycopy("WEBP".getBytes(StandardCharsets.US_ASCII), 0, bytes, 8, 4);
        return bytes;
    }
}
