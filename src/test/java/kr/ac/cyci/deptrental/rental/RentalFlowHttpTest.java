
package kr.ac.cyci.deptrental.rental;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class RentalFlowHttpTest {

    @LocalServerPort
    int port;

    @Autowired
    JdbcTemplate jdbc;

    private final HttpClient client = HttpClient.newHttpClient();

    private HttpResponse<String> send(
            String method,
            String path,
            String token,
            String json) throws Exception {

        var builder = HttpRequest.newBuilder(
                URI.create("http://127.0.0.1:" + port + path))
                .header("Content-Type", "application/json");

        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }

        builder.method(
                method,
                json == null
                        ? HttpRequest.BodyPublishers.noBody()
                        : HttpRequest.BodyPublishers.ofString(json));

        return client.send(
                builder.build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private String find(String body, String regex) {

        Matcher matcher = Pattern.compile(regex).matcher(body);

        assertTrue(
                matcher.find(),
                "응답에서 값을 찾지 못했어요: " + body);

        return matcher.group(1);
    }

    private String login(
            String studentNumber,
            boolean admin) throws Exception {

        send("POST", "/api/auth/signup", null,
                "{\"password\":\"password123\","
                + "\"displayName\":\"흐름 테스트\","
                + "\"studentNumber\":\"" + studentNumber + "\","
                + "\"phoneNumber\":\"01012345678\"}");

        if (admin) {
            jdbc.update(
                    "UPDATE users SET is_admin = TRUE WHERE student_number = ?",
                    studentNumber);
        }

        var login = send(
                "POST",
                "/api/auth/login",
                null,
                "{\"studentNumber\":\"" + studentNumber
                + "\",\"password\":\"password123\"}");

        return find(
                login.body(),
                "\"accessToken\":\"([^\"]+)\"");
    }

    private int availableQuantity(Long itemId) {

        return jdbc.queryForObject(
                "SELECT available_quantity FROM items WHERE id = ?",
                Integer.class,
                itemId);
    }

    private void cleanupItem(Long itemId) {

        jdbc.update(
                "DELETE FROM notifications WHERE rental_id IN "
                + "(SELECT id FROM rentals WHERE item_id = ?)",
                itemId);

        jdbc.update(
                "DELETE FROM rentals WHERE item_id = ?",
                itemId);

        jdbc.update(
                "DELETE FROM items WHERE id = ?",
                itemId);
    }

    @Test
    @DisplayName("신청 → 승인 → 반납 요청 → 반납 완료 및 재고 복구")
    void fullRentalFlow() throws Exception {

        String admin = login("20269901", true);
        String student = login("20269902", false);

        jdbc.update(
                "INSERT INTO items "
                + "(name, category, description, total_quantity, available_quantity) "
                + "VALUES (?, ?, ?, ?, ?)",
                "대여 흐름 테스트 물품",
                "테스트",
                "흐름 테스트 전용",
                2,
                2);

        Long itemId = jdbc.queryForObject(
                "SELECT MAX(id) FROM items WHERE name = ?",
                Long.class,
                "대여 흐름 테스트 물품");

        try {

            // 1. 학생 대여 신청

            var applied = send(
                    "POST",
                    "/api/rentals",
                    student,
                    "{\"itemId\":" + itemId
                    + ",\"dueAt\":\""
                    + LocalDate.now().plusDays(7) + "\"}");

            assertEquals(201, applied.statusCode());

            String rentalId = find(
                    applied.body(),
                    "\"id\":(\\d+)");

            // 2. 관리자 승인 및 재고 감소

            var approved = send(
                    "POST",
                    "/api/admin/rentals/" + rentalId + "/approve",
                    admin,
                    null);

            assertEquals(200, approved.statusCode());

            assertTrue(
                    approved.body().contains("\"status\":\"RENTED\""));

            assertEquals(1, availableQuantity(itemId));

            // 3. 반납 요청 이전 반납 완료 차단

            var tooEarly = send(
                    "POST",
                    "/api/admin/rentals/" + rentalId + "/return",
                    admin,
                    null);

            assertEquals(409, tooEarly.statusCode());

            assertTrue(
                    tooEarly.body().contains("반납 요청된 대여만"));

            // 4. 학생 반납 요청

            var requested = send(
                    "POST",
                    "/api/rentals/" + rentalId + "/return-request",
                    student,
                    null);

            assertEquals(200, requested.statusCode());

            assertTrue(
                    requested.body().contains(
                            "\"status\":\"RETURN_REQUESTED\""));

            assertEquals(1, availableQuantity(itemId));

            // 5. 관리자 반납 완료 및 재고 복구

            var completed = send(
                    "POST",
                    "/api/admin/rentals/" + rentalId + "/return",
                    admin,
                    null);

            assertEquals(200, completed.statusCode());

            assertTrue(
                    completed.body().contains(
                            "\"status\":\"RETURNED\""));

            assertTrue(
                    completed.body().contains(
                            "\"returnedAt\":\""
                            + LocalDate.now() + "\""));

            assertEquals(2, availableQuantity(itemId));

            // 6. 학생 대여 이력 확인

            var mine = send(
                    "GET",
                    "/api/rentals/me",
                    student,
                    null);

            assertEquals(200, mine.statusCode());

            assertTrue(
                    mine.body().contains(
                            "\"status\":\"RETURNED\""));

            assertTrue(
                    mine.body().contains(
                            "\"returnedAt\":\""
                            + LocalDate.now() + "\""));

        } finally {

            cleanupItem(itemId);
        }
    }

    @Test
    @DisplayName("물품 논리적 삭제 및 기존 대여 이력 보존")
    void itemSoftDeleteFlow() throws Exception {

        String admin = login("20269903", true);
        String student = login("20269904", false);

        String itemJson = """
                {
                    "name": "soft-delete-test",
                    "category": "soft-delete-category",
                    "description": "삭제 정책 테스트",
                    "totalQuantity": 2,
                    "availableQuantity": 2
                }
                """;

        var created = send(
                "POST",
                "/api/admin/items",
                admin,
                itemJson);

        assertEquals(201, created.statusCode());

        Long itemId = Long.parseLong(
                find(created.body(), "\"id\":(\\d+)"));

        String itemPath =
                "/api/admin/items/" + itemId;

        String rentalJson =
                "{\"itemId\":" + itemId
                + ",\"dueAt\":\""
                + LocalDate.now().plusDays(7) + "\"}";

        try {

            // 1. 학생 대여 신청

            var applied = send(
                    "POST",
                    "/api/rentals",
                    student,
                    rentalJson);

            assertEquals(201, applied.statusCode());

            String rentalId = find(
                    applied.body(),
                    "\"id\":(\\d+)");

            // 2. 승인 대기 중 삭제 제한

            assertEquals(
                    409,
                    send("DELETE", itemPath, admin, null)
                            .statusCode());

            // 3. 관리자 승인

            assertEquals(
                    200,
                    send(
                            "POST",
                            "/api/admin/rentals/"
                                    + rentalId + "/approve",
                            admin,
                            null).statusCode());

            // 4. 대여 중 삭제 제한

            assertEquals(
                    409,
                    send("DELETE", itemPath, admin, null)
                            .statusCode());

            // 5. 학생 반납 요청

            assertEquals(
                    200,
                    send(
                            "POST",
                            "/api/rentals/"
                                    + rentalId + "/return-request",
                            student,
                            null).statusCode());

            // 6. 반납 요청 중 삭제 제한

            assertEquals(
                    409,
                    send("DELETE", itemPath, admin, null)
                            .statusCode());

            // 7. 관리자 반납 완료

            assertEquals(
                    200,
                    send(
                            "POST",
                            "/api/admin/rentals/"
                                    + rentalId + "/return",
                            admin,
                            null).statusCode());

            assertEquals(2, availableQuantity(itemId));

            // 8. 논리적 삭제 성공

            assertEquals(
                    204,
                    send("DELETE", itemPath, admin, null)
                            .statusCode());

            // 9. DB 물품 정보 보존 확인

            assertEquals(
                    Boolean.TRUE,
                    jdbc.queryForObject(
                            "SELECT deleted FROM items WHERE id = ?",
                            Boolean.class,
                            itemId));

            // 10. 물품 상세 조회 차단

            assertEquals(
                    404,
                    send(
                            "GET",
                            "/api/items/" + itemId,
                            student,
                            null).statusCode());

            // 11. 물품 목록 및 검색 제외

            var items = send(
                    "GET",
                    "/api/items?category=soft-delete-category",
                    student,
                    null);

            assertEquals(200, items.statusCode());
            assertEquals("[]", items.body().trim());

            // 12. 카테고리 목록에서도 제외

            var categories = send(
                    "GET",
                    "/api/items/categories",
                    student,
                    null);

            assertEquals(200, categories.statusCode());

            assertTrue(
                    !categories.body().contains(
                            "soft-delete-category"));

            // 13. 신규 대여 신청 차단

            assertEquals(
                    404,
                    send(
                            "POST",
                            "/api/rentals",
                            student,
                            rentalJson).statusCode());

            // 14. 삭제된 물품 수정 차단

            assertEquals(
                    404,
                    send(
                            "PUT",
                            itemPath,
                            admin,
                            itemJson).statusCode());

            // 15. 학생 대여 이력 및 물품명 보존

            var history = send(
                    "GET",
                    "/api/rentals/me",
                    student,
                    null);

            assertEquals(200, history.statusCode());

            assertTrue(
                    history.body().contains("soft-delete-test"));

            assertTrue(
                    history.body().contains("RETURNED"));

            // 16. 관리자 대여 이력 및 물품명 보존

            var adminHistory = send(
                    "GET",
                    "/api/admin/rentals",
                    admin,
                    null);

            assertEquals(200, adminHistory.statusCode());

            assertTrue(
                    adminHistory.body().contains(
                            "soft-delete-test"));

        } finally {

            cleanupItem(itemId);
        }
    }

    @Test
    @DisplayName("대여 이력이 없는 물품은 실제 삭제")
    void itemPhysicalDeleteFlow() throws Exception {

        String admin = login("20269905", true);

        var created = send(
                "POST",
                "/api/admin/items",
                admin,
                """
                {
                    "name": "physical-delete-test",
                    "category": "test",
                    "description": "실제 삭제 테스트",
                    "totalQuantity": 1,
                    "availableQuantity": 1
                }
                """);

        assertEquals(201, created.statusCode());

        Long itemId = Long.parseLong(
                find(created.body(), "\"id\":(\\d+)"));

        try {

            // 대여 이력이 없으므로 실제 삭제

            assertEquals(
                    204,
                    send(
                            "DELETE",
                            "/api/admin/items/" + itemId,
                            admin,
                            null).statusCode());

            // DB에서도 제거되었는지 확인

            assertEquals(
                    0,
                    jdbc.queryForObject(
                            "SELECT COUNT(*) FROM items WHERE id = ?",
                            Integer.class,
                            itemId));

        } finally {

            cleanupItem(itemId);
        }
    }
}
