package com.campus.market;

import com.campus.market.dto.OrderDtos;
import com.campus.market.service.OrderService;
import com.fasterxml.jackson.databind.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"app.upload-dir=target/test-uploads", "app.staff.password=integration-staff-password"})
@AutoConfigureMockMvc
class MarketplaceIntegrationTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate jdbc;
    @Autowired OrderService service;
    private static final AtomicLong STUDENT = new AtomicLong(800000);
    record Account(long id, String token) {}

    private JsonNode request(Account user, MockHttpServletRequestBuilder builder, Object body) throws Exception {
        if (user != null) builder.header("Authorization", "Bearer " + user.token());
        if (body != null) builder.contentType("application/json").content(json.writeValueAsBytes(body));
        var result = mvc.perform(builder).andExpect(status().isOk()).andReturn();
        var response = json.readTree(result.getResponse().getContentAsByteArray());
        assertThat(response.path("code").asInt()).isZero();
        return response.get("data");
    }
    private Account login(String school, String student) throws Exception {
        var response = request(null, post("/api/auth/login"), Map.of("school", school,
                "campus", "测试校区", "name", "测试同学", "studentId", student));
        return new Account(response.get("userId").asLong(), response.get("token").asText());
    }
    private Account account() throws Exception { return login("集成测试大学", "" + STUDENT.incrementAndGet()); }
    private JsonNode product(Account seller, int stock) throws Exception {
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(32, 24, BufferedImage.TYPE_INT_RGB), "png", bytes);
        var response = mvc.perform(multipart("/api/uploads")
                .file(new MockMultipartFile("file", "photo.png", "image/png", bytes.toByteArray()))
                .header("Authorization", "Bearer " + seller.token())).andExpect(status().isOk()).andReturn();
        var url = json.readTree(response.getResponse().getContentAsByteArray()).path("data").path("url").asText();
        mvc.perform(get(url)).andExpect(status().isOk());
        return request(seller, post("/api/products"), Map.of("categoryId", 1, "title", "测试耳机",
                "description", "实物图片", "price", 12.50, "conditionLevel", "9成新",
                "campus", "测试校区", "tradeLocation", "图书馆门口", "stock", stock, "imageUrls", List.of(url)));
    }
    private long cart(Account buyer, long product, int quantity) throws Exception {
        return request(buyer, post("/api/cart"), Map.of("productId", product, "quantity", quantity)).get("id").asLong();
    }

    @Test void authenticationAndCampusIdentity() throws Exception {
        mvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized());
        var first = login("甲大学", "0123456789");
        var second = login("乙大学", "0123456789");
        assertThat(first.id()).isNotEqualTo(second.id());
        assertThat(request(first, get("/api/auth/me"), null).get("campus").asText()).isEqualTo("测试校区");
        request(first, put("/api/auth/me"), Map.of("name", "测试同学", "school", "甲大学", "campus", "西校区",
                "major", "软件工程", "grade", "大三", "bio", "测试资料"));
        assertThat(request(first, get("/api/auth/me"), null).get("campus").asText()).isEqualTo("西校区");
    }

    @Test void productFavoritesAndOrderLifecyclePersistCorrectly() throws Exception {
        var seller = account();
        var buyer = account();
        var stranger = account();
        var product = product(seller, 2);
        long productId = product.get("id").asLong();
        assertThat(product.get("school").asText()).isEqualTo("集成测试大学");
        request(buyer, post("/api/favorites/" + productId), null);
        request(buyer, post("/api/favorites/" + productId), null);
        assertThat(request(buyer, get("/api/favorites"), null)).hasSize(1);
        request(seller, put("/api/products/" + productId + "/status"), Map.of("status", "OFF_SHELF"));
        mvc.perform(post("/api/cart").header("Authorization", "Bearer " + buyer.token())
                .contentType("application/json").content(json.writeValueAsBytes(Map.of("productId", productId, "quantity", 1))))
                .andExpect(status().isBadRequest());
        request(seller, put("/api/products/" + productId + "/status"), Map.of("status", "ON_SALE"));
        long cartId = cart(buyer, productId, 2);
        var order = request(buyer, post("/api/orders"), Map.of("cartItemIds", List.of(cartId))).get(0);
        long id = order.get("id").asLong();
        assertThat(order.get("status").asText()).isEqualTo("READY_FOR_PICKUP");
        assertThat(order.get("totalAmount").decimalValue()).isEqualByComparingTo("25.00");
        assertThat(jdbc.queryForObject("SELECT stock FROM products WHERE id=?", Integer.class, productId)).isZero();
        assertThat(jdbc.queryForObject("SELECT status FROM products WHERE id=?", String.class, productId)).isEqualTo("SOLD");
        mvc.perform(get("/api/orders/" + id).header("Authorization", "Bearer " + stranger.token())).andExpect(status().isForbidden());
        assertThat(request(buyer, get("/api/orders/" + id), null).get("items").get(0).get("campus").asText()).isEqualTo("测试校区");
        request(buyer, post("/api/orders/" + id + "/complete"), null);
        request(buyer, post("/api/orders/" + id + "/complete"), null);
        assertThat(jdbc.queryForObject("SELECT sold_count FROM products WHERE id=?", Integer.class, productId)).isEqualTo(2);
        request(buyer, post("/api/orders/" + id + "/refund"), Map.of("reason", "商品有故障"));
        assertThat(request(buyer, get("/api/orders?status=refund"), null)).hasSize(1);
        mvc.perform(post("/api/orders/" + id + "/refund/approve").header("Authorization", "Bearer " + buyer.token()))
                .andExpect(status().isForbidden());
        request(seller, post("/api/orders/" + id + "/refund/approve"), null);
        request(seller, post("/api/orders/" + id + "/refund/approve"), null);
        assertThat(jdbc.queryForObject("SELECT stock FROM products WHERE id=?", Integer.class, productId)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT sold_count FROM products WHERE id=?", Integer.class, productId)).isZero();
        assertThat(request(buyer, get("/api/cart"), null)).isEmpty();
    }

    @Test void lastItemCannotBeOversoldAndCancellationRestoresItOnce() throws Exception {
        var seller = account();
        var one = account();
        var two = account();
        long product = product(seller, 1).get("id").asLong();
        long first = cart(one, product, 1);
        long second = cart(two, product, 1);
        var pool = Executors.newFixedThreadPool(2);
        var gate = new CountDownLatch(1);
        try {
            Callable<Boolean> taskOne = () -> purchase(gate, one.id(), first);
            Callable<Boolean> taskTwo = () -> purchase(gate, two.id(), second);
            var a = pool.submit(taskOne);
            var b = pool.submit(taskTwo);
            gate.countDown();
            assertThat(List.of(a.get(15, TimeUnit.SECONDS), b.get(15, TimeUnit.SECONDS))).containsExactlyInAnyOrder(true, false);
        } finally { pool.shutdownNow(); }
        var row = jdbc.queryForMap("SELECT id, buyer_id FROM orders WHERE seller_id=?", seller.id());
        long order = ((Number) row.get("id")).longValue();
        long buyer = ((Number) row.get("buyer_id")).longValue();
        service.cancel(buyer, order);
        service.cancel(buyer, order);
        assertThat(jdbc.queryForObject("SELECT stock FROM products WHERE id=?", Integer.class, product)).isEqualTo(1);
    }

    @Test void productConversationsArePrivatePersistentAndReadableByBothParties() throws Exception {
        var seller = account(); var buyer = account(); var stranger = account();
        long product = product(seller, 2).get("id").asLong();
        var payload = Map.of("kind", "MERCHANT", "productId", product);
        long conversation = request(buyer, post("/api/conversations"), payload).get("id").asLong();
        assertThat(request(buyer, post("/api/conversations"), payload).get("id").asLong()).isEqualTo(conversation);
        String messages = "/api/conversations/" + conversation + "/messages";
        request(buyer, post(messages), Map.of("content", "请问配件齐全吗？"));
        assertThat(request(seller, get("/api/conversations"), null).get(0).get("unread").asLong()).isEqualTo(1);
        var first = request(seller, get(messages), null);
        assertThat(first.get("messages").get(0).get("content").asText()).isEqualTo("请问配件齐全吗？");
        assertThat(request(seller, get("/api/conversations"), null).get(0).get("unread").asLong()).isZero();
        request(seller, post(messages), Map.of("content", "有原装充电线，可以当面验货。"));
        assertThat(request(buyer, get("/api/conversations"), null).get(0).get("unread").asLong()).isEqualTo(1);
        var second = request(buyer, get(messages).param("after", first.get("messages").get(0).get("id").asText()), null);
        assertThat(second.get("messages")).hasSize(1);
        assertThat(second.get("messages").get(0).get("senderId").asLong()).isEqualTo(seller.id());
        assertThat(request(buyer, get(messages), null).get("messages")).hasSize(2);
        mvc.perform(get(messages).header("Authorization", "Bearer " + stranger.token())).andExpect(status().isForbidden());
        mvc.perform(post(messages).header("Authorization", "Bearer " + stranger.token()).contentType("application/json").content("{\"content\":\"越权\"}")).andExpect(status().isForbidden());
        mvc.perform(post(messages).header("Authorization", "Bearer " + buyer.token()).contentType("application/json").content("{\"content\":\"   \"}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/conversations").header("Authorization", "Bearer " + seller.token()).contentType("application/json").content(json.writeValueAsBytes(payload))).andExpect(status().isBadRequest());
        request(seller, put("/api/products/" + product + "/status"), Map.of("status", "OFF_SHELF"));
        mvc.perform(post("/api/conversations").header("Authorization", "Bearer " + stranger.token()).contentType("application/json").content(json.writeValueAsBytes(payload))).andExpect(status().isForbidden());
        mvc.perform(post("/api/conversations").header("Authorization", "Bearer " + stranger.token()).contentType("application/json").content(json.writeValueAsBytes(Map.of("kind", "SUPPORT", "productId", product)))).andExpect(status().isForbidden());
        // Existing participants can still discuss a product after the seller takes it off the shelf.
        assertThat(request(buyer, post("/api/conversations"), payload).get("id").asLong()).isEqualTo(conversation);
        request(buyer, post(messages), Map.of("content", "下架后还可以沟通售后吗？"));
        mvc.perform(get("/api/conversations")).andExpect(status().isUnauthorized());
    }

    @Test void supportUsesProductAndAuthorizedOrdersAndPersistsUnresolvedProblems() throws Exception {
        var seller = account(); var buyer = account(); var stranger = account();
        long product = product(seller, 2).get("id").asLong();
        long conversation = request(buyer, post("/api/conversations"), Map.of("kind", "SUPPORT", "productId", product)).get("id").asLong();
        String path = "/api/conversations/" + conversation;
        var detail = request(buyer, post(path + "/messages"), Map.of("content", "介绍一下这个商品"));
        assertThat(detail.get("messages").get(2).get("content").asText()).contains("测试耳机", "12.50", "图书馆门口", "卖家发布的信息");
        assertThat(detail.get("messages").get(2).get("senderId").isNull()).isTrue();
        long cart = cart(buyer, product, 1);
        long order = request(buyer, post("/api/orders"), Map.of("cartItemIds", List.of(cart))).get(0).get("id").asLong();
        var answer = request(buyer, post(path + "/messages"), Map.of("content", "订单什么时候取货", "orderId", order));
        assertThat(answer.get("messages").get(4).get("content").asText()).contains("待取货", "图书馆门口");
        assertThat(answer.get("messages").get(4).get("action").asText()).isEqualTo("ORDER_DETAIL");
        assertThat(answer.get("messages").get(4).get("targetId").asLong()).isEqualTo(order);
        var switchedTopic = request(buyer, post(path + "/messages"), Map.of("content", "如何发布商品？", "orderId", order));
        assertThat(switchedTopic.get("messages").get(6).get("content").asText()).contains("10 MB", "发布闲置");
        var pickupInfo = request(buyer, post(path + "/messages"), Map.of("content", "这个商品在哪里取货？"));
        var pickupMessages = pickupInfo.get("messages");
        assertThat(pickupMessages.get(pickupMessages.size()-1).get("content").asText()).contains("测试耳机", "交接地点：测试校区 · 图书馆门口");
        long foreignConversation = request(stranger, post("/api/conversations"), Map.of("kind", "SUPPORT")).get("id").asLong();
        mvc.perform(post("/api/conversations/" + foreignConversation + "/messages").header("Authorization", "Bearer " + stranger.token())
                .contentType("application/json").content(json.writeValueAsBytes(Map.of("content", "订单详情", "orderId", order))))
                .andExpect(status().isForbidden());
        assertThat(request(stranger, get("/api/conversations/" + foreignConversation + "/messages"), null).get("messages")).hasSize(1);
        request(buyer, post(path + "/tickets"), Map.of("reason", "商品与描述不一致，需要继续协商"));
        var ticket = request(buyer, post(path + "/tickets"), Map.of("reason", "补充交易凭证信息"));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM support_tickets WHERE conversation_id=?", Long.class, conversation)).isEqualTo(1);
        assertThat(ticket.get("messages").toString()).contains("SG-", "等待人工处理", "补充交易凭证信息");
        assertThat(ticket.get("ticket").get("status").asText()).isEqualTo("OPEN");
    }

    @Test void pickupInviteRequiresOtherParticipantAndSyncsOnlyTheMatchingOrder() throws Exception {
        var seller = account();
        var buyer = account();
        var otherBuyer = account();
        long product = product(seller, 3).get("id").asLong();
        long order = request(buyer, post("/api/orders"), Map.of("cartItemIds", List.of(cart(buyer, product, 1)))).get(0).get("id").asLong();
        long otherOrder = request(otherBuyer, post("/api/orders"), Map.of("cartItemIds", List.of(cart(otherBuyer, product, 1)))).get(0).get("id").asLong();
        long conversation = request(buyer, post("/api/conversations"), Map.of("kind", "MERCHANT", "productId", product)).get("id").asLong();
        String invites = "/api/conversations/" + conversation + "/appointments";
        String tomorrow = java.time.LocalDateTime.now(java.time.ZoneId.of("Asia/Shanghai")).plusDays(1).withSecond(0).withNano(0).toString();
        var invalid = Map.of("orderId", otherOrder, "location", "图书馆南门", "proposedAt", tomorrow);
        mvc.perform(post(invites).header("Authorization", "Bearer " + seller.token())
                .contentType("application/json").content(json.writeValueAsBytes(invalid))).andExpect(status().isBadRequest());
        var invite = request(buyer, post(invites), Map.of("orderId", order, "location", "图书馆南门",
                "proposedAt", tomorrow, "note", "请带试听线")).get("messages").get(0);
        var statusPath = invites + "/" + invite.get("appointmentId").asLong();
        assertThat(invite.get("appointmentStatus").asText()).isEqualTo("PENDING");
        assertThat(invite.get("note").asText()).isEqualTo("请带试听线");
        assertThat(request(buyer, get("/api/orders/" + order), null).path("pickupTime").isNull()).isTrue();
        for (var unapproved : List.of(buyer, otherBuyer)) {
            mvc.perform(post(statusPath).header("Authorization", "Bearer " + unapproved.token())
                    .contentType("application/json").content("{\"status\":\"CONFIRMED\"}")).andExpect(status().isForbidden());
        }
        request(seller, post(statusPath), Map.of("status", "CONFIRMED"));
        var updates = request(buyer, get("/api/conversations/" + conversation + "/messages").param("after", invite.get("id").asText()), null).get("messages");
        assertThat(updates).hasSize(1);
        assertThat(updates.get(0).get("appointmentStatus").asText()).isEqualTo("CONFIRMED");
        for (var party : List.of(buyer, seller)) {
            var detail = request(party, get("/api/orders/" + order), null);
            assertThat(detail.get("confirmedPickupLocation").asText()).isEqualTo("图书馆南门");
            assertThat(detail.get("pickupTime").asText()).startsWith(tomorrow);
            assertThat(detail.get("status").asText()).isEqualTo("READY_FOR_PICKUP");
        }
        assertThat(request(otherBuyer, get("/api/orders/" + otherOrder), null).path("pickupTime").isNull()).isTrue();
    }

    @Test void wantingMatchesCampusBudgetAndKeywordAndRecommendingNotifiesOnlyTheRequester() throws Exception {
        String school = "求购测试大学";
        var buyer = login(school, "901010");
        var seller = login(school, "901011");
        var remote = login("其他测试大学", "901012");
        long want = request(buyer, post("/api/wants"), Map.of(
                "title", "求一副耳机", "keyword", "测试耳机", "categoryId", 1, "budget", 15, "detail", "图书馆取")).asLong();
        String path = "/api/wants/" + want;
        assertThat(request(seller, get("/api/wants"), null).get("posts").get(0).get("id").asLong()).isEqualTo(want);
        assertThat(request(remote, get("/api/wants"), null).get("posts")).isEmpty();
        assertThat(request(buyer, get("/api/wants/unread"), null).asLong()).isZero();

        long ownListing = product(buyer, 1).get("id").asLong();
        long foreignListing = product(remote, 1).get("id").asLong();
        long expensive = product(seller, 1).get("id").asLong();
        jdbc.update("UPDATE products SET price=20 WHERE id=?", expensive);
        long matched = product(seller, 2).get("id").asLong();
        assertThat(request(buyer, get("/api/wants/unread"), null).asLong()).isEqualTo(1);
        var matches = request(buyer, get(path + "/matches"), null);
        assertThat(matches).hasSize(1);
        assertThat(matches.get(0).get("id").asLong()).isEqualTo(matched);
        assertThat(matches.get(0).get("isNew").asBoolean()).isTrue();
        mvc.perform(get(path + "/matches").header("Authorization", "Bearer " + seller.token())).andExpect(status().isForbidden());
        request(buyer, post(path + "/seen"), Map.of("throughProductId", matched));
        assertThat(request(buyer, get("/api/wants/unread"), null).asLong()).isZero();
        long newer = product(seller, 1).get("id").asLong();
        assertThat(request(buyer, get("/api/wants/unread"), null).asLong()).isEqualTo(1);

        for (long wrongProduct : List.of(ownListing, foreignListing)) {
            mvc.perform(post(path + "/offers").header("Authorization", "Bearer " + seller.token())
                    .contentType("application/json").content(json.writeValueAsBytes(Map.of("productId", wrongProduct))))
                    .andExpect(status().isForbidden());
        }
        mvc.perform(post(path + "/offers").header("Authorization", "Bearer " + seller.token())
                .contentType("application/json").content(json.writeValueAsBytes(Map.of("productId", expensive))))
                .andExpect(status().isBadRequest());
        var offer = Map.of("productId", matched, "message", "带原装线，可以试听");
        long conversation = request(seller, post(path + "/offers"), offer).get("conversationId").asLong();
        assertThat(request(seller, post(path + "/offers"), offer).get("conversationId").asLong()).isEqualTo(conversation);
        var inbox = request(buyer, get("/api/conversations"), null);
        assertThat(inbox).hasSize(1);
        assertThat(inbox.get(0).get("unread").asLong()).isEqualTo(1);
        var history = request(buyer, get("/api/conversations/" + conversation + "/messages"), null).get("messages");
        assertThat(history).hasSize(1);
        assertThat(history.get(0).get("senderId").asLong()).isEqualTo(seller.id());
        assertThat(history.get(0).get("content").asText()).contains("求一副耳机", "带原装线");
        mvc.perform(post(path + "/close").header("Authorization", "Bearer " + seller.token())).andExpect(status().isForbidden());
        request(buyer, post(path + "/close"), null);
        assertThat(request(seller, get("/api/wants"), null).get("posts")).isEmpty();
        assertThat(request(buyer, get("/api/wants/unread"), null).asLong()).isZero();
        mvc.perform(post(path + "/offers").header("Authorization", "Bearer " + seller.token())
                .contentType("application/json").content(json.writeValueAsBytes(Map.of("productId", newer))))
                .andExpect(status().isBadRequest());
    }

    @Test void staffCanHandleTicketsWithoutGrantingStudentsStaffAccessOrExposingOtherChats() throws Exception {
        var student = account();
        var outsider = account();
        var support = request(student, post("/api/conversations"), Map.of("kind", "SUPPORT")).get("id").asLong();
        String chatPath = "/api/conversations/" + support;
        request(student, post(chatPath + "/messages"), Map.of("content", "如何编辑我的个人资料？"));
        var submitted = request(student, post(chatPath + "/tickets"), Map.of("reason", "当面交接后商品无法使用"));
        long ticket = submitted.get("ticket").get("id").asLong();
        String path = "/api/staff/tickets/" + ticket;
        String staffAuth = "Basic " + Base64.getEncoder().encodeToString(
                "support:integration-staff-password".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        mvc.perform(get(path)).andExpect(status().isUnauthorized());
        mvc.perform(get(path).header("Authorization", "Bearer " + student.token())).andExpect(status().isUnauthorized());
        mvc.perform(get(path).header("Authorization", "Basic " + Base64.getEncoder().encodeToString(
                "support:incorrect-password".getBytes(java.nio.charset.StandardCharsets.UTF_8)))).andExpect(status().isUnauthorized());
        mvc.perform(get(chatPath + "/messages").header("Authorization", "Bearer " + outsider.token())).andExpect(status().isForbidden());
        mvc.perform(get(chatPath + "/messages").header("Authorization", staffAuth)).andExpect(status().isUnauthorized());
        var queue = request(null, get("/api/staff/tickets").header("Authorization", staffAuth), null);
        assertThat(queue.get("tickets").toString()).contains("当面交接后商品无法使用");
        var before = request(null, get(path).header("Authorization", staffAuth), null);
        assertThat(before.get("messages")).hasSize(1);
        assertThat(before.toString()).doesNotContain("如何编辑我的个人资料", "studentId");
        assertThat(request(null, post(path + "/start").header("Authorization", staffAuth), null)
                .get("ticket").get("status").asText()).isEqualTo("IN_PROGRESS");
        request(null, post(path + "/start").header("Authorization", staffAuth), null);
        var supplement = request(student, post(chatPath + "/messages"), Map.of("content", "我可以补充验货情况"));
        assertThat(supplement.get("messages").get(supplement.get("messages").size() - 1).get("action").asText()).isEqualTo("TICKET_USER");
        var replied = request(null, post(path + "/reply").header("Authorization", staffAuth), Map.of("text", "请提供不含隐私信息的故障现象。"));
        assertThat(replied.get("messages")).hasSize(4);
        assertThat(replied.get("messages").toString()).contains("我可以补充验货情况", "STAFF_REPLY");
        var result = request(null, post(path + "/resolve").header("Authorization", staffAuth), Map.of("text", "已经提供售后操作指引。"));
        assertThat(result.get("ticket").get("status").asText()).isEqualTo("RESOLVED");
        assertThat(result.get("ticket").get("handledBy").asText()).isEqualTo("support");
        var studentView = request(student, get(chatPath + "/messages"), null);
        assertThat(studentView.get("ticket").get("status").asText()).isEqualTo("RESOLVED");
        assertThat(studentView.get("messages").toString()).contains("已经提供售后操作指引", "已结单");
        var next = request(student, post(chatPath + "/tickets"), Map.of("reason", "问题再次出现，需要继续协助"));
        assertThat(next.get("ticket").get("id").asLong()).isNotEqualTo(ticket);
        assertThat(next.get("ticket").get("status").asText()).isEqualTo("OPEN");
    }

    private boolean purchase(CountDownLatch gate, long user, long cart) throws Exception {
        gate.await(5, TimeUnit.SECONDS);
        try {
            service.create(user, new OrderDtos.Create(List.of(cart), null, null, null));
            return true;
        } catch (com.campus.market.common.BusinessException expected) { return false; }
    }

    @Test void multiSellerFailureRollsBackEveryReservationAndOrder() throws Exception {
        var sellerOne = account();
        var sellerTwo = account();
        var buyer = account();
        long one = product(sellerOne, 1).get("id").asLong();
        long two = product(sellerTwo, 1).get("id").asLong();
        long cartOne = cart(buyer, one, 1);
        long cartTwo = cart(buyer, two, 1);
        jdbc.update("UPDATE products SET stock=0 WHERE id=?", two);
        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                service.create(buyer.id(), new OrderDtos.Create(List.of(cartOne, cartTwo), null, null, null)))
                .isInstanceOf(com.campus.market.common.BusinessException.class);
        assertThat(jdbc.queryForObject("SELECT stock FROM products WHERE id=?", Integer.class, one)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM orders WHERE buyer_id=?", Integer.class, buyer.id())).isZero();
        assertThat(request(buyer, get("/api/cart"), null)).hasSize(2);
    }

    @Test void imagesAndProductsAreOwnedAndSearchRespectsSchool() throws Exception {
        var seller = account();
        var stranger = account();
        var product = product(seller, 1);
        mvc.perform(put("/api/products/" + product.get("id").asLong() + "/status")
                .header("Authorization", "Bearer " + stranger.token())
                .contentType("application/json").content("{\"status\":\"OFF_SHELF\"}"))
                .andExpect(status().isForbidden());
        var blank = new MockMultipartFile("file", "fake.jpg", "image/jpeg", "not an image".getBytes());
        mvc.perform(multipart("/api/uploads").file(blank)
                .header("Authorization", "Bearer " + seller.token())).andExpect(status().isBadRequest());
        var empty = request(null, get("/api/products").param("school", "不存在的学校"), null);
        assertThat(empty.get("records")).isEmpty();
        var listed = request(null, get("/api/products").param("school", "集成测试大学").param("campus", "测试校区"), null);
        assertThat(listed.get("records")).isNotEmpty();
    }
}
