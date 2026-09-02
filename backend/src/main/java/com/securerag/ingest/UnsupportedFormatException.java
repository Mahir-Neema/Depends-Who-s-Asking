package com.securerag.ingest;

public class UnsupportedFormatException extends RuntimeException {
    public UnsupportedFormatException(String filename) {
        super("Unsupported document format: " + filename + " (supported: .pdf, .txt, .md, .docx)");
    }
}
