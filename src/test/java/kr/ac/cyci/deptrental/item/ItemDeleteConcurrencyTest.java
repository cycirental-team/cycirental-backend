
package kr.ac.cyci.deptrental.item;

import static org.junit.jupiter.api.Assertions.*;

import java.time.LocalDate;
import java.util.concurrent.*;

import kr.ac.cyci.deptrental.auth.AuthService;
import kr.ac.cyci.deptrental.auth.dto.LoginRequest;
import kr.ac.cyci.deptrental.auth.dto.SignUpRequest;
import kr.ac.cyci.deptrental.rental.RentalService;
import kr.ac.cyci.deptrental.rental.dto.RentalRequest;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest(
    properties = "spring.datasource.hikari.transaction-isolation=TRANSACTION_REPEATABLE_READ"
)
class ItemDeleteConcurrencyTest {

    @Autowired
    AdminItemController adminItems;

    @Autowired
    RentalService rentalService;

    @Autowired
    AuthService authService;

    @Autowired
    JdbcTemplate jdbc;

    private String login(
            String studentNumber,
            boolean admin) {

        authService.signUp(
                new SignUpRequest(
                        "password123",
                        "삭제 동시성 테스트",
                        studentNumber,
                        "01012345678"));

        if (admin) {

            jdbc.update(
                    "UPDATE users SET is_admin = TRUE "
                    + "WHERE student_number = ?",
                    studentNumber);
        }

        return authService.login(
                new LoginRequest(
                        studentNumber,
                        "password123"))
                .accessToken();
    }

    @Test
    @DisplayName("물품 삭제와 대여 신청이 동시에 발생해도 하나만 성공한다")
    void deleteAndApplyTogether() throws Exception {

        String admin = login("20269871", true);
        String student = login("20269872", false);

        jdbc.update(
                "INSERT INTO items "
                + "(name, category, description, "
                + "total_quantity, available_quantity) "
                + "VALUES (?, ?, ?, ?, ?)",
                "delete-concurrency-test",
                "테스트",
                "동시성 테스트 전용",
                1,
                1);

        Long itemId = jdbc.queryForObject(
                "SELECT MAX(id) FROM items WHERE name = ?",
                Long.class,
                "delete-concurrency-test");

        ExecutorService pool =
                Executors.newFixedThreadPool(2);

        CountDownLatch ready =
                new CountDownLatch(2);

        CountDownLatch start =
                new CountDownLatch(1);

        try {

            var deletion = pool.submit(() -> {

                ready.countDown();
                start.await();

                try {

                    adminItems.delete(
                            "Bearer " + admin,
                            itemId);

                    return 204;

                } catch (ResponseStatusException e) {

                    return e.getStatusCode().value();
                }
            });

            var application = pool.submit(() -> {

                ready.countDown();
                start.await();

                try {

                    rentalService.apply(
                            student,
                            new RentalRequest(
                                    itemId,
                                    LocalDate.now().plusDays(7)));

                    return 201;

                } catch (ResponseStatusException e) {

                    return e.getStatusCode().value();
                }
            });

            assertTrue(
                    ready.await(5, TimeUnit.SECONDS));

            start.countDown();

            int deleteStatus =
                    deletion.get(15, TimeUnit.SECONDS);

            int applyStatus =
                    application.get(15, TimeUnit.SECONDS);

            int rentalCount = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM rentals WHERE item_id = ?",
                    Integer.class,
                    itemId);

            int itemCount = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM items WHERE id = ?",
                    Integer.class,
                    itemId);

            if (deleteStatus == 204) {

                // 삭제가 먼저 완료된 경우

                assertEquals(404, applyStatus);
                assertEquals(0, rentalCount);
                assertEquals(0, itemCount);

            } else {

                // 대여 신청이 먼저 완료된 경우

                assertEquals(409, deleteStatus);
                assertEquals(201, applyStatus);
                assertEquals(1, rentalCount);
                assertEquals(1, itemCount);

                assertEquals(
                        Boolean.FALSE,
                        jdbc.queryForObject(
                                "SELECT deleted FROM items WHERE id = ?",
                                Boolean.class,
                                itemId));
            }

        } finally {

            start.countDown();

            pool.shutdownNow();

            if (!pool.awaitTermination(
                    15, TimeUnit.SECONDS)) {

                throw new IllegalStateException(
                        "테스트 작업 스레드가 종료되지 않았습니다.");
            }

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
    }
}
