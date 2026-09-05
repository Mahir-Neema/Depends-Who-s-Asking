package com.securerag.ingest;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.springframework.stereotype.Service;

@Service
public class TextExtractor {

    public String extract(String filename, byte[] bytes) {
        String lower = filename.toLowerCase(Locale.ROOT);
        try {
            if (lower.endsWith(".pdf")) {
                return extractPdf(bytes);
            }
            if (lower.endsWith(".docx")) {
                return extractDocx(bytes);
            }
            if (lower.endsWith(".txt") || lower.endsWith(".md")) {
                return new String(bytes, StandardCharsets.UTF_8);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Failed to extract text from " + filename, e);
        }
        throw new UnsupportedFormatException(filename);
    }

    private String extractPdf(byte[] bytes) throws IOException {
        try (PDDocument doc = Loader.loadPDF(bytes)) {
            return stripNullBytes(new PDFTextStripper().getText(doc));
        }
    }

    private String extractDocx(byte[] bytes) throws IOException {
        try (XWPFDocument doc = new XWPFDocument(new ByteArrayInputStream(bytes));
             XWPFWordExtractor extractor = new XWPFWordExtractor(doc)) {
            return stripNullBytes(extractor.getText());
        }
    }

    /** Remove null bytes that break PostgreSQL UTF-8 encoding. */
    private String stripNullBytes(String text) {
        return text.replace("\0", "");
    }
}
