package com.pranit.helpdesk.portfolio;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** WordPiece encoding and mean pooling for the pinned, 64-dimensional Potion model. */
@Component
@Profile("portfolio")
public class SupportEmbeddings {
  private static final int WIDTH = 64;
  private static final Pattern WORD = Pattern.compile("[a-z0-9]+|[^\\s\\p{L}\\p{N}]");
  private final Map<String, Integer> vocabulary = new HashMap<>();
  private final FloatBuffer weights;
  private final Map<String, float[]> routes = new LinkedHashMap<>();

  public SupportEmbeddings(@Value("${helpdesk.model.path:}") String directory) throws IOException {
    if (directory.isBlank()) {
      weights = null;
      return;
    }
    Path root = Path.of(directory);
    for (String token : Files.readAllLines(root.resolve("vocab.txt"))) {
      vocabulary.put(token, vocabulary.size());
    }
    ByteBuffer file =
        ByteBuffer.wrap(Files.readAllBytes(root.resolve("model.safetensors")))
            .order(ByteOrder.LITTLE_ENDIAN);
    int headerLength = Math.toIntExact(file.getLong());
    file.position(8 + headerLength);
    weights = file.slice().order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
    if (weights.remaining() != WIDTH * vocabulary.size())
      throw new IOException("Unexpected model shape");
    routes.put(
        "Billing",
        encode(
            "billing payment refund transaction bank charged debit credit invoice duplicate charge"
                + " money"));
    routes.put(
        "Delivery",
        encode(
            "delivery shipment courier parcel tracking late package never arrived shipping delayed"
                + " logistics"));
    routes.put(
        "Product defect",
        encode(
            "broken device defective damaged hardware faulty product malfunction replacement repair"
                + " won't power on"));
    routes.put(
        "General support",
        encode("general question account access help information settings instructions"));
  }

  public boolean available() {
    return weights != null;
  }

  // Keep the local adapter separate from the optional OpenAI bean used for pgvector.
  private final EmbeddingModel model =
      new EmbeddingModel() {
        @Override
        public int dimensions() {
          return WIDTH;
        }

        @Override
        public float[] embed(Document document) {
          return embed(document.getText());
        }

        @Override
        public EmbeddingResponse call(EmbeddingRequest request) {
          if (!available()) throw new IllegalStateException("Potion model not loaded");
          var results = new ArrayList<Embedding>();
          for (String text : request.getInstructions()) {
            results.add(new Embedding(encode(text), results.size()));
          }
          return new EmbeddingResponse(results);
        }
      };

  float[] vector(String text) {
    return model.embed(text);
  }

  private float[] encode(String text) {
    float[] result = new float[WIDTH];
    String normalized =
        Normalizer.normalize(text.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
            .replaceAll("\\p{M}+", "");
    var words = WORD.matcher(normalized);
    while (words.find()) {
      addWord(words.group(), result);
    }
    double norm = Math.sqrt(dot(result, result));
    if (norm > 0) {
      for (int i = 0; i < WIDTH; i++) result[i] /= norm;
    }
    return result;
  }

  // Skip unknown words in full. Partial matches would bias the ticket's meaning.
  private void addWord(String word, float[] result) {
    if (word.length() > 100) return;
    int[] tokens = new int[word.length()];
    int count = 0;
    int start = 0;
    while (start < word.length()) {
      String prefix = start == 0 ? "" : "##";
      int end = word.length();
      while (end > start && !vocabulary.containsKey(prefix + word.substring(start, end))) {
        end--;
      }
      if (end == start) return;
      tokens[count++] = vocabulary.get(prefix + word.substring(start, end));
      start = end;
    }
    for (int token = 0; token < count; token++) {
      int offset = tokens[token] * WIDTH;
      for (int i = 0; i < WIDTH; i++) result[i] += weights.get(offset + i);
    }
  }

  static double dot(float[] a, float[] b) {
    double score = 0;
    for (int i = 0; i < WIDTH; i++) score += a[i] * b[i];
    return score;
  }

  public double similarity(String first, String second) {
    return dot(vector(first), vector(second));
  }

  public String route(String complaint) {
    float[] query = vector(complaint);
    String best = "General support";
    double threshold = 0.2;
    for (var route : routes.entrySet()) {
      double score = dot(query, route.getValue());
      if (score > threshold) {
        threshold = score;
        best = route.getKey();
      }
    }
    return best;
  }
}
