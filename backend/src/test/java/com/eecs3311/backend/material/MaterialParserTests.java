package com.eecs3311.backend.material;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MaterialParserTests {
    private final MaterialParser parser = new MaterialParser();

    @Test void preservesUnicodeAndLineBreaksAfterRemovingBomAndWindowsDirectories() {
        var parsed = parser.parse("C:\\uploads\\caf\u00e9.TXT",
                "\uFEFF  R\u00e9sum\u00e9 \uD83D\uDE00\nSecond\tline.  ".getBytes(StandardCharsets.UTF_8));
        assertThat(parsed.fileName()).isEqualTo("caf\u00e9.TXT");
        assertThat(parsed.fileType()).isEqualTo("text/plain");
        assertThat(parsed.text()).isEqualTo("R\u00e9sum\u00e9 \uD83D\uDE00\nSecond\tline.");
    }

    @Test void acceptsExactlyTheTextLimitAndRejectsOneAdditionalCharacter() {
        String text = "a".repeat(1_000_000);
        assertThat(parser.parse("notes.txt", text.getBytes(StandardCharsets.UTF_8)).text()).hasSize(1_000_000);
        rejected("notes.txt", (text + "a").getBytes(StandardCharsets.UTF_8), HttpStatus.BAD_REQUEST, "character limit");
    }

    @Test void acceptsMaximumFilenameLengthAndRejectsOneExtraCharacter() {
        String name = "n".repeat(251) + ".txt";
        assertThat(parser.parse(name, "Lecture notes".getBytes(StandardCharsets.UTF_8)).fileName()).hasSize(255);
        rejected("n" + name, "Lecture notes".getBytes(StandardCharsets.UTF_8), HttpStatus.BAD_REQUEST, "file name");
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   ", "folder/", "bad\r\nname.txt"})
    void rejectsMissingOrUnsafeFilenames(String name) {
        rejected(name, "Lecture notes".getBytes(StandardCharsets.UTF_8), HttpStatus.BAD_REQUEST, "name");
    }

    @Test void acceptsFiveHundredPdfPagesAndRejectsFiveHundredAndOne() throws Exception {
        try (var document = new PDDocument()) {
            for (int page = 0; page < 500; page++) document.addPage(new PDPage());
            try (var stream = new PDPageContentStream(document, document.getPage(0))) {
                stream.beginText();
                stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                stream.newLineAtOffset(50, 700);
                stream.showText("Readable course notes");
                stream.endText();
            }
            assertThat(parser.parse("notes.pdf", pdfBytes(document)).text()).isEqualTo("Readable course notes");
            document.addPage(new PDPage());
            rejected("notes.pdf", pdfBytes(document), HttpStatus.BAD_REQUEST, "500 pages");
        }
    }

    @Test void rejectsEncryptedPdfEvenWhenTheEmptyUserPasswordOpensIt() throws Exception {
        try (var document = new PDDocument()) {
            document.addPage(new PDPage());
            document.protect(new StandardProtectionPolicy("fixture-owner", "", new AccessPermission()));
            rejected("notes.pdf", pdfBytes(document), HttpStatus.BAD_REQUEST, "Encrypted PDFs");
        }
    }

    @Test void rejectsDocxArchivesWithExcessiveExpandedContent() throws Exception {
        try (var bytes = new ByteArrayOutputStream(); var zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("word/document.xml"));
            byte[] block = new byte[1024];
            for (int i = 0; i < 20 * 1024 + 1; i++) zip.write(block);
            zip.closeEntry();
            zip.finish();
            rejected("notes.docx", bytes.toByteArray(), HttpStatus.BAD_REQUEST, "expanded data");
        }
    }

    @Test void rejectsDocxArchivesWithMoreThanOneThousandEntries() throws Exception {
        try (var bytes = new ByteArrayOutputStream(); var zip = new ZipOutputStream(bytes)) {
            for (int i = 0; i < 1001; i++) {
                zip.putNextEntry(new ZipEntry("part-" + i));
                zip.closeEntry();
            }
            zip.finish();
            rejected("notes.docx", bytes.toByteArray(), HttpStatus.BAD_REQUEST, "too many archive entries");
        }
    }

    private byte[] pdfBytes(PDDocument document) throws Exception {
        try (var bytes = new ByteArrayOutputStream()) {
            document.save(bytes);
            return bytes.toByteArray();
        }
    }

    private void rejected(String name, byte[] bytes, HttpStatus status, String reason) {
        assertThatThrownBy(() -> parser.parse(name, bytes)).isInstanceOfSatisfying(ResponseStatusException.class, error -> {
            assertThat(error.getStatusCode()).isEqualTo(status);
            assertThat(error.getReason()).containsIgnoringCase(reason);
        });
    }
}
