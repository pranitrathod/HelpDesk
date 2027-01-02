package com.pranit.helpdesk.portfolio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pranit.helpdesk.dto.ArticleResponse;
import com.pranit.helpdesk.dto.TicketResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

@ExtendWith(MockitoExtension.class)
class InvestigationBriefServiceTest {
  private static final String KEY = "helpdesk:brief:v2:abc";
  private static final String ANSWER =
      """
      {"hypothesis":"Delay","nextCheck":"Trace order","sources":["KB-8","T-1"]}
      """;
  @Mock StringRedisTemplate redis;
  @Mock ValueOperations<String, String> values;
  @Mock ObjectProvider<ChatModel> models;
  @Mock ChatModel model;
  private final ObjectMapper json = new ObjectMapper();
  private InvestigationBriefService briefs;

  @BeforeEach
  void setUp() {
    when(redis.opsForValue()).thenReturn(values);
    briefs = new InvestigationBriefService(redis, models, json, mock(SupportEmbeddings.class));
    org.springframework.test.util.ReflectionTestUtils.setField(briefs, "cacheEnabled", true);
  }

  private InvestigationService.Brief load() {
    var ticket =
        new TicketResponse(
            1L, "Checkout", "UPI pending", null, null, null, null, Instant.EPOCH, null, null);
    var book =
        new ArticleResponse(
            8L, "payment-callbacks", "Check", "Payment", "Trace order", true, 0, Instant.EPOCH);
    return briefs.retrieve("abc", List.of(ticket), book);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        "invalid",
        "[\"T-1\"]",
        "[\"KB-8\",\"KB-8\"]",
        "[\"KB-8\",\"T-77\"]",
        "{\"a\":\"KB-8\",\"b\":\"T-1\"}"
      })
  void malformedOrInventedCitationsFallBackWithoutCaching(String sources) {
    when(models.getIfAvailable()).thenReturn(model);
    when(model.call(anyString())).thenReturn(ANSWER.replace("[\"KB-8\",\"T-1\"]", sources));
    var result = load();
    assertThat(result.hypothesis()).contains("Verify the cause");
    assertThat(result.nextCheck()).isEqualTo("Trace order");
    verify(values).get(KEY);
    verifyNoMoreInteractions(values);
  }

  @Test
  void validBriefIsReusedForTheSameRevision() throws Exception {
    when(models.getIfAvailable()).thenReturn(model);
    when(model.call(anyString())).thenReturn(ANSWER);
    var first = load();
    assertThat(first.hypothesis()).isEqualTo("Delay");
    String saved = json.writeValueAsString(first);
    verify(values).set(KEY, saved, Duration.ofMinutes(15));
    when(values.get(KEY)).thenReturn(saved);
    assertThat(load()).isEqualTo(first);
    verify(model, times(1)).call(anyString());
  }

  @Test
  void redisFailureStillReturnsGuidance() {
    var offline = new org.springframework.data.redis.RedisConnectionFailureException("offline");
    when(values.get(KEY)).thenThrow(offline);
    doThrow(offline).when(values).set(eq(KEY), anyString(), any(Duration.class));
    var result = load();
    assertThat(result.nextCheck()).isEqualTo("Trace order");
    assertThat(result.sources()).containsExactly("T-1", "KB-8");
  }
}
