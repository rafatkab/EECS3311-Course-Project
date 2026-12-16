package com.eecs3311.backend.ai;

import com.eecs3311.backend.material.LearningMaterial;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CourseContextRetrieverTests {
    private final CourseContextRetriever retriever = new CourseContextRetriever();
    private final UUID course = UUID.randomUUID();

    @Test void equalRankedSourcesHaveStableOrderAndAtMostSixCitations() {
        var materials = IntStream.range(0, 8).mapToObj(index -> material("notes-" + index + ".txt",
                "Repository interfaces separate application behavior from SQL storage details.")).toList();
        var first = retriever.retrieve(materials, "What is a repository?", List.of());
        var second = retriever.retrieve(materials, "What is a repository?", List.of());
        assertThat(first).isEqualTo(second).hasSize(6);
        assertThat(first).extracting(CourseContextRetriever.Excerpt::fileName)
                .containsExactly("notes-0.txt", "notes-1.txt", "notes-2.txt", "notes-3.txt", "notes-4.txt", "notes-5.txt");
        assertThat(first).extracting(CourseContextRetriever.Excerpt::id).containsExactly(1, 2, 3, 4, 5, 6);
    }

    @Test void citationOffsetsPreserveSurrogatePairsAtChunkBoundaries() {
        String source = "Repository " + "a".repeat(688) + "\uD83D\uDE00" + " useful course notes. ".repeat(70);
        var material = material("unicode.txt", source);
        var excerpts = retriever.retrieve(List.of(material), "Give me an overview", List.of());
        assertThat(excerpts).hasSizeGreaterThan(1);
        for (var excerpt : excerpts) {
            assertThat(excerpt.quote()).isEqualTo(source.substring(excerpt.startOffset(), excerpt.endOffset()));
            assertThat(excerpt.quote()).hasSizeLessThanOrEqualTo(700);
            assertThat(Character.isLowSurrogate(excerpt.quote().charAt(0))).isFalse();
            assertThat(Character.isHighSurrogate(excerpt.quote().charAt(excerpt.quote().length() - 1))).isFalse();
            assertThat(excerpt.citation().quote()).isEqualTo(excerpt.quote());
            assertThat(excerpt.citation().materialId()).isEqualTo(material.materialId());
        }
    }

    @Test void distinguishesMissingReadableMaterialFromAnUnmatchedQuestion() {
        assertThatThrownBy(() -> retriever.retrieve(List.of(), "Repository", List.of()))
                .isInstanceOf(AiFailure.class).hasMessageContaining("not enough readable");
        var notes = material("notes.txt", "Repository interfaces separate application behavior from SQL storage details.");
        assertThat(retriever.retrieve(List.of(notes), "Astrophysics", List.of())).isEmpty();
    }

    @Test void acceptsExactlyTheAggregateTextLimitAndRejectsOneCharacterMore() {
        var first = material("first.txt", "x ".repeat(250_000));
        var second = material("second.txt", "x ".repeat(250_000));
        assertThat(retriever.retrieve(List.of(first, second), "Give me an overview", List.of())).isNotEmpty();
        var tooMuch = material("second.txt", second.getContent() + "x");
        assertThatThrownBy(() -> retriever.retrieve(List.of(first, tooMuch), "Give me an overview", List.of()))
                .isInstanceOfSatisfying(AiFailure.class, error -> assertThat(error.status()).isEqualTo(413));
    }

    private LearningMaterial material(String name, String text) {
        return new LearningMaterial(UUID.randomUUID(), course, name, "text/plain", text.length(), Instant.EPOCH, text);
    }
}
