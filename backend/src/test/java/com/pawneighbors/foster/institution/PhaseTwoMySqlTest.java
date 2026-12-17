package com.pawneighbors.foster.institution;

import static org.assertj.core.api.Assertions.assertThat;

import com.pawneighbors.foster.media.mapper.MediaFileMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@EnabledIfEnvironmentVariable(named = "FOSTER_TEST_DB_URL", matches = "jdbc:mysql:.+")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "foster.jwt.secret=phase-two-integration-test-only-secret")
class PhaseTwoMySqlTest {
    private static final String ADMIN = phone();
    private static final String PASSWORD = "local-test-only-Stage2";
    private static final String PNG = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aFxsAAAAASUVORK5CYII=";
    @TempDir static Path uploads;

    @DynamicPropertySource
    static void testProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("FOSTER_TEST_DB_URL"));
        registry.add("spring.datasource.username", () -> System.getenv().getOrDefault("FOSTER_TEST_DB_USER", "root"));
        registry.add("spring.datasource.password", () -> System.getenv().getOrDefault("FOSTER_TEST_DB_PASSWORD", ""));
        registry.add("foster.bootstrap.admin-phone", () -> ADMIN);
        registry.add("foster.bootstrap.admin-password", () -> PASSWORD);
        registry.add("foster.upload-root", () -> uploads.toString());
    }

    @LocalServerPort int port;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired MediaFileMapper mediaFiles;
    private final HttpClient http = HttpClient.newHttpClient();

    @Test
    void workflowUsesOnePackageAcrossAllFiltersAndPreservesReviewHistory() throws Exception {
        var admin = login(ADMIN);
        var owner = registerAndLogin("INSTITUTION");
        var other = registerAndLogin("INSTITUTION");
        var keyword = "阶段二" + ThreadLocalRandom.current().nextInt(1000000);
        var profile = new java.util.HashMap<>(Map.of("name", keyword, "description", "宠物托管", "cityCode", "310100",
                "address", "示例路 4 号", "longitude", 121.473701, "latitude", 31.230416, "timeZone", "Asia/Shanghai",
                "contactName", "联系人", "contactPhone", "19900009002", "openingHours", Map.of("MON", "09:00-18:00")));
        profile.put("coordinateSystem", "GCJ02");
        byte[] pdf = "%PDF-1.4\n%%EOF\n".getBytes(StandardCharsets.UTF_8);
        upload(owner, "INSTITUTION_DOCUMENT", "file.pdf", "application/pdf", new byte[]{1, 2, 3}, 415);
        var file = upload(owner, "INSTITUTION_DOCUMENT", "file.pdf", "application/pdf", pdf, 201).path("id").asString();
        assertThat(raw("GET", "/media/" + file, null, null, null).statusCode()).isEqualTo(401);
        assertThat(raw("GET", "/media/" + file, admin, null, null).statusCode()).isEqualTo(404);
        var payload = Map.of("profile", profile, "documents", List.of(Map.of("documentType", "LICENSE", "fileId", file)));
        send("POST", "/institution/review-submissions", other, payload, 404);
        var first = send("POST", "/institution/review-submissions", owner, payload, 201);
        String institutionId = first.path("institutionId").asString();
        String firstId = first.path("id").asString();
        assertThat(send("GET", "/admin/institutions/reviews", admin, null, 200).path("total").asLong()).isPositive();
        assertThat(raw("GET", "/media/" + file, admin, null, null).body()).contains("%PDF-1.4");
        assertThat(raw("GET", "/media/" + file, other, null, null).statusCode()).isEqualTo(404);
        send("GET", "/institutions/" + institutionId, null, null, 404);
        send("POST", "/institution/review-submissions", owner, payload, 409);

        String cats = createPackage(owner, "CAT", 60);
        String catsSecond = createPackage(owner, "CAT", 70);
        assertThat(send("GET", "/institution/services", owner, null, 200).path("total").asInt()).isEqualTo(2);
        String dogs = createPackage(owner, "DOG", 80);
        send("PATCH", "/institution/services/" + cats + "/status", owner, Map.of("status", "ACTIVE"), 409);
        decide(admin, firstId, "REJECTED");
        var second = send("POST", "/institution/review-submissions", owner, payload, 201);
        var secondId = second.path("id").asString();
        db.update("UPDATE institution_review SET submitted_at='2005-01-01 00:00:00' WHERE id=?", secondId);
        var dashboard = send("GET", "/admin/dashboard/overview", admin, null, 200);
        assertThat(dashboard.path("overview").path("pendingInstitutions").asLong()).isEqualTo(
                send("GET", "/admin/institutions/reviews", admin, null, 200).path("total").asLong());
        var preview = dashboard.path("todos").path("institutionReviews").get(0);
        assertThat(preview.path("id").asString()).isEqualTo(secondId);
        assertThat(preview.path("label").asString()).isEqualTo(keyword);
        assertThat(preview.path("queuedAt").asString()).isEqualTo("2005-01-01T00:00:00Z");
        assertThat(preview.has("profileSnapshot")).isFalse();
        assertThat(second.path("submissionNo").asInt()).isEqualTo(2);
        var compared = send("GET", "/admin/institutions/reviews/" + secondId, admin, null, 200);
        assertThat(compared.path("reviewType").asString()).isEqualTo("ONBOARDING");
        assertThat(compared.path("previousLocation").path("address").asString()).isEqualTo("示例路 4 号");
        send("PATCH", "/admin/institutions/reviews/" + firstId, admin, Map.of("decision", "APPROVED", "note", "重复"), 409);
        decide(admin, secondId, "APPROVED");
        assertThat(send("GET", "/institution/review-submissions", owner, null, 200).path("total").asLong()).isEqualTo(2);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM institution_document WHERE file_id = ?", Integer.class, file)).isEqualTo(2);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM notification_outbox WHERE resource_id IN (?, ?) AND resource_type = 'INSTITUTION_REVIEW'",
                Integer.class, firstId, secondId)).isGreaterThanOrEqualTo(4);
        assertThat(db.queryForObject("SELECT COUNT(*) FROM admin_audit_log WHERE resource_type = 'INSTITUTION_REVIEW' AND resource_id IN (?, ?)",
                Integer.class, firstId, secondId)).isEqualTo(2);

        var image = upload(owner, "INSTITUTION_ENVIRONMENT", "photo.png", "image/png", Base64.getDecoder().decode(PNG), 201);
        String imageId = image.path("id").asString();
        String imageUrl = "/institutions/" + institutionId + "/media/" + imageId;
        assertThat(raw("GET", imageUrl, null, null, null).statusCode()).isEqualTo(404);
        send("PUT", "/institution/profile/environment-media", owner, Map.of("fileIds", List.of(imageId)), 200);
        assertThat(raw("GET", imageUrl, null, null, null).statusCode()).isEqualTo(200);
        assertThat(raw("GET", "/institutions/" + institutionId + "/media/" + file, null, null, null).statusCode()).isEqualTo(404);
        var detail = send("GET", "/institutions/" + institutionId, null, null, 200);
        assertThat(detail.path("contactPhone").isMissingNode()).isTrue();
        try (var files = Files.list(uploads)) {
            assertThat(files.count()).isGreaterThanOrEqualTo(2);
        }

        LocalDate start = LocalDate.now().plusDays(10);
        LocalDate next = start.plusDays(1);
        LocalDate end = start.plusDays(2);
        setDays(owner, cats, start, next, null, 200);
        setDays(owner, catsSecond, next, end, null, 200);
        setDays(owner, dogs, start, end, 3, 200);
        for (String id : List.of(cats, catsSecond, dogs)) {
            send("PATCH", "/institution/services/" + id + "/status", owner, Map.of("status", "ACTIVE"), 200);
        }
        var dateQuery = "&checkIn=" + start + "&checkOut=" + end;
        String search = "/institutions?cityCode=310100&petSpecies=CAT&minPrice=50&maxPrice=70" + dateQuery;
        String publicSearch = search + "&keyword=" + java.net.URLEncoder.encode(keyword, StandardCharsets.UTF_8);
        assertThat(send("GET", publicSearch, null, null, 200).path("total").asLong()).isZero();
        assertThat(send("GET", "/services/" + cats + "/availability?" + dateQuery.substring(1),
                null, null, 200).path("bookable").asBoolean()).isFalse();

        setDays(owner, cats, next, end, 1, 200);
        db.update("UPDATE service_capacity_day SET reserved = 1 WHERE service_id = ? AND stay_date = ?", cats, next);
        assertThat(send("GET", publicSearch, null, null, 200).path("total").asLong()).isZero();
        setDays(owner, cats, start, end, 0, 409);
        assertThat(db.queryForObject("SELECT capacity FROM service_capacity_day WHERE service_id = ? AND stay_date = ?",
                Integer.class, cats, start)).isEqualTo(2);
        setDays(owner, cats, next, end, 2, 200);
        String nearby = publicSearch + "&longitude=121.473701&latitude=31.230416&radiusKm=1&sort=DISTANCE";
        send("GET", nearby, null, null, 400);
        var result = send("GET", nearby + "&coordinateSystem=GCJ02",
                null, null, 200);
        assertThat(result.path("total").asLong()).isEqualTo(1);
        assertThat(result.path("items").get(0).path("id").asString()).isEqualTo(institutionId);
        assertThat(result.path("items").get(0).path("coverImage").asString()).isEqualTo("/api/v1" + imageUrl);
        assertThat(result.path("items").get(0).path("summary").asString()).isNotBlank();
        String geo = publicSearch + "&coordinateSystem=GCJ02";
        String bounds = "&west=121.45&east=121.49&south=31.20&north=31.25";
        assertThat(send("GET", geo + bounds, null, null, 200).path("total").asLong()).isEqualTo(1);
        assertThat(send("GET", geo + bounds + "&page=2&pageSize=1", null, null, 200).path("items").size()).isZero();
        assertThat(send("GET", geo + "&west=121.48&east=121.49&south=31.20&north=31.25",
                null, null, 200).path("total").asLong()).isZero();
        send("GET", geo + "&west=121.45", null, null, 400);
        send("GET", geo + "&west=121.49&east=121.45&south=31.20&north=31.25", null, null, 400);
        send("GET", geo + bounds + "&latitude=31.23&longitude=121.47", null, null, 400);
        db.update("UPDATE institution SET coordinate_system = 'LEGACY_UNVERIFIED' WHERE id = ?", institutionId);
        var legacy = send("GET", publicSearch, null, null, 200).path("items").get(0);
        assertThat(legacy.path("coordinateSystem").asString()).isEqualTo("LEGACY_UNVERIFIED");
        assertThat(legacy.path("longitude").asDouble()).isEqualTo(121.473701);
        assertThat(send("GET", geo + bounds, null, null, 200).path("total").asLong()).isZero();
        assertThat(send("GET", nearby + "&coordinateSystem=GCJ02", null, null, 200).path("total").asLong()).isZero();

        assertThat(send("GET", "/institution/location-change-requests/latest", owner, null, 200).isNull()).isTrue();
        var edited = new java.util.HashMap<>(profile);
        edited.put("address", "新址 12 号");
        send("PUT", "/institution/profile", owner, edited, 409);
        var change = Map.of("address", "新址 12 号", "cityCode", "310101", "longitude", 121.48,
                "latitude", 31.232, "coordinateSystem", "GCJ02");
        send("POST", "/institution/location-change-requests", other, change, 404);
        var draft = send("POST", "/institution/location-change-requests", owner, change, 201);
        var draftId = draft.path("id").asString();
        assertThat(draft.path("reviewType").asString()).isEqualTo("LOCATION_CHANGE");
        assertThat(draft.path("documents").size()).isZero();
        assertThat(draft.path("previousLocation").path("coordinateSystem").asString()).isEqualTo("LEGACY_UNVERIFIED");
        send("POST", "/institution/location-change-requests", owner, change, 409);
        assertThat(send("GET", "/institutions/" + institutionId, null, null, 200).path("address").asString()).isEqualTo("示例路 4 号");
        decide(admin, draftId, "REJECTED");
        assertThat(send("GET", "/institution/location-change-requests/latest", owner, null, 200)
                .path("status").asString()).isEqualTo("REJECTED");
        var retry = send("POST", "/institution/location-change-requests", owner, change, 201);
        profile.put("description", "改址待审期间更新的介绍");
        profile.put("coordinateSystem", "LEGACY_UNVERIFIED");
        send("PUT", "/institution/profile", owner, profile, 200);
        decide(admin, retry.path("id").asString(), "APPROVED");
        var moved = send("GET", "/institutions/" + institutionId, null, null, 200);
        assertThat(moved.path("address").asString()).isEqualTo("新址 12 号");
        assertThat(moved.path("coordinateSystem").asString()).isEqualTo("GCJ02");
        assertThat(moved.path("description").asString()).isEqualTo("改址待审期间更新的介绍");
        assertThat(send("GET", geo + bounds, null, null, 200).path("total").asLong()).isZero(); // old city no longer matches
        publicSearch = publicSearch.replace("310100", "310101");
        var availability = send("GET", "/services/" + cats + "/availability?" + dateQuery.substring(1), null, null, 200);
        assertThat(availability.path("bookable").asBoolean()).isTrue();
        assertThat(availability.path("available").asInt()).isEqualTo(1);
        assertThat(availability.path("days").size()).isEqualTo(2);
        assertThat(send("GET", publicSearch + "&sort=PRICE", null, null, 200)
                .path("items").get(0).path("minNightlyPrice").asString()).isEqualTo("60.00");
        send("PUT", "/institution/services/" + cats, owner,
                Map.of("name", "调整后", "petSpecies", "CAT", "nightlyPrice", 100, "defaultCapacity", 5, "description", "示例服务"), 200);
        setDays(owner, cats, start, end.plusDays(1), null, 200);
        var privateDays = send("GET", "/institution/services/" + cats + "/capacity-days?checkIn=" + start
                + "&checkOut=" + end.plusDays(1), owner, null, 200);
        assertThat(privateDays.get(0).path("capacity").asInt()).isEqualTo(2);
        assertThat(privateDays.get(2).path("capacity").asInt()).isEqualTo(5);
        assertThat(send("GET", publicSearch, null, null, 200).path("total").asLong()).isZero();
        send("PATCH", "/institution/services/" + cats + "/status", owner, Map.of("status", "INACTIVE"), 200);
        send("GET", "/services/" + cats, null, null, 404);
        send("PATCH", "/institution/services/" + cats + "/status", owner, Map.of("status", "ACTIVE"), 200);

        long ownerId = db.queryForObject("SELECT owner_account_id FROM institution WHERE id = ?", Long.class, institutionId);
        send("PATCH", "/admin/accounts/" + ownerId + "/status", admin, Map.of("status", "DISABLED", "reason", "验证"), 200);
        send("GET", "/institutions/" + institutionId, null, null, 404);
        send("GET", "/services/" + cats, null, null, 404);
        assertThat(raw("GET", imageUrl, null, null, null).statusCode()).isEqualTo(404);
    }

    @Test
    void customersOnlyManageTheirOwnProfileAndPets() throws Exception {
        String owner = registerAndLogin("CUSTOMER");
        String other = registerAndLogin("CUSTOMER");
        var avatar = upload(owner, "AVATAR", "avatar.png", "image/png", Base64.getDecoder().decode(PNG), 201);
        var update = Map.of("nickname", "寄养用户", "email", "test@example.com", "avatarFileId", avatar.path("id").asString(),
                "contactPreference", "EMAIL");
        send("PUT", "/me/profile", other, update, 404);
        assertThat(send("PUT", "/me/profile", owner, update, 200).path("nickname").asString()).isEqualTo("寄养用户");
        assertThat(send("GET", "/me/profile", owner, null, 200).path("contactPreference").asString()).isEqualTo("EMAIL");

        var pet = Map.of("name", "猫咪", "species", "CAT", "weightKg", 3.5, "birthDate", "2020-01-01");
        String id = send("POST", "/pets", owner, pet, 201).path("id").asString();
        send("GET", "/pets/" + id, other, null, 404);
        send("PUT", "/pets/" + id, owner, Map.of("name", "猫咪二", "species", "CAT"), 200);
        assertThat(send("GET", "/pets", owner, null, 200).path("total").asInt()).isEqualTo(1);
        send("DELETE", "/pets/" + id, owner, null, 200);
        assertThat(send("GET", "/pets", owner, null, 200).path("total").asInt()).isZero();
        assertThat(send("GET", "/pets?includeArchived=true", owner, null, 200).path("total").asInt()).isEqualTo(1);
        send("PUT", "/pets/" + id, owner, pet, 409);
    }

    @Test
    void packageRulesArchiveAndCoverageFollowProductRules() throws Exception {
        var owner = registerAndLogin("INSTITUTION");
        var admin = login(ADMIN);
        var keyword = "规则套餐" + ThreadLocalRandom.current().nextInt(1000000);
        var profile = new java.util.HashMap<>(Map.of(
                "name", keyword, "description", "规则验证", "cityCode", "310100", "address", "规则路 1 号",
                "longitude", 121.473701, "latitude", 31.230416, "timeZone", "Asia/Shanghai",
                "contactName", "规则联系人", "contactPhone", "19900009002",
                "openingHours", Map.of("MON", "09:00-18:00")));
        profile.put("coordinateSystem", "GCJ02");
        byte[] pdf = "%PDF-1.4\n%%EOF\n".getBytes(StandardCharsets.UTF_8);
        var document = upload(owner, "INSTITUTION_DOCUMENT", "license.pdf", "application/pdf", pdf, 201).path("id").asString();
        var submission = send("POST", "/institution/review-submissions", owner,
                Map.of("profile", profile, "documents", List.of(Map.of("documentType", "LICENSE", "fileId", document))), 201);
        decide(admin, submission.path("id").asString(), "APPROVED");

        var created = send("POST", "/institution/services", owner, Map.of(
                "name", keyword, "petSpecies", "CAT", "nightlyPrice", "50.00", "defaultCapacity", 2,
                "description", "规则验证", "cancellationRuleOverride",
                Map.of("beforeCheckInRatio", 0.75, "afterCheckInRatio", 0.25)), 201);
        String serviceId = created.path("id").asString();
        assertThat(created.path("cancellationRuleOverride").path("beforeCheckInRatio").decimalValue())
                .isEqualByComparingTo("0.75");

        var updated = send("PUT", "/institution/services/" + serviceId, owner, Map.of(
                "name", keyword, "petSpecies", "CAT", "nightlyPrice", "50.00", "defaultCapacity", 2,
                "description", "规则验证"), 200);
        assertThat(updated.path("cancellationRuleOverride").isNull()).isTrue();

        send("PATCH", "/institution/services/" + serviceId + "/status", owner, Map.of("status", "ACTIVE"), 409);

        LocalDate start = LocalDate.now().plusDays(2);
        setDays(owner, serviceId, start, start.plusDays(5), null, 200);
        send("PATCH", "/institution/services/" + serviceId + "/status", owner, Map.of("status", "ACTIVE"), 200);
        var listed = send("GET", "/institution/services", owner, null, 200);
        assertThat(listed.path("items").get(0).path("bookableDays").asInt()).isEqualTo(5);

        send("DELETE", "/institution/services/" + serviceId, owner, null, 200);
        assertThat(send("GET", "/institution/services", owner, null, 200).path("total").asLong()).isZero();
        var archived = send("GET", "/institution/services?archived=true", owner, null, 200);
        assertThat(archived.path("total").asLong()).isEqualTo(1);
        assertThat(archived.path("items").get(0).path("status").asString()).isEqualTo("INACTIVE");

        send("POST", "/institution/services/" + serviceId + "/restore", owner, null, 200);
        assertThat(send("GET", "/institution/services", owner, null, 200).path("total").asLong()).isEqualTo(1);
    }

    @Test
    void packageImagesFollowPackageVisibilityAndOwnership() throws Exception {
        var owner = registerAndLogin("INSTITUTION");
        var otherOwner = registerAndLogin("INSTITUTION");
        var admin = login(ADMIN);
        var keyword = "图片套餐" + ThreadLocalRandom.current().nextInt(1000000);
        var profile = new java.util.HashMap<>(Map.of(
                "name", keyword, "description", "图片验证", "cityCode", "310100", "address", "图片路 1 号",
                "longitude", 121.473701, "latitude", 31.230416, "timeZone", "Asia/Shanghai",
                "contactName", "图片联系人", "contactPhone", "19900009002",
                "openingHours", Map.of("MON", "09:00-18:00")));
        profile.put("coordinateSystem", "GCJ02");
        var document = upload(owner, "INSTITUTION_DOCUMENT", "license.pdf", "application/pdf",
                "%PDF-1.4\n%%EOF\n".getBytes(StandardCharsets.UTF_8), 201).path("id").asString();
        var submission = send("POST", "/institution/review-submissions", owner,
                Map.of("profile", profile, "documents", List.of(Map.of("documentType", "LICENSE", "fileId", document))), 201);
        decide(admin, submission.path("id").asString(), "APPROVED");
        String institutionId = submission.path("institutionId").asString();
        byte[] png = Base64.getDecoder().decode(PNG);
        String environment = upload(owner, "SERVICE_PACKAGE_IMAGE", "room.png", "image/png", png, 201).path("id").asString();
        String food = upload(owner, "SERVICE_PACKAGE_IMAGE", "meal.png", "image/png", png, 201).path("id").asString();
        String orphan = upload(owner, "SERVICE_PACKAGE_IMAGE", "orphan.png", "image/png", png, 201).path("id").asString();
        String wrongPurpose = upload(owner, "INSTITUTION_ENVIRONMENT", "profile.png", "image/png", png, 201).path("id").asString();
        String foreign = upload(otherOwner, "SERVICE_PACKAGE_IMAGE", "foreign.png", "image/png", png, 201).path("id").asString();

        var packageBody = new java.util.HashMap<>(Map.of(
                "name", keyword, "petSpecies", "CAT", "nightlyPrice", "50.00", "defaultCapacity", 2,
                "description", "图片验证", "environmentFileIds", List.of(environment), "foodFileIds", List.of(food)));
        var created = send("POST", "/institution/services", owner, packageBody, 201);
        String serviceId = created.path("id").asString();
        assertThat(created.path("environmentImages").size()).isEqualTo(1);
        assertThat(created.path("environmentImages").get(0).asString()).isEqualTo("/api/v1/media/" + environment);
        assertThat(created.path("foodImages").size()).isEqualTo(1);
        assertThat(created.path("foodImages").get(0).asString()).isEqualTo("/api/v1/media/" + food);
        assertThat(mediaFiles.isUnbound(Long.parseLong(environment))).isFalse();
        assertThat(mediaFiles.isUnbound(Long.parseLong(orphan))).isTrue();
        assertThat(raw("GET", "/media/" + environment, owner, null, null).statusCode()).isEqualTo(200);
        assertThat(raw("GET", "/media/" + environment, otherOwner, null, null).statusCode()).isEqualTo(404);
        assertThat(raw("GET", "/services/" + serviceId + "/media/" + environment, null, null, null).statusCode()).isEqualTo(404);

        var invalidBody = new java.util.HashMap<>(packageBody);
        invalidBody.put("environmentFileIds", List.of(wrongPurpose));
        send("PUT", "/institution/services/" + serviceId, owner, invalidBody, 404);
        invalidBody.put("environmentFileIds", List.of(foreign));
        send("PUT", "/institution/services/" + serviceId, owner, invalidBody, 404);
        invalidBody.put("environmentFileIds", List.of(environment));
        invalidBody.put("foodFileIds", List.of(environment));
        send("PUT", "/institution/services/" + serviceId, owner, invalidBody, 400);
        invalidBody.put("foodFileIds", List.of(food));
        invalidBody.put("environmentFileIds", List.of(1, 2, 3, 4, 5, 6, 7));
        send("PUT", "/institution/services/" + serviceId, owner, invalidBody, 400);
        var duplicateBody = new java.util.HashMap<>(Map.of(
                "name", keyword + "二", "petSpecies", "CAT", "nightlyPrice", "60.00", "defaultCapacity", 1,
                "description", "图片验证", "environmentFileIds", List.of(environment)));
        send("POST", "/institution/services", owner, duplicateBody, 409);

        var unchanged = send("GET", "/institution/services/" + serviceId, owner, null, 200);
        assertThat(unchanged.path("environmentImages").size()).isEqualTo(1);
        assertThat(unchanged.path("environmentImages").get(0).asString()).isEqualTo("/api/v1/media/" + environment);
        assertThat(unchanged.path("foodImages").size()).isEqualTo(1);
        assertThat(unchanged.path("foodImages").get(0).asString()).isEqualTo("/api/v1/media/" + food);

        LocalDate start = LocalDate.now().plusDays(3);
        setDays(owner, serviceId, start, start.plusDays(2), null, 200);
        send("PATCH", "/institution/services/" + serviceId + "/status", owner, Map.of("status", "ACTIVE"), 200);
        String publicImage = "/services/" + serviceId + "/media/" + environment;
        assertThat(raw("GET", publicImage, null, null, null).statusCode()).isEqualTo(200);
        var publicPackage = send("GET", "/services/" + serviceId, null, null, 200);
        assertThat(publicPackage.path("environmentImages").size()).isEqualTo(1);
        assertThat(publicPackage.path("environmentImages").get(0).asString()).isEqualTo("/api/v1" + publicImage);
        var institution = send("GET", "/institutions/" + institutionId, null, null, 200);
        assertThat(institution.path("services").get(0).path("foodImages").size()).isEqualTo(1);
        assertThat(institution.path("services").get(0).path("foodImages").get(0).asString())
                .isEqualTo("/api/v1/services/" + serviceId + "/media/" + food);

        var replacement = new java.util.HashMap<>(packageBody);
        replacement.remove("environmentFileIds");
        send("PUT", "/institution/services/" + serviceId, owner, replacement, 200);
        var cleared = send("GET", "/institution/services/" + serviceId, owner, null, 200);
        assertThat(cleared.path("environmentImages").size()).isZero();
        assertThat(cleared.path("foodImages").size()).isEqualTo(1);
        assertThat(raw("GET", publicImage, null, null, null).statusCode()).isEqualTo(404);
        assertThat(raw("GET", "/services/" + serviceId + "/media/" + food, null, null, null).statusCode()).isEqualTo(200);

        send("PATCH", "/institution/services/" + serviceId + "/status", owner, Map.of("status", "INACTIVE"), 200);
        assertThat(raw("GET", "/services/" + serviceId + "/media/" + food, null, null, null).statusCode()).isEqualTo(404);
        send("DELETE", "/institution/services/" + serviceId, owner, null, 200);
        assertThat(raw("GET", "/services/" + serviceId + "/media/" + food, null, null, null).statusCode()).isEqualTo(404);
    }

    private void decide(String admin, String id, String decision) throws Exception {
        send("PATCH", "/admin/institutions/reviews/" + id, admin, Map.of("decision", decision, "note", "验收意见"), 200);
    }

    private String createPackage(String token, String species, int price) throws Exception {
        return send("POST", "/institution/services", token, Map.of("name", "服务", "petSpecies", species,
                "nightlyPrice", price, "defaultCapacity", 2, "description", "示例服务"), 201).path("id").asString();
    }

    private void setDays(String token, String id, LocalDate start, LocalDate end, Integer limit, int expected) throws Exception {
        var body = json.createObjectNode().put("checkIn", start.toString()).put("checkOut", end.toString());
        if (limit != null) {
            body.put("capacity", limit);
        }
        send("PUT", "/institution/services/" + id + "/capacity-days", token, body, expected);
    }

    private String registerAndLogin(String role) throws Exception {
        String phone = phone();
        send("POST", "/auth/register", null, Map.of("phone", phone, "password", PASSWORD, "role", role), 201);
        return login(phone);
    }

    private String login(String phone) throws Exception {
        return send("POST", "/auth/login", null, Map.of("phone", phone, "password", PASSWORD), 200).path("accessToken").asString();
    }

    private JsonNode upload(String token, String purpose, String filename, String mime, byte[] bytes, int expected) throws Exception {
        String boundary = "stage2-boundary";
        String prefix = "--" + boundary + "\r\nContent-Disposition: form-data; name=\"purpose\"\r\n\r\n" + purpose
                + "\r\n--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + filename
                + "\"\r\nContent-Type: " + mime + "\r\n\r\n";
        byte[] ending = ("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8);
        var body = HttpRequest.BodyPublishers.ofByteArrays(List.of(prefix.getBytes(StandardCharsets.UTF_8), bytes, ending));
        var result = raw("POST", "/media", token, "multipart/form-data; boundary=" + boundary, body);
        assertThat(result.statusCode()).as("upload %s: %s", purpose, result.body()).isEqualTo(expected);
        return json.readTree(result.body()).path("data");
    }

    private JsonNode send(String verb, String path, String token, Object body, int expected) throws Exception {
        var result = raw(verb, path, token, body == null ? null : "application/json",
                body == null ? null : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body)));
        assertThat(result.statusCode()).as("%s %s: %s", verb, path, result.body()).isEqualTo(expected);
        return json.readTree(result.body()).path("data");
    }

    private HttpResponse<String> raw(String verb, String path, String token, String type,
                                     HttpRequest.BodyPublisher body) throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1" + path));
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        if (type != null) {
            request.header("Content-Type", type);
        }
        return http.send(request.method(verb, body == null ? HttpRequest.BodyPublishers.noBody() : body).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private static String phone() {
        return "199" + ThreadLocalRandom.current().nextInt(10_000_000, 100_000_000);
    }
}
