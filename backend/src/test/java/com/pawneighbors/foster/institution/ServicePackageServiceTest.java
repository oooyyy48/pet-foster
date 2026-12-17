package com.pawneighbors.foster.institution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.common.mapper.GeneratedIdMapper;
import com.pawneighbors.foster.institution.dto.request.ServicePackageRequest;
import com.pawneighbors.foster.institution.dto.response.ServicePackageResponse;
import com.pawneighbors.foster.institution.entity.InstitutionEntity;
import com.pawneighbors.foster.institution.entity.ServicePackageEntity;
import com.pawneighbors.foster.institution.mapper.ServicePackageMapper;
import com.pawneighbors.foster.institution.model.InstitutionStatus;
import com.pawneighbors.foster.institution.model.ServiceStatus;
import com.pawneighbors.foster.institution.service.InstitutionAccess;
import com.pawneighbors.foster.institution.service.ServicePackageMediaService;
import com.pawneighbors.foster.institution.service.ServicePackageService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.ObjectMapper;

class ServicePackageServiceTest {
    private static final CurrentActor OWNER = new CurrentActor(3, "19900009002", AccountRole.INSTITUTION);
    private static final InstitutionEntity INSTITUTION = new InstitutionEntity(5, 3, "爪邻", "介绍", "310100",
            "示例路", new BigDecimal("121.47"), new BigDecimal("31.23"), "GCJ02", "Asia/Shanghai",
            "联系人", "13900000000", "{}", InstitutionStatus.APPROVED, new BigDecimal("4.5"), 2);

    private final InstitutionAccess access = mock(InstitutionAccess.class);
    private final ServicePackageMapper packages = mock(ServicePackageMapper.class);
    private final ServicePackageMediaService packageMedia = mock(ServicePackageMediaService.class);
    private final GeneratedIdMapper ids = mock(GeneratedIdMapper.class);
    private final ObjectMapper json = new ObjectMapper();
    private final Clock clock = Clock.fixed(Instant.parse("2026-06-01T00:00:00Z"), ZoneOffset.UTC);
    private ServicePackageService services;

    @BeforeEach
    void setUp() {
        when(packageMedia.images(anyLong())).thenReturn(ServicePackageMediaService.Images.EMPTY);
        when(packageMedia.imagesByService(any())).thenReturn(Map.of());
        when(packageMedia.ownerUrls(any())).thenReturn(List.of());
        services = new ServicePackageService(access, packages, packageMedia, ids, json, clock);
    }

    @Test
    void createStoresNormalizedCancellationRule() {
        when(access.lockOwned(OWNER)).thenReturn(INSTITUTION);
        when(ids.lastInsertId()).thenReturn(9L);
        var storedRule = "{\"version\":1,\"beforeCheckInRatio\":0.8,\"afterCheckInRatio\":0.5,\"roundingMode\":\"HALF_UP\"}";
        when(packages.findOwned(5L, 9L)).thenReturn(packageEntity(ServiceStatus.INACTIVE, storedRule));

        var response = services.create(OWNER, request(new ServicePackageRequest.CancellationRuleOverride(
                null, new BigDecimal("0.80"), new BigDecimal("0.50"), null)));

        var rule = ArgumentCaptor.forClass(String.class);
        verify(packages).insert(eq(5L), any(ServicePackageRequest.class), rule.capture());
        assertThat(json.readTree(rule.getValue()).path("version").asInt()).isEqualTo(1);
        assertThat(json.readTree(rule.getValue()).path("beforeCheckInRatio").decimalValue())
                .isEqualByComparingTo("0.8");
        assertThat(json.readTree(rule.getValue()).path("roundingMode").asString()).isEqualTo("HALF_UP");
        assertThat(response.cancellationRuleOverride().path("afterCheckInRatio").decimalValue())
                .isEqualByComparingTo("0.5");
    }

    @Test
    void createStoresSelectedImagesAndReturnsOwnerUrls() {
        when(access.lockOwned(OWNER)).thenReturn(INSTITUTION);
        when(ids.lastInsertId()).thenReturn(9L);
        when(packages.findOwned(5L, 9L)).thenReturn(packageEntity(ServiceStatus.INACTIVE, null));
        when(packageMedia.images(9L)).thenReturn(
                new ServicePackageMediaService.Images(List.of(11L, 12L), List.of(21L)));
        when(packageMedia.ownerUrls(List.of(11L, 12L)))
                .thenReturn(List.of("/api/v1/media/11", "/api/v1/media/12"));
        when(packageMedia.ownerUrls(List.of(21L))).thenReturn(List.of("/api/v1/media/21"));

        var response = services.create(OWNER, new ServicePackageRequest("猫咪寄养", "CAT", new BigDecimal("60.00"),
                2, "描述", null, List.of(11L, 12L), List.of(21L)));

        verify(packageMedia).replace(OWNER, 9L, List.of(11L, 12L), List.of(21L));
        assertThat(response.environmentImages()).containsExactly("/api/v1/media/11", "/api/v1/media/12");
        assertThat(response.foodImages()).containsExactly("/api/v1/media/21");
    }

    @Test
    void rejectsOutOfRangeCancellationRatio() {
        when(access.lockOwned(OWNER)).thenReturn(INSTITUTION);

        assertThatThrownBy(() -> services.create(OWNER, request(new ServicePackageRequest.CancellationRuleOverride(
                null, new BigDecimal("1.2"), new BigDecimal("0.5"), null))))
                .isInstanceOfSatisfying(BusinessException.class,
                        failure -> assertThat(failure.code()).isEqualTo(ErrorCode.INVALID_REQUEST));
        verify(packages, never()).insert(anyLong(), any(), any());
    }

    @Test
    void requiresBookableCapacityBeforeActivation() {
        when(access.lockOwned(OWNER)).thenReturn(INSTITUTION);
        when(packages.lockOwned(5L, 9L)).thenReturn(packageEntity(ServiceStatus.INACTIVE, null));
        when(packages.countBookableDays(eq(9L), eq(LocalDate.of(2026, 6, 1)), eq(LocalDate.of(2026, 7, 1))))
                .thenReturn(0);

        assertThatThrownBy(() -> services.setStatus(OWNER, 9L, ServiceStatus.ACTIVE))
                .isInstanceOfSatisfying(BusinessException.class,
                        failure -> assertThat(failure.code()).isEqualTo(ErrorCode.SERVICE_NOT_BOOKABLE));
        verify(packages, never()).changeStatus(anyLong(), any());
    }

    @Test
    void activatesWhenCapacityIsBookable() {
        when(access.lockOwned(OWNER)).thenReturn(INSTITUTION);
        when(packages.lockOwned(5L, 9L)).thenReturn(packageEntity(ServiceStatus.INACTIVE, null));
        when(packages.countBookableDays(eq(9L), eq(LocalDate.of(2026, 6, 1)), eq(LocalDate.of(2026, 7, 1))))
                .thenReturn(3);
        when(packages.findOwned(5L, 9L)).thenReturn(packageEntity(ServiceStatus.ACTIVE, null));

        var response = services.setStatus(OWNER, 9L, ServiceStatus.ACTIVE);

        verify(packages).changeStatus(9L, ServiceStatus.ACTIVE);
        assertThat(response.status()).isEqualTo(ServiceStatus.ACTIVE);
    }

    @Test
    void refusesArchiveWhenOpenOrdersExist() {
        when(access.lockOwned(OWNER)).thenReturn(INSTITUTION);
        when(packages.lockOwned(5L, 9L)).thenReturn(packageEntity(ServiceStatus.ACTIVE, null));
        when(packages.countOpenOrders(9L)).thenReturn(2);

        assertThatThrownBy(() -> services.archive(OWNER, 9L))
                .isInstanceOfSatisfying(BusinessException.class,
                        failure -> assertThat(failure.code()).isEqualTo(ErrorCode.SERVICE_HAS_OPEN_ORDERS));
        verify(packages, never()).archive(anyLong(), anyLong());
    }

    @Test
    void archiveAndRestoreToggleArchivedPackage() {
        when(access.lockOwned(OWNER)).thenReturn(INSTITUTION);
        when(packages.lockOwned(5L, 9L)).thenReturn(packageEntity(ServiceStatus.ACTIVE, null));
        when(packages.countOpenOrders(9L)).thenReturn(0);
        when(packages.findArchived(5L, 9L)).thenReturn(new ServicePackageEntity(9, 5, "猫咪", "CAT",
                new BigDecimal("60.00"), 2, "描述", ServiceStatus.INACTIVE, LocalDateTime.now(), null));

        var archivedResponse = services.archive(OWNER, 9L);
        verify(packages).archive(5L, 9L);
        assertThat(archivedResponse.status()).isEqualTo(ServiceStatus.INACTIVE);

        when(packages.lockArchived(5L, 9L)).thenReturn(new ServicePackageEntity(9, 5, "猫咪", "CAT",
                new BigDecimal("60.00"), 2, "描述", ServiceStatus.INACTIVE, LocalDateTime.now(), null));
        when(packages.findOwned(5L, 9L)).thenReturn(packageEntity(ServiceStatus.INACTIVE, null));

        var restoredResponse = services.restore(OWNER, 9L);
        verify(packages).restore(5L, 9L);
        assertThat(restoredResponse.status()).isEqualTo(ServiceStatus.INACTIVE);
    }

    @Test
    void listIncludesBookableDaysAndArchivedListOmitsIt() {
        when(access.getOwned(OWNER)).thenReturn(INSTITUTION);
        var page = new Page<ServicePackageEntity>(1, 20);
        page.setRecords(List.of(packageEntity(ServiceStatus.ACTIVE, null)));
        page.setTotal(1);
        when(packages.list(any(), eq(5L))).thenReturn(page);
        when(packages.coverage(eq(List.of(9L)), eq(LocalDate.of(2026, 6, 1)), eq(LocalDate.of(2026, 7, 1))))
                .thenReturn(List.of(new ServicePackageMapper.CoverageRow(9L, 5L)));

        var result = services.list(OWNER, 1, 20, false);

        assertThat(result.items()).hasSize(1);
        assertThat(result.items().getFirst().bookableDays()).isEqualTo(5);

        var archivedPage = new Page<ServicePackageEntity>(1, 20);
        archivedPage.setRecords(List.of(new ServicePackageEntity(9, 5, "猫咪", "CAT", new BigDecimal("60.00"),
                2, "描述", ServiceStatus.INACTIVE, LocalDateTime.now(), null)));
        archivedPage.setTotal(1);
        when(packages.listArchived(any(), eq(5L))).thenReturn(archivedPage);

        var archivedResult = services.list(OWNER, 1, 20, true);

        assertThat(archivedResult.items().getFirst().bookableDays()).isNull();
    }

    private static ServicePackageRequest request(ServicePackageRequest.CancellationRuleOverride override) {
        return new ServicePackageRequest("猫咪寄养", "CAT", new BigDecimal("60.00"), 2, "描述", override, null, null);
    }

    private static ServicePackageEntity packageEntity(ServiceStatus status, String cancellationRule) {
        return new ServicePackageEntity(9, 5, "猫咪寄养", "CAT", new BigDecimal("60.00"), 2, "描述", status, null,
                cancellationRule);
    }
}
