package com.eecs3311.backend.evaluation;

import com.fasterxml.jackson.databind.JsonNode;
import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.SpanKind;
import io.opentelemetry.api.trace.StatusCode;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.context.Scope;
import io.opentelemetry.exporter.otlp.http.trace.OtlpHttpSpanExporter;
import io.opentelemetry.sdk.common.CompletableResultCode;
import io.opentelemetry.sdk.resources.Resource;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.data.SpanData;
import io.opentelemetry.sdk.trace.export.SimpleSpanProcessor;
import io.opentelemetry.sdk.trace.export.SpanExporter;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/** Input-owned targeted capture for this project's custom JDK HTTP model client. */
public final class EvalTrace implements AutoCloseable {
    private static final ThreadLocal<Tracer> CURRENT = new ThreadLocal<>();
    private final List<SpanData> spans = new ArrayList<>();
    private final SdkTracerProvider provider;
    private final OtlpHttpSpanExporter exporter;
    private final Span root;
    private final Scope scope;
    private boolean finished;

    public EvalTrace(JsonNode settings) {
        OtlpHttpSpanExporter configured = null;
        try {
            if (!"http/protobuf".equals(settings.path("OTEL_EXPORTER_OTLP_TRACES_PROTOCOL").asText()))
                throw new IllegalArgumentException();
            URI endpoint = URI.create(settings.path("OTEL_EXPORTER_OTLP_TRACES_ENDPOINT").asText());
            if (!"http".equals(endpoint.getScheme()) || !Set.of("127.0.0.1", "localhost").contains(endpoint.getHost())
                    || endpoint.getUserInfo() != null || endpoint.getFragment() != null || endpoint.getQuery() != null)
                throw new IllegalArgumentException();
            var builder = OtlpHttpSpanExporter.builder().setEndpoint(endpoint.toString()).setTimeout(Duration.ofSeconds(5));
            String headers = settings.path("OTEL_EXPORTER_OTLP_TRACES_HEADERS").asText();
            for (String header : headers.split(",")) {
                String[] pair = header.split("=", 2);
                if (pair.length != 2) throw new IllegalArgumentException();
                builder.addHeader(pair[0].strip(), java.net.URLDecoder.decode(pair[1].strip(), java.nio.charset.StandardCharsets.UTF_8));
            }
            configured = builder.build();
        } catch (RuntimeException error) {
            System.err.println("Capture note: current Input has no usable loopback OTLP settings.");
        }
        exporter = configured;
        SpanExporter collector = new SpanExporter() {
            public CompletableResultCode export(Collection<SpanData> batch) { spans.addAll(batch); return CompletableResultCode.ofSuccess(); }
            public CompletableResultCode flush() { return CompletableResultCode.ofSuccess(); }
            public CompletableResultCode shutdown() { return CompletableResultCode.ofSuccess(); }
        };
        provider = SdkTracerProvider.builder().setResource(Resource.empty())
                .addSpanProcessor(SimpleSpanProcessor.create(collector)).build();
        Tracer tracer = provider.get("study-planner-evaluation");
        CURRENT.set(tracer);
        root = tracer.spanBuilder("study.agent").setAttribute("gen_ai.operation.name", "invoke_agent").startSpan();
        scope = root.makeCurrent();
    }

    public static ModelCall observeModel(String model) {
        Tracer tracer = CURRENT.get();
        Span span = tracer == null ? Span.getInvalid() : tracer.spanBuilder("chat " + model)
                .setSpanKind(SpanKind.CLIENT).setAttribute("gen_ai.operation.name", "chat")
                .setAttribute("gen_ai.request.model", model).startSpan();
        return new ModelCall(span);
    }

    /** Records the application operation actually dispatched by the evaluation bridge, not a model-chosen tool. */
    public static Operation observeOperation(String name, String arguments) {
        Tracer tracer = CURRENT.get();
        Span span = tracer == null ? Span.getInvalid() : tracer.spanBuilder("execute_tool " + name)
                .setAttribute("gen_ai.operation.name", "execute_tool").setAttribute("gen_ai.tool.name", name)
                .setAttribute("gen_ai.tool.call.arguments", arguments).startSpan();
        return new Operation(span);
    }

    public static final class Operation implements AutoCloseable {
        private final Span span;
        private final Scope scope;
        private boolean returned;
        private Operation(Span span) { this.span = span; this.scope = span.makeCurrent(); }
        public void result(String output) { span.setAttribute("gen_ai.tool.call.result", output); returned = true; }
        public void close() {
            if (!returned) span.setStatus(StatusCode.ERROR, "Application operation did not return");
            scope.close(); span.end();
        }
    }

    public static final class ModelCall implements AutoCloseable {
        private final Span span;
        private boolean success;
        private ModelCall(Span span) { this.span = span; }
        public void input(String messages) { span.setAttribute("gen_ai.input.messages", messages); }
        public void output(String messages, long input, long output) {
            span.setAttribute("gen_ai.output.messages", messages);
            if (input >= 0) span.setAttribute("gen_ai.usage.input_tokens", input);
            if (output >= 0) span.setAttribute("gen_ai.usage.output_tokens", output);
            success = true;
        }
        public void close() {
            if (!success) span.setStatus(StatusCode.ERROR, "Model call did not complete successfully");
            span.end();
        }
    }

    public boolean finish() {
        if (finished) throw new IllegalStateException("Trace already finished");
        finished = true;
        root.end();
        try {
            boolean flushed = provider.forceFlush().join(5, TimeUnit.SECONDS).isSuccess();
            if (!flushed || exporter == null) return false;
            return exporter.export(List.copyOf(spans)).join(5, TimeUnit.SECONDS).isSuccess();
        } catch (RuntimeException error) {
            System.err.println("Capture note: Trace export failed; returning the actual answer.");
            return false;
        }
    }

    public void close() {
        if (!finished) root.end();
        scope.close();
        CURRENT.remove();
        provider.close();
        if (exporter != null) exporter.close();
    }
}
