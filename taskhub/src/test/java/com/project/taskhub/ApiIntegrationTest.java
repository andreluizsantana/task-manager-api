package com.project.taskhub;

import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.auth0.jwt.JWT;
import com.auth0.jwt.algorithms.Algorithm;
import com.project.taskhub.repository.TaskRepository;
import com.project.taskhub.security.TokenConfiguration;
import com.project.taskhub.service.TaskService;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcPrint;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.postgresql.PostgreSQLContainer;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
@AutoConfigureMockMvc(print = MockMvcPrint.NONE)
class ApiIntegrationTest {
    static final PostgreSQLContainer db = new PostgreSQLContainer("postgres:16-alpine");
    static final String key = UUID.randomUUID().toString();
    static final String url = "/api/tasks";
    static final String simple =
            """
 {"title":"Uma","description":"Texto","recurrenceType":"UNICA","executionDate":"2020-01-01"}
 """;

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry props) {
        db.start();
        props.add("spring.datasource.url", db::getJdbcUrl);
        props.add("spring.datasource.username", db::getUsername);
        props.add("spring.datasource.password", db::getPassword);
        props.add("app.security.jwt.secret", () -> key);
    }

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate sql;
    @Autowired TaskService service;
    @Autowired TaskRepository tasks;

    JsonNode call(MockHttpServletRequestBuilder request, String token, String body, int code)
            throws Exception {
        if (token != null) request.header("Authorization", "Bearer " + token);
        if (body != null) request.contentType("application/json").content(body);
        var result = mvc.perform(request).andExpect(status().is(code));
        if (code >= 400)
            result.andExpect(jsonPath("$.status").value(code))
                    .andExpect(jsonPath("$.trace").doesNotExist());
        return code == 204
                ? null
                : json.readTree(result.andReturn().getResponse().getContentAsByteArray());
    }

    String credentials(String email) {
        return """
 {"email":"%s","password":"pass-for-test"}
 """
                .formatted(email);
    }

    String user(String email) throws Exception {
        var data = credentials(email);
        var registered =
                call(
                        post("/api/auth/register"),
                        null,
                        data.replace("{", "{\"name\":\"Teste\","),
                        201);
        assertThat(registered.has("password")).isFalse();
        return call(post("/api/auth/login"), null, data, 200).get("token").asString();
    }

    @Test
    void authentication() throws Exception {
        String token = user("Auth@example.org");
        call(
                post("/api/auth/register"),
                null,
                credentials("auth@example.org").replace("{", "{\"name\":\"Teste\","),
                409);
        call(
                post("/api/auth/login"),
                null,
                credentials("auth@example.org").replace("pass-for-test", "incorrect"),
                401);
        call(
                post("/api/auth/login"),
                null,
                credentials("auth@example.org").replace("pass-for-test", "á".repeat(37)),
                400);
        call(get(url), null, null, 401);
        call(get(url), "invalid", null, 401);
        var jwt = JWT.decode(token);
        var expired =
                JWT.create()
                        .withIssuer("taskhub")
                        .withSubject(jwt.getSubject())
                        .withClaim("userId", jwt.getClaim("userId").asLong())
                        .withIssuedAt(Instant.now().minusSeconds(90))
                        .withExpiresAt(Instant.now().minusSeconds(10))
                        .sign(Algorithm.HMAC256(key));
        call(get(url), expired, null, 401);
        call(get(url), token, null, 200);
        sql.update("update users set inativo=true where email=?", "auth@example.org");
        call(get(url), token, null, 401);
        assertThatThrownBy(() -> new TokenConfiguration("a".repeat(32), 3600))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void isolationAndUpdates() throws Exception {
        var a = user("a@example.org");
        var b = user("b@example.org");
        call(post(url), a, " ".repeat(16384) + simple, 413);
        call(post(url), a, simple.replace("2020-01-01", "0000-01-01"), 400);
        call(post(url + "/recurrent"), a, monthly("9999-12-31", 2), 400);
        call(
                post(url + "/recurrent"),
                a,
                monthly("2020-01-31", 2).replace("\"2020-01-31\"", "null"),
                400);
        var created = call(post(url), a, simple, 201);
        String path = url + "/" + created.get("id").asLong();
        call(get(path), b, null, 404);
        call(put(path), b, "{\"title\":\"Outro\"}", 404);
        call(delete(path), b, null, 404);
        assertThat(call(get(url), b, null, 200).get("totalElements").asInt()).isZero();
        call(put(path), a, "{\"title\":\"  \"}", 400);
        call(put(path), a, "{\"status\":\"NAO_EXECUTADA\"}", 409);
        var updated = call(put(path), a, "{\"status\":\"CONCLUIDO\"}", 200);
        assertThat(updated.get("updatedAt"))
                .isEqualTo(call(get(path), a, null, 200).get("updatedAt"));
        call(post(url), a, simple, 201);
        var page = call(get(url + "?size=1&status=PENDENTE&sort=title,asc"), a, null, 200);
        assertThat(page.get("totalElements").asInt()).isOne();
        call(get(url + "?size=101"), a, null, 400);
        call(get(url + "?sort=owner.password"), a, null, 400);
        call(post(url), a, simple.replace("2020-01-01", "2021-02-29"), 400);
        call(post(url).contentType("text/plain").content("x"), a, null, 415);
        call(delete(path), a, null, 204);
        call(delete(path), a, null, 404);
    }

    String monthly(String date, int count) {
        return simple.replace("UNICA", "MENSAL")
                .replace("2020-01-01", date)
                .replace("{", "{\"totalRecurrences\":" + count + ",");
    }

    @ParameterizedTest
    @CsvSource({
        "2023-01-28,2023-02-28,2023-03-28",
        "2024-01-29,2024-02-29,2024-03-29",
        "2023-01-30,2023-02-28,2023-03-30",
        "2024-01-31,2024-02-29,2024-03-31",
        "2023-12-31,2024-01-31,2024-02-29"
    })
    void calendar(String date, String second, String third) throws Exception {
        String token = user(date + "@example.org");
        var series = call(post(url + "/recurrent"), token, monthly(date, 3), 201);
        assertThat(series.get(1).get("executionDate").asString()).isEqualTo(second);
        assertThat(series.get(2).get("executionDate").asString()).isEqualTo(third);
        long group = series.get(0).get("taskGroup").get("id").asLong();
        var other = user("b" + date + "@example.org");
        call(delete(url + "/" + series.get(0).get("id").asLong()), other, null, 404);
        for (var item : series) call(delete(url + "/" + item.get("id").asLong()), token, null, 204);
        assertThat(
                        sql.queryForObject(
                                "select count(*) from task_group where id=?", Integer.class, group))
                .isZero();
    }

    @Test
    void rollback() throws Exception {
        var token = user("rollback@example.org");
        call(post(url + "/recurrent"), token, monthly("2024-01-31", 37), 400);
        var before = sql.queryForObject("select count(*) from task_group", Integer.class);
        sql.execute(
                "alter table tasks add constraint fail_second check (ocorrencia <> 2) not valid");
        try {
            call(post(url + "/recurrent"), token, monthly("2024-01-31", 3), 409);
        } finally {
            sql.execute("alter table tasks drop constraint fail_second");
        }
        assertThat(sql.queryForObject("select count(*) from task_group", Integer.class))
                .isEqualTo(before);
        assertThat(call(get(url), token, null, 200).get("totalElements").asInt()).isZero();
        assertThat(call(post(url + "/recurrent"), token, monthly("2024-01-31", 36), 201).size())
                .isEqualTo(36);
    }

    @Test
    void overdueAndStaleWrite() throws Exception {
        var token = user("job@example.org");
        long id = call(post(url), token, simple, 201).get("id").asLong();
        var stale = tasks.findById(id).orElseThrow();
        var path = url + "/" + call(post(url), token, simple, 201).get("id").asLong();
        call(put(path), token, "{\"status\":\"CONCLUIDO\"}", 200);
        var first = CompletableFuture.supplyAsync(service::markOverdueTasks);
        var second = CompletableFuture.supplyAsync(service::markOverdueTasks);
        assertThat(first.join() + second.join()).isPositive();
        assertThat(Math.min(first.join(), second.join())).isZero();
        assertThat(service.markOverdueTasks()).isZero();
        assertThat(call(get(path), token, null, 200).get("status").asString())
                .isEqualTo("CONCLUIDO");
        assertThat(call(get(url + "/" + id), token, null, 200).get("status").asString())
                .isEqualTo("NAO_EXECUTADA");
        stale.setTitle("stale");
        assertThatThrownBy(() -> tasks.saveAndFlush(stale))
                .isInstanceOf(OptimisticLockingFailureException.class);
    }
}
