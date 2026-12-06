package com.pawneighbors.foster.booking.service;

import com.pawneighbors.foster.account.service.PetService;
import com.pawneighbors.foster.admin.model.PlatformSettingKey;
import com.pawneighbors.foster.admin.service.PlatformSettingService;
import com.pawneighbors.foster.booking.dto.OrderRequests;
import com.pawneighbors.foster.booking.dto.OrderResponses;
import com.pawneighbors.foster.booking.model.CancellationRule;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.common.model.StayRange;
import com.pawneighbors.foster.finance.model.Money;
import com.pawneighbors.foster.institution.entity.InstitutionEntity;
import com.pawneighbors.foster.institution.entity.ServicePackageEntity;
import com.pawneighbors.foster.institution.service.InstitutionSearchService;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
public class OrderQuoteService {
    private final PetService pets;
    private final InstitutionSearchService publicCatalog;
    private final PlatformSettingService settings;
    private final Clock clock;
    private final ObjectMapper json;

    public OrderQuoteService(PetService pets, InstitutionSearchService publicCatalog, PlatformSettingService settings,
                             Clock clock, ObjectMapper json) {
        this.pets = pets;
        this.publicCatalog = publicCatalog;
        this.settings = settings;
        this.clock = clock;
        this.json = json;
    }

    @Transactional(readOnly = true)
    public OrderResponses.Quote quote(CurrentActor actor, OrderRequests.Quote request) {
        var pet = pets.findOwnedPet(actor, request.petId());
        var service = publicCatalog.requirePublicPackage(request.serviceId());
        var institution = publicCatalog.requirePublicInstitution(service.institutionId());
        var range = request.range();
        checkEligibility(pet.archivedAt() != null, pet.species(), institution, service, range);
        if (!publicCatalog.availability(service.id(), range).bookable()) {
            throw new BusinessException(ErrorCode.NO_AVAILABILITY);
        }
        return calculate(pet.id(), institution, service, range);
    }

    void checkEligibility(boolean archivedPet, String species, InstitutionEntity institution,
                          ServicePackageEntity service, StayRange range) {
        if (archivedPet || !service.petSpecies().equals(species)) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        if (range.checkIn().isBefore(LocalDate.now(clock.withZone(ZoneId.of(institution.timeZone()))))) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
    }

    OrderResponses.Quote calculate(long petId, InstitutionEntity institution, ServicePackageEntity service, StayRange range) {
        var rule = service.cancellationRuleOverride() == null
                ? settings.get(PlatformSettingKey.DEFAULT_CANCELLATION_RULE)
                : json.readTree(service.cancellationRuleOverride());
        var terms = CancellationRule.from(rule);
        var total = Money.positive(service.nightlyPrice().multiply(BigDecimal.valueOf(range.nights())));
        var revision = json.writeValueAsString(java.util.List.of(institution.id(), service.id(), petId,
                range.checkIn().toString(), range.checkOut().toString(), institution.timeZone(), total.toPlainString(),
                terms.version(), terms.beforeCheckInRatio().stripTrailingZeros().toPlainString(),
                terms.afterCheckInRatio().stripTrailingZeros().toPlainString(), terms.roundingMode().name()));
        return new OrderResponses.Quote(Long.toString(institution.id()), Long.toString(service.id()), Long.toString(petId),
                service.name(), range.checkIn(), range.checkOut(), institution.timeZone(), (int) range.nights(), 1,
                service.nightlyPrice().toPlainString(), total.toPlainString(), "CNY", rule, digest(revision));
    }

    private static String digest(String revision) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(revision.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
