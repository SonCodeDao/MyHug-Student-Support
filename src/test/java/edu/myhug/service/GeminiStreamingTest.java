package edu.myhug.service;

import static org.junit.jupiter.api.Assertions.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class GeminiStreamingTest {
  @Test
  void synthesisUsesPlainLanguageAndOnlyTheSuppliedPublicGuidance() throws Exception {
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    var request = new AtomicReference<String>();
    server.createContext(
        "/stream",
        exchange -> {
          request.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
          exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
          exchange.sendResponseHeaders(200, 0);
          exchange
              .getResponseBody()
              .write(
                  ("data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":"
                          + "\"Bạn có thể xin giấy xác nhận qua cổng MyHug.\"}]},"
                          + "\"finishReason\":\"STOP\"}]}\n\n")
                      .getBytes(StandardCharsets.UTF_8));
          exchange.close();
        });
    server.start();
    try {
      var client = client(server, 2000);
      String answer =
          client.streamSynthesis(
              "Xin giấy xác nhận sinh viên ntn?",
              List.of(new GeminiAssistantClient.Turn("user", "hỏi về giấy tờ")),
              "Giấy xác nhận sinh viên · Phòng Công tác sinh viên",
              ignored -> {});

      assertEquals("Bạn có thể xin giấy xác nhận qua cổng MyHug.", answer);
      var body = new ObjectMapper().readTree(request.get());
      assertFalse(body.toString().contains("responseSchema"));
      assertFalse(body.toString().contains("responseMimeType"));
      assertTrue(body.toString().contains("Xin giấy xác nhận sinh viên ntn?"));
      assertTrue(body.toString().contains("Giấy xác nhận sinh viên · Phòng Công tác sinh viên"));
      assertTrue(body.toString().contains("Không suy đoán"));
    } finally {
      server.stop(0);
    }
  }

  @Test
  void deliversFirstChunkBeforeTheUpstreamResponseEndsAndSendsConversationRoles() throws Exception {
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    var request = new AtomicReference<String>();
    var finished = new AtomicBoolean();
    var early = new AtomicBoolean();
    server.createContext(
        "/stream",
        exchange -> {
          request.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
          exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
          exchange.sendResponseHeaders(200, 0);
          var out = exchange.getResponseBody();
          out.write(
              "data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Mình hiểu \"}]}}]}\n\n"
                  .getBytes(StandardCharsets.UTF_8));
          out.flush();
          try {
            Thread.sleep(150);
          } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt();
          }
          out.write(
              ("data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"ý"
                      + " bạn.\"}]},\"finishReason\":\"STOP\"}]}\n\n")
                  .getBytes(StandardCharsets.UTF_8));
          finished.set(true);
          out.close();
          exchange.close();
        });
    server.start();
    try {
      var client = client(server, 2000);
      var chunks = new ArrayList<String>();
      String result =
          client.streamAnswer(
              "để thực tập",
              List.of(),
              List.of(
                  new GeminiAssistantClient.Turn("user", "mình cần giấy xác nhận"),
                  new GeminiAssistantClient.Turn("model", "Bạn dùng để làm gì?")),
              chunk -> {
                if (!finished.get()) early.set(true);
                chunks.add(chunk);
              });
      assertEquals("Mình hiểu ý bạn.", result);
      assertTrue(early.get());
      assertEquals(2, chunks.size());
      var body = new ObjectMapper().readTree(request.get());
      assertEquals("user", body.get("contents").get(0).get("role").asText());
      assertEquals("model", body.get("contents").get(1).get("role").asText());
      assertTrue(body.toString().contains("để thực tập"));
    } finally {
      server.stop(0);
    }
  }

  @Test
  void surfacesProviderOverloadInsteadOfReturningLocalText() throws Exception {
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/stream",
        e -> {
          e.sendResponseHeaders(503, -1);
          e.close();
        });
    server.start();
    try {
      var error =
          assertThrows(
              AssistantUnavailableException.class,
              () ->
                  client(server, 1000).streamAnswer("hello", List.of(), List.of(), ignored -> {}));
      assertEquals("BUSY", error.code());
    } finally {
      server.stop(0);
    }
  }

  @Test
  void triesOnlyTheConfiguredFallbackWhenNoTextWasReceived() throws Exception {
    var calls = new AtomicInteger();
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/stream",
        exchange -> {
          if (calls.incrementAndGet() == 1) {
            exchange.sendResponseHeaders(503, -1);
            exchange.close();
            return;
          }
          exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
          exchange.sendResponseHeaders(200, 0);
          exchange
              .getResponseBody()
              .write(
                  ("data:"
                          + " {\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Mình"
                          + " có thể giúp"
                          + " bạn.\"}]},\"finishReason\":\"STOP\"}]}\n\n")
                      .getBytes(StandardCharsets.UTF_8));
          exchange.close();
        });
    server.start();
    try {
      var client = client(server, 1000);
      ReflectionTestUtils.setField(client, "model", "primary");
      ReflectionTestUtils.setField(client, "fallbackModel", "fallback");
      assertEquals(
          "Mình có thể giúp bạn.",
          client.streamAnswer("hello", List.of(), List.of(), ignored -> {}));
      assertEquals(2, calls.get());
    } finally {
      server.stop(0);
    }
  }

  @Test
  void neverMixesTwoModelsAfterAnIncompleteAnswerHasAlreadyStreamed() throws Exception {
    var calls = new AtomicInteger();
    var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    server.createContext(
        "/stream",
        exchange -> {
          calls.incrementAndGet();
          exchange.sendResponseHeaders(200, 0);
          exchange
              .getResponseBody()
              .write(
                  ("data: {\"candidates\":[{\"content\":{\"parts\":[{\"text\":"
                          + "\"Chưa hoàn tất\"}]}}]}\n\n")
                      .getBytes(StandardCharsets.UTF_8));
          exchange.close();
        });
    server.start();
    try {
      var client = client(server, 1000);
      ReflectionTestUtils.setField(client, "fallbackModel", "fallback");
      var chunks = new ArrayList<String>();
      var error =
          assertThrows(
              AssistantUnavailableException.class,
              () -> client.streamAnswer("hello", List.of(), List.of(), chunks::add));
      assertEquals("EMPTY", error.code());
      assertEquals(List.of("Chưa hoàn tất"), chunks);
      assertEquals(1, calls.get());
    } finally {
      server.stop(0);
    }
  }

  private GeminiAssistantClient client(HttpServer server, int timeout) {
    var client =
        new GeminiAssistantClient(
            URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/stream"), timeout);
    ReflectionTestUtils.setField(client, "enabled", true);
    ReflectionTestUtils.setField(client, "apiKey", "test-only");
    return client;
  }
}
