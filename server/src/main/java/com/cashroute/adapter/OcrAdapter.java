package com.cashroute.adapter;

import java.util.List;

import com.cashroute.dto.AiParsedTransaction;

/**
 * Adapter for OCR-based document text extraction.
 * <p>
 * The caller is responsible for splitting the source document into page images
 * (e.g. rendering each PDF page to PNG via PDFBox). Each entry in
 * {@code pageImages} is a raw image byte array. All pages are treated as a
 * single logical document by the GLM-OCR pipeline.
 * <p>
 * The {@code imageMimeType} must describe the format of each page image
 * (e.g. {@code "image/png"}, {@code "image/jpeg"}).
 */
public interface OcrAdapter {

    /**
     * Extracts readable Markdown text from a sequence of document page images.
     * Used in Mode A (two-step pipeline: OCR → LLM extraction).
     *
     * @param pageImages    one byte[] per page; all pages treated as one document
     * @param imageMimeType MIME type of each page image (e.g. {@code "image/png"})
     */
    String extractText(List<byte[]> pageImages, String imageMimeType);

    /**
     * Extracts structured transactions directly from a sequence of document page images.
     * Used in Mode B (single-step pipeline: GLM-OCR extraction).
     *
     * @param pageImages    one byte[] per page; all pages treated as one document
     * @param imageMimeType MIME type of each page image (e.g. {@code "image/png"})
     */
    List<AiParsedTransaction> extractTransactions(List<byte[]> pageImages, String imageMimeType);
}
