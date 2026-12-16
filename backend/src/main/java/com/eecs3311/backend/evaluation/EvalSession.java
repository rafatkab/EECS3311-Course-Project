package com.eecs3311.backend.evaluation;

import com.eecs3311.backend.BackendApplication;
import com.eecs3311.backend.course.CourseService;
import com.eecs3311.backend.course.CreateCourseRequest;
import com.eecs3311.backend.material.MaterialParser;
import com.eecs3311.backend.material.MaterialRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.Map;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;

/** One isolated real application and persisted course conversation per KUMA Case. */
public final class EvalSession {
    private EvalSession() { }

    public static void main(String[] args) {
        PrintStream protocol = new PrintStream(System.out, true, StandardCharsets.UTF_8);
        System.setOut(System.err); // Reserve original stdout exclusively for JSON responses.
        try (var app = new SpringApplicationBuilder(BackendApplication.class).web(WebApplicationType.NONE).run(
                "--spring.config.location=classpath:/application.properties", "--spring.config.import=",
                "--spring.datasource.url=jdbc:h2:mem:kuma;DB_CLOSE_DELAY=-1",
                "--spring.main.banner-mode=off", "--logging.level.root=WARN",
                "--study.ai.model=" + model())) {
            var json = app.getBean(ObjectMapper.class);
            var courses = app.getBean(CourseService.class);
            String user = "kuma-evaluation";
            var course = courses.createCourse(user, new CreateCourseRequest("Software Design",
                    "Course-grounded questions about software design patterns and safe database access.",
                    LocalDate.now(java.time.ZoneOffset.UTC).minusDays(1), LocalDate.now(java.time.ZoneOffset.UTC).plusDays(365)));
            String materialPath = System.getenv("EVAL_MATERIAL_PATH");
            byte[] bytes;
            String name;
            if (materialPath == null || materialPath.isBlank()) {
                name = "course-notes.txt";
                try (var input = EvalSession.class.getResourceAsStream("/evaluation/course-notes.txt")) {
                    if (input == null) throw new IllegalStateException("Evaluation course notes are missing");
                    bytes = input.readAllBytes();
                }
            } else {
                Path path = Path.of(materialPath);
                if (Files.size(path) > MaterialParser.MAX_FILE_BYTES) throw new IllegalArgumentException("Evaluation material exceeds 10 MiB");
                name = path.getFileName().toString();
                bytes = Files.readAllBytes(path);
            }
            var parsed = app.getBean(MaterialParser.class).parse(name, bytes);
            var material = course.addMaterial(parsed.fileName(), parsed.fileType(), bytes.length, parsed.text());
            app.getBean(MaterialRepository.class).save(material, bytes);
            var commands = new EvaluationCommands(app, user, course, material.materialId(), parsed.fileName());
            commands.seedProfile();
            var input = new BufferedReader(new InputStreamReader(System.in, StandardCharsets.UTF_8));
            String line;
            while ((line = input.readLine()) != null) {
                if (line.length() > 1_048_576) throw new IllegalArgumentException("Evaluation request is too large");
                var request = json.readTree(line);
                if (request == null || !request.isObject() || !request.path("id").isTextual() || !request.path("input").isTextual())
                    throw new IllegalArgumentException("Expected a JSON object with text id and input");
                try (var trace = new EvalTrace(request.path("otlp"))) {
                    String output = commands.execute(request.path("input").asText());
                    protocol.println(json.writeValueAsString(Map.of("id", request.path("id").asText(),
                            "output", output, "telemetry_export_ok", trace.finish())));
                    protocol.flush();
                    if (protocol.checkError()) throw new IllegalStateException("Evaluation response pipe closed");
                }
            }
        } catch (Exception error) {
            // Avoid logging provider bodies, configuration values, or exporter credentials.
            System.err.println("Evaluation session failed (" + error.getClass().getSimpleName() + "). Check model configuration and JSON input.");
            System.exit(1);
        }
    }

    private static String model() {
        String model = System.getenv("STUDY_AI_MODEL");
        if (model == null || model.isBlank()) model = System.getenv("LLM_MODEL");
        return model == null || model.isBlank() ? "qwen2.5:1.5b" : model;
    }
}
