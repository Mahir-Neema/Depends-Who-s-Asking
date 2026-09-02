package com.securerag.ingest;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextExtractorTest {

    private final TextExtractor extractor = new TextExtractor();

    @Test
    void extractsPlainTextAndMarkdownVerbatim() {
        byte[] bytes = "# Q3 Report\nRevenue was $42M.".getBytes(StandardCharsets.UTF_8);
        assertEquals("# Q3 Report\nRevenue was $42M.", extractor.extract("report.md", bytes));
        assertEquals("# Q3 Report\nRevenue was $42M.", extractor.extract("report.txt", bytes));
    }

    @Test
    void extractsPdfText() throws IOException {
        String extracted = extractor.extract("report.pdf", pdfWithText("Revenue was 42 million dollars"));
        assertTrue(extracted.contains("Revenue was 42 million dollars"), "got: " + extracted);
    }

    @Test
    void extractsDocxText() throws IOException {
        String extracted = extractor.extract("report.docx", docxWithText("Roadmap for Q4"));
        assertTrue(extracted.contains("Roadmap for Q4"), "got: " + extracted);
    }

    @Test
    void rejectsUnsupportedFormats() {
        assertThrows(UnsupportedFormatException.class,
                () -> extractor.extract("data.xlsx", new byte[0]));
    }

    private byte[] pdfWithText(String text) throws IOException {
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage();
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.beginText();
                cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                cs.newLineAtOffset(72, 700);
                cs.showText(text);
                cs.endText();
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            doc.save(out);
            return out.toByteArray();
        }
    }

    private byte[] docxWithText(String text) throws IOException {
        try (XWPFDocument doc = new XWPFDocument()) {
            doc.createParagraph().createRun().setText(text);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            doc.write(out);
            return out.toByteArray();
        }
    }
}
