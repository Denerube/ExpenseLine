package be.rubikub.expenseline.intake.internal;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.enterprise.context.ApplicationScoped;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Base64;

/**
 * Client for the Mistral OCR API ({@code POST /v1/ocr}).
 *
 * Used as the remote alternative to a locally running Docling serve instance.
 * Sends the document as a base64 data URI and returns the extracted markdown text
 * from all pages concatenated.
 */
@ApplicationScoped
public class MistralOcrClient {

    private static final Logger log = Logger.getLogger(MistralOcrClient.class);
    private static final ObjectMapper JSON = new ObjectMapper();

    private final HttpClient httpClient = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofSeconds(10))
            .build();

    @ConfigProperty(name = "app.mistral.api-key")
    String apiKey;

    @ConfigProperty(name = "app.mistral.base-url")
    String baseUrl;

    @ConfigProperty(name = "app.mistral.ocr-model")
    String ocrModel;

    /**
     * Sends a document to the Mistral OCR API and returns the extracted text.
     *
     * @param bytes     raw file content
     * @param fileType  MIME type of the file (e.g. {@code application/pdf}, {@code image/png})
     * @param fileName  original file name (used for logging only)
     * @return extracted markdown text from all pages
     * @throws RuntimeException if the API call fails or returns a non-2xx status
     */
    public String extractText(byte[] bytes, String fileType, String fileName) {
        String mimeType = (fileType == null || fileType.isBlank()) ? "application/pdf" : fileType;
        String base64 = Base64.getEncoder().encodeToString(bytes);
        String dataUri = "data:" + mimeType + ";base64," + base64;

        try {
            String requestBody = JSON.createObjectNode()
                    .put("model", ocrModel)
                    .set("document", JSON.createObjectNode()
                            .put("type", "document_url")
                            .put("document_url", dataUri))
                    .toString();

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(baseUrl + "/ocr"))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + apiKey)
                    .timeout(Duration.ofSeconds(120))
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                    .build();

            log.infof("Calling Mistral OCR API for file [%s] (type: %s, %d bytes)", fileName, mimeType, bytes.length);

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new RuntimeException(
                        "Mistral OCR API returned status " + response.statusCode() + ": " + response.body());
            }

            return parseMarkdown(response.body());
        } catch (RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new RuntimeException("Failed to call Mistral OCR API for file " + fileName, e);
        }
    }

    /**
     * Concatenates the {@code markdown} field of every page in the OCR response.
     */
    private String parseMarkdown(String responseBody) throws Exception {
        JsonNode root = JSON.readTree(responseBody);
        JsonNode pages = root.get("pages");
        if (pages == null || !pages.isArray()) {
            throw new IllegalStateException("Mistral OCR response has no 'pages' array: " + responseBody);
        }
        StringBuilder sb = new StringBuilder();
        for (JsonNode page : pages) {
            JsonNode markdown = page.get("markdown");
            if (markdown != null && !markdown.isNull()) {
                if (!sb.isEmpty()) {
                    sb.append("\n\n");
                }
                sb.append(markdown.asText());
            }
        }
        return sb.toString();
    }
}
