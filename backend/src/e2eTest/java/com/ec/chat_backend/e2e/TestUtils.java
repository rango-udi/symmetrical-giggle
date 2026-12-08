package com.ec.chat_backend.e2e;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.restassured.http.ContentType;
import io.restassured.response.Response;
import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static io.restassured.RestAssured.given;

public class TestUtils {

    private static final HttpClient HTTP_CLIENT = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final String MAILPIT_API_URL = System.getenv()
            .getOrDefault("MAILPIT_API_URL", "http://localhost:8025")
            .replaceAll("/+$", "");
    private static final Pattern VERIFICATION_TOKEN_PATTERN = Pattern.compile(
            "verify-email\\?token=([^&\\s\\\"'<>]+)");

    public static String randomEmail(String prefix) {
        return prefix + "+" + System.currentTimeMillis() + "@example.com";
    }

    public static Map<String, Object> registerUser(String email, String password, String displayName) {
        Response response = given()
                .contentType(ContentType.JSON)
                .body(Map.of("email", email, "password", password, "displayName", displayName))
                .when().post("/api/v1/auth/register")
                .then().statusCode(201)
                .extract().response();
        Map<String, Object> account = response.as(Map.class);
        try {
            verifyRegisteredEmail(email);
        } catch (Exception exception) {
            throw new AssertionError("Could not verify the registration email for " + email, exception);
        }
        return account;
    }

    private static void verifyRegisteredEmail(String email) throws Exception {
        long deadline = System.nanoTime() + Duration.ofSeconds(45).toNanos();
        while (System.nanoTime() < deadline) {
            HttpRequest messagesRequest = HttpRequest.newBuilder()
                    .uri(URI.create(MAILPIT_API_URL + "/api/v1/messages"))
                    .timeout(Duration.ofSeconds(5))
                    .GET()
                    .build();
            HttpResponse<String> messagesResponse = HTTP_CLIENT.send(
                    messagesRequest, HttpResponse.BodyHandlers.ofString());
            if (messagesResponse.statusCode() == 200) {
                JsonNode messages = OBJECT_MAPPER.readTree(messagesResponse.body()).path("messages");
                for (JsonNode message : messages) {
                    if (!isRecipient(message.path("To"), email)) {
                        continue;
                    }
                    String messageId = message.path("ID").asText(message.path("Id").asText(""));
                    if (messageId.isBlank()) {
                        continue;
                    }
                    String token = readVerificationToken(messageId);
                    if (token != null) {
                        given()
                                .contentType(ContentType.JSON)
                                .body(Map.of("verificationToken", token))
                                .when().post(ApiTestBase.baseUrl + "/api/v1/auth/verify-email")
                                .then().statusCode(204);
                        return;
                    }
                }
            }
            Thread.sleep(250);
        }
        throw new AssertionError("No verification email arrived in Mailpit for " + email);
    }

    private static boolean isRecipient(JsonNode recipients, String email) {
        if (!recipients.isArray()) {
            return false;
        }
        for (JsonNode recipient : recipients) {
            String address = recipient.path("Email").asText(
                    recipient.path("Address").asText(
                            recipient.path("email").asText(recipient.path("address").asText(""))));
            if (email.equalsIgnoreCase(address)) {
                return true;
            }
        }
        return false;
    }

    private static String readVerificationToken(String messageId) throws Exception {
        HttpRequest detailRequest = HttpRequest.newBuilder()
                .uri(URI.create(MAILPIT_API_URL + "/api/v1/message/" + messageId))
                .timeout(Duration.ofSeconds(5))
                .GET()
                .build();
        HttpResponse<String> detailResponse = HTTP_CLIENT.send(
                detailRequest, HttpResponse.BodyHandlers.ofString());
        if (detailResponse.statusCode() != 200) {
            return null;
        }
        JsonNode detail = OBJECT_MAPPER.readTree(detailResponse.body());
        String body = detail.path("Text").asText("") + "\\n" + detail.path("HTML").asText("");
        Matcher matcher = VERIFICATION_TOKEN_PATTERN.matcher(body);
        if (!matcher.find()) {
            return null;
        }
        return URLDecoder.decode(matcher.group(1), StandardCharsets.UTF_8);
    }

    public static Map<String, Object> loginUser(String email, String password) {
        Response response = given()
                .contentType(ContentType.JSON)
                .body(Map.of("email", email, "password", password))
                .when().post("/api/v1/auth/login")
                .then().statusCode(200)
                .extract().response();
        return response.as(Map.class);
    }

    public static Map<String, Object> refreshToken(String refreshToken) {
        Response response = given()
                .contentType(ContentType.JSON)
                .body(Map.of("refreshToken", refreshToken))
                .when().post("/api/v1/auth/refresh")
                .then().statusCode(200)
                .extract().response();
        return response.as(Map.class);
    }
}
