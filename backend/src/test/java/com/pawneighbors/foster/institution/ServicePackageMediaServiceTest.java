package com.pawneighbors.foster.institution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.institution.mapper.ServicePackageMediaMapper;
import com.pawneighbors.foster.institution.mapper.ServicePackageMediaMapper.MediaLink;
import com.pawneighbors.foster.institution.service.ServicePackageMediaService;
import com.pawneighbors.foster.institution.service.ServicePackageMediaService.Images;
import com.pawneighbors.foster.media.entity.MediaFile;
import com.pawneighbors.foster.media.model.MediaPurpose;
import com.pawneighbors.foster.media.service.MediaService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ServicePackageMediaServiceTest {
    private static final CurrentActor OWNER = new CurrentActor(3, "19900009002", AccountRole.INSTITUTION);

    private final ServicePackageMediaMapper mediaLinks = mock(ServicePackageMediaMapper.class);
    private final MediaService files = mock(MediaService.class);
    private final ServicePackageMediaService service = new ServicePackageMediaService(mediaLinks, files);

    @BeforeEach
    void setUp() {
        when(mediaLinks.attachedServiceId(anyLong())).thenReturn(null);
    }

    @Test
    void groupsAttachedImagesByServiceAndKeepsSortOrder() {
        when(mediaLinks.findByServiceIds(List.of(9L, 8L))).thenReturn(List.of(
                new MediaLink(9, 12, "ENVIRONMENT", 1),
                new MediaLink(9, 11, "ENVIRONMENT", 0),
                new MediaLink(8, 31, "FOOD", 0),
                new MediaLink(9, 21, "FOOD", 0)));

        assertThat(service.imagesByService(List.of(9L, 8L))).containsExactlyInAnyOrderEntriesOf(Map.of(
                9L, new Images(List.of(12L, 11L), List.of(21L)),
                8L, new Images(List.of(), List.of(31L))));
    }

    @Test
    void replacesBothGroupsAndKeepsRequestOrder() {
        service.replace(OWNER, 9L, List.of(12L, 11L), List.of(21L));

        var lockOrder = inOrder(files);
        lockOrder.verify(files).requireOwnedUpload(OWNER.id(), 11L, MediaPurpose.SERVICE_PACKAGE_IMAGE);
        lockOrder.verify(files).requireOwnedUpload(OWNER.id(), 12L, MediaPurpose.SERVICE_PACKAGE_IMAGE);
        lockOrder.verify(files).requireOwnedUpload(OWNER.id(), 21L, MediaPurpose.SERVICE_PACKAGE_IMAGE);
        var writes = inOrder(mediaLinks);
        writes.verify(mediaLinks).remove(9L);
        writes.verify(mediaLinks).insert(9L, 12L, "ENVIRONMENT", 0);
        writes.verify(mediaLinks).insert(9L, 11L, "ENVIRONMENT", 1);
        writes.verify(mediaLinks).insert(9L, 21L, "FOOD", 0);
    }

    @Test
    void allowsRetainingAFileAlreadyAttachedToTheSamePackage() {
        when(mediaLinks.attachedServiceId(11L)).thenReturn(9L);

        service.replace(OWNER, 9L, List.of(11L), null);

        verify(mediaLinks).remove(9L);
        verify(mediaLinks).insert(9L, 11L, "ENVIRONMENT", 0);
    }

    @Test
    void clearsBothGroupsWhenListsAreEmpty() {
        service.replace(OWNER, 9L, null, List.of());

        verify(mediaLinks).remove(9L);
        verify(mediaLinks, never()).insert(anyLong(), anyLong(), any(), anyInt());
    }

    @Test
    void rejectsDuplicatesAcrossGroupsBeforeLockingOrWriting() {
        assertThatThrownBy(() -> service.replace(OWNER, 9L, List.of(11L), List.of(11L)))
                .isInstanceOfSatisfying(BusinessException.class,
                        failure -> assertThat(failure.code()).isEqualTo(ErrorCode.INVALID_REQUEST));

        verifyNoInteractions(files);
        verify(mediaLinks, never()).remove(anyLong());
    }

    @Test
    void rejectsMoreThanSixImagesInAGroup() {
        assertThatThrownBy(() -> service.replace(OWNER, 9L,
                List.of(1L, 2L, 3L, 4L, 5L, 6L, 7L), List.of()))
                .isInstanceOfSatisfying(BusinessException.class,
                        failure -> assertThat(failure.code()).isEqualTo(ErrorCode.INVALID_REQUEST));

        verifyNoInteractions(files);
        verify(mediaLinks, never()).remove(anyLong());
    }

    @Test
    void refusesAFileAttachedToAnotherPackageWithoutChangingCurrentImages() {
        when(mediaLinks.attachedServiceId(11L)).thenReturn(8L);

        assertThatThrownBy(() -> service.replace(OWNER, 9L, List.of(11L), List.of()))
                .isInstanceOfSatisfying(BusinessException.class,
                        failure -> assertThat(failure.code()).isEqualTo(ErrorCode.STATE_CONFLICT));

        verify(mediaLinks, never()).remove(anyLong());
        verify(mediaLinks, never()).insert(anyLong(), anyLong(), any(), anyInt());
    }

    @Test
    void exposesPublicFilesOnlyThroughThePublicLookup() {
        var file = new MediaFile(11, "photo.png", "image/png", 10, "SERVICE_PACKAGE_IMAGE", OWNER.id());
        when(mediaLinks.findPublic(9L, 11L)).thenReturn(file);

        assertThat(service.requirePublicFile(9L, 11L)).isEqualTo(file);
        assertThatThrownBy(() -> service.requirePublicFile(9L, 99L))
                .isInstanceOfSatisfying(BusinessException.class,
                        failure -> assertThat(failure.code()).isEqualTo(ErrorCode.NOT_FOUND));
    }
}
