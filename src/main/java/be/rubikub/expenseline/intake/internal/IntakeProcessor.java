package be.rubikub.expenseline.intake.internal;

import ai.docling.serve.api.DoclingServeApi;
import ai.docling.serve.api.convert.request.ConvertDocumentRequest;
import ai.docling.serve.api.convert.request.options.ConvertDocumentOptions;
import ai.docling.serve.api.convert.request.options.OutputFormat;
import ai.docling.serve.api.convert.request.options.TableFormerMode;
import ai.docling.serve.api.convert.request.options.VlmModelType;
import ai.docling.serve.api.convert.request.source.FileSource;
import ai.docling.serve.api.convert.response.InBodyConvertDocumentResponse;
import ai.docling.serve.client.DoclingServeClientBuilderFactory;
import be.rubikub.expenseline.costumEvents.TextIntakeEvent;
import be.rubikub.expenseline.intake.IntakeProcessorPublic;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

import java.util.Base64;

/**
 * Handles document intake (OCR / text extraction).
 *
 * The implementation is selected via the {@code app.provider} property:
 * <ul>
 *   <li>{@code local}   -> local Docling serve instance</li>
 *   <li>{@code mistral} -> Mistral OCR API</li>
 * </ul>
 *
 * Both paths produce a {@link TextIntakeEvent} with the extracted text,
 * which is then picked up by the extraction graph.
 */
@ApplicationScoped
class IntakeProcessor implements IntakeProcessorPublic {

    private static final Logger log = Logger.getLogger(IntakeProcessor.class);

    private final Event<TextIntakeEvent> events;
    private final MistralOcrClient mistralOcrClient;

    @ConfigProperty(name = "app.provider")
    String provider;

    @ConfigProperty(name = "app.docling.base-url")
    String doclingBaseUrl;

    @Inject
    IntakeProcessor(Event<TextIntakeEvent> events, MistralOcrClient mistralOcrClient) {
        this.events = events;
        this.mistralOcrClient = mistralOcrClient;
    }

    @Override
    public void processFile(byte[] bytes, String fileType, String fileName) {
        String text;
        if ("mistral".equalsIgnoreCase(provider)) {
            log.infof("Using Mistral OCR API for file [%s]", fileName);
            text = mistralOcrClient.extractText(bytes, fileType, fileName);
        } else {
            log.infof("Using local Docling serve at [%s] for file [%s]", doclingBaseUrl, fileName);
            text = extractWithDocling(bytes, fileName);
        }

        log.infof("Extracted %d characters from [%s]", text.length(), fileName);
        events.fire(new TextIntakeEvent(text, fileType, null));
    }

    // ------------------------------------------------------------------------------------------
    // Local: Docling serve
    // ------------------------------------------------------------------------------------------
    private String extractWithDocling(byte[] bytes, String fileName) {
        DoclingServeApi doclingServeApi = DoclingServeClientBuilderFactory.newBuilder()
                .baseUrl(doclingBaseUrl)
                .build();

        ConvertDocumentRequest request = ConvertDocumentRequest.builder()
                .source(FileSource.builder()
                        .filename(fileName)
                        .base64String(Base64.getEncoder().encodeToString(bytes))
                        .build())
                .options(ConvertDocumentOptions.builder()
                        .toFormat(OutputFormat.DOCTAGS)
                        .tableMode(TableFormerMode.ACCURATE)
                        .vlmPipelineModel(VlmModelType.GRANITE_VISION)
                        .build())
                .build();

        InBodyConvertDocumentResponse response =
                (InBodyConvertDocumentResponse) doclingServeApi.convertSource(request);
        return response.getDocument().getDoctagsContent();
    }
}
