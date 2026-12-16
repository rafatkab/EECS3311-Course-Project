package com.eecs3311.backend.evaluation;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class EvalTraceTests {
    private final ObjectMapper json = new ObjectMapper();

    @Test void eachInputUsesItsOwnExportLeaseAndOrdinaryCallsDoNotExport() throws Exception {
        var received = new ArrayList<String>();
        HttpServer receiver = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        receiver.createContext("/v1/traces", exchange -> {
            synchronized (received) { received.add(exchange.getRequestHeaders().getFirst("Authorization")); }
            assertThat(exchange.getRequestBody().readAllBytes()).isNotEmpty();
            exchange.getResponseHeaders().add("Content-Type", "application/x-protobuf");
            exchange.sendResponseHeaders(200, -1);
            exchange.close();
        });
        receiver.start();
        try {
            for (String lease : List.of("first-input", "second-input")) {
                try (var trace = new EvalTrace(settings(receiver, lease))) {
                    try (var model = EvalTrace.observeModel("fixture-model")) {
                        model.input("[{\"role\":\"user\",\"content\":\"course question\"}]");
                        model.output("[{\"role\":\"assistant\",\"content\":\"course answer\"}]", 4, 3);
                    }
                    assertThat(trace.finish()).isTrue();
                }
            }
            try (var ordinary = EvalTrace.observeModel("normal-application-call")) {
                ordinary.input("not an evaluation Input");
                ordinary.output("not exported", 1, 1);
            }
            synchronized (received) {
                assertThat(received).containsExactly("Bearer first-input", "Bearer second-input");
            }
        } finally { receiver.stop(0); }
    }

    @Test void aRejectedExportIsReportedAsFailure() throws Exception {
        HttpServer receiver = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        receiver.createContext("/v1/traces", exchange -> {
            exchange.getRequestBody().readAllBytes();
            exchange.sendResponseHeaders(400, -1);
            exchange.close();
        });
        receiver.start();
        try (var trace = new EvalTrace(settings(receiver, "rejected-input"))) {
            assertThat(trace.finish()).isFalse();
        } finally { receiver.stop(0); }
    }

    @Test void missingCaptureSettingsDoNotPreventLaterInputs() {
        for (int input = 0; input < 2; input++) {
            try (var trace = new EvalTrace(json.createObjectNode())) {
                try (var model = EvalTrace.observeModel("fixture-model")) {
                    model.input("actual input");
                    model.output("actual output", 1, 1);
                }
                assertThat(trace.finish()).isFalse();
            }
        }
    }

    private com.fasterxml.jackson.databind.JsonNode settings(HttpServer receiver, String lease) {
        return json.valueToTree(Map.of(
                "OTEL_EXPORTER_OTLP_TRACES_ENDPOINT", "http://127.0.0.1:" + receiver.getAddress().getPort() + "/v1/traces",
                "OTEL_EXPORTER_OTLP_TRACES_PROTOCOL", "http/protobuf",
                "OTEL_EXPORTER_OTLP_TRACES_HEADERS", "Authorization=Bearer " + lease));
    }
}
