package com.campus.market;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:deepseek_support;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1")
@AutoConfigureMockMvc
class DeepSeekSupportIntegrationTest {
    private static final String TEST_KEY = "local-test-key";
    private static final String MODEL_ANSWER = "先检查照片格式，再回到发布页面重试。";
    private static final LinkedBlockingQueue<JsonNode> requests = new LinkedBlockingQueue<>();
    private static final AtomicInteger responseStatus = new AtomicInteger(200);
    private static HttpServer provider;

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;

    @DynamicPropertySource
    static void enableModel(DynamicPropertyRegistry registry) throws IOException {
        provider = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        provider.createContext("/chat/completions", exchange -> {
            try (exchange) {
                if (!("Bearer " + TEST_KEY).equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
                    exchange.sendResponseHeaders(401, -1);
                    return;
                }
                requests.add(new ObjectMapper().readTree(exchange.getRequestBody()));
                byte[] body = """
                        {"choices":[{"finish_reason":"stop","message":{"content":"%s"}}]}
                        """.formatted(MODEL_ANSWER).getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(responseStatus.get(), body.length);
                exchange.getResponseBody().write(body);
            }
        });
        provider.start();
        registry.add("app.support.ai.base-url", () -> "http://127.0.0.1:" + provider.getAddress().getPort());
        registry.add("app.support.ai.api-key", () -> TEST_KEY);
        registry.add("app.support.ai.model", () -> "deepseek-flash");
    }

    @AfterAll
    static void stopModel() {
        if (provider != null) provider.stop(0);
    }

    @Test
    void answersGeneralSupportAndKeepsOrderAndTicketMessagesLocal() throws Exception {
        String token = request(post("/api/auth/login"), null, Map.of(
                "school", "客服测试大学", "campus", "测试校区", "name", "测试同学", "studentId", "12340009"))
                .path("token").asText();
        JsonNode conversation = request(post("/api/conversations"), token, Map.of("kind", "SUPPORT"));
        assertThat(conversation.path("modelEnabled").asBoolean()).isTrue();
        String path = "/api/conversations/" + conversation.path("id").asLong();

        JsonNode first = send(path, token, "图片传不上去，学号 12340009，邮箱 user@example.com");
        assertThat(first.path("content").asText()).isEqualTo(MODEL_ANSWER);
        assertThat(first.path("modelGenerated").asBoolean()).isTrue();
        assertThat(first.path("action").asText()).isEqualTo("INVENTORY");
        JsonNode modelRequest = requests.remove();
        assertThat(modelRequest.path("model").asText()).isEqualTo("deepseek-flash");
        assertThat(modelRequest.path("thinking").path("type").asText()).isEqualTo("disabled");
        assertThat(modelRequest.path("messages").toString())
                .contains("[已隐藏]").doesNotContain("12340009", "user@example.com", TEST_KEY);

        assertThat(send(path, token, "试过了，下一步呢？").path("modelGenerated").asBoolean()).isTrue();
        assertThat(requests.remove().path("messages").toString()).contains(MODEL_ANSWER);
        var stored = request(get(path + "/messages"), token, null).path("messages");
        assertThat(stored.get(2).path("modelGenerated").asBoolean()).isTrue();

        assertThat(send(path, token, "我的订单是什么状态？").path("modelGenerated").asBoolean()).isFalse();
        assertThat(requests).isEmpty();

        responseStatus.set(429);
        JsonNode fallback = send(path, token, "如何上传图片？");
        assertThat(fallback.path("modelGenerated").asBoolean()).isFalse();
        assertThat(fallback.path("content").asText()).contains("10 MB");
        assertThat(requests).hasSize(1);
        requests.clear();

        assertThat(send(path, token, "转人工").path("action").asText()).isEqualTo("TICKET");
        request(post(path + "/tickets"), token, Map.of("reason", "测试人工处理"));
        JsonNode supplement = send(path, token, "补充说明：需要协助");
        assertThat(supplement.path("action").asText()).isEqualTo("TICKET_USER");
        assertThat(requests).isEmpty();
    }

    private JsonNode send(String path, String token, String question) throws Exception {
        var messages = request(post(path + "/messages"), token, Map.of("content", question)).path("messages");
        return messages.get(messages.size() - 1);
    }

    private JsonNode request(MockHttpServletRequestBuilder builder, String token, Object body) throws Exception {
        if (token != null) builder.header("Authorization", "Bearer " + token);
        if (body != null) builder.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body));
        var response = mvc.perform(builder).andExpect(status().isOk()).andReturn().getResponse();
        return json.readTree(response.getContentAsByteArray()).path("data");
    }
}
