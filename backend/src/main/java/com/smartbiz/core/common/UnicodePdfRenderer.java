package com.smartbiz.core.common;

import org.openpdf.text.Document;
import org.openpdf.text.Rectangle;
import org.openpdf.text.pdf.BaseFont;
import org.openpdf.text.pdf.GlyphLayoutManager;
import org.openpdf.text.pdf.PdfContentByte;
import org.openpdf.text.pdf.PdfWriter;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

/**
 * Renders line-oriented PDF pages with an embedded Unicode TrueType font.
 * OpenPDF's GlyphLayoutManager uses the JDK text layout engine for Devanagari shaping,
 * and ActualText keeps the extracted text aligned with the visible text.
 */
public final class UnicodePdfRenderer {

    private static final String FONT_RESOURCE = "/fonts/Mukta-Regular.ttf";
    public static final float PAGE_WIDTH = 612f;
    public static final float PAGE_HEIGHT = 792f;
    public static final float RIGHT_MARGIN = 24f;
    private static final float FOOTER_Y = 28f;

    public enum Align {
        LEFT,
        RIGHT
    }

    public sealed interface Line permits TextLine, ColumnsLine, RuleLine {
    }

    public record TextLine(String text) implements Line {
    }

    public record Cell(String text, float x, float maxWidth, Align align) {
    }

    public record ColumnsLine(List<Cell> cells) implements Line {
    }

    public record RuleLine() implements Line {
    }

    private UnicodePdfRenderer() {
    }

    public static Line text(String text) {
        return new TextLine(text);
    }

    public static Line rule() {
        return new RuleLine();
    }

    public static Cell cell(String text, float x, float maxWidth, Align align) {
        return new Cell(text, x, maxWidth, align);
    }

    public static Line columns(Cell... cells) {
        return new ColumnsLine(List.of(cells));
    }

    public static byte[] render(
            List<List<Line>> pages,
            float fontSize,
            float leftMargin,
            float lineHeight,
            float topY,
            boolean showPageNumbers
    ) {
        try (InputStream fontStream = UnicodePdfRenderer.class.getResourceAsStream(FONT_RESOURCE)) {
            if (fontStream == null) {
                throw new IllegalStateException("PDF font resource not found: " + FONT_RESOURCE);
            }
            GlyphLayoutManager glyphLayoutManager = new GlyphLayoutManager().setWriteActualText(true);
            org.openpdf.text.Font font = glyphLayoutManager.loadFont(
                    "Mukta-Regular.ttf",
                    fontStream,
                    fontSize
            );
            BaseFont baseFont = font.getBaseFont();

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            Document document = new Document(new Rectangle(PAGE_WIDTH, PAGE_HEIGHT), 0, 0, 0, 0);
            document.setGlyphLayoutManager(glyphLayoutManager);
            PdfWriter writer = PdfWriter.getInstance(document, out);
            writer.setPdfVersion(PdfWriter.VERSION_1_4);
            writer.setGlyphLayoutManager(glyphLayoutManager);
            document.open();

            PdfContentByte content = writer.getDirectContent();
            int totalPages = Math.max(1, pages.size());
            for (int p = 0; p < totalPages; p++) {
                if (p > 0) {
                    document.newPage();
                }
                List<Line> lines = p < pages.size() ? pages.get(p) : List.of();
                float y = topY;
                for (Line line : lines) {
                    drawLine(content, glyphLayoutManager, baseFont, fontSize, leftMargin, y, line);
                    y -= lineHeight;
                }
                if (showPageNumbers) {
                    drawText(
                            content,
                            glyphLayoutManager,
                            baseFont,
                            fontSize,
                            leftMargin,
                            FOOTER_Y,
                            "Page " + (p + 1) + " of " + totalPages
                    );
                }
            }
            document.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to render PDF", ex);
        }
    }

    private static void drawLine(
            PdfContentByte content,
            GlyphLayoutManager glyphLayoutManager,
            BaseFont baseFont,
            float fontSize,
            float leftMargin,
            float y,
            Line line
    ) {
        if (line instanceof TextLine textLine) {
            String text = fitText(
                    glyphLayoutManager,
                    baseFont,
                    fontSize,
                    sanitize(baseFont, textLine.text()),
                    PAGE_WIDTH - leftMargin - RIGHT_MARGIN
            );
            drawText(content, glyphLayoutManager, baseFont, fontSize, leftMargin, y, text);
        } else if (line instanceof ColumnsLine columnsLine) {
            for (Cell cell : columnsLine.cells()) {
                String text = fitText(
                        glyphLayoutManager,
                        baseFont,
                        fontSize,
                        sanitize(baseFont, cell.text()),
                        cell.maxWidth()
                );
                float x = cell.x();
                if (cell.align() == Align.RIGHT) {
                    x -= textWidth(glyphLayoutManager, baseFont, fontSize, text);
                }
                drawText(content, glyphLayoutManager, baseFont, fontSize, x, y, text);
            }
        } else if (line instanceof RuleLine) {
            content.setLineWidth(0.5f);
            content.moveTo(leftMargin, y + 2f);
            content.lineTo(PAGE_WIDTH - RIGHT_MARGIN, y + 2f);
            content.stroke();
        }
    }

    private static void drawText(
            PdfContentByte content,
            GlyphLayoutManager glyphLayoutManager,
            BaseFont baseFont,
            float fontSize,
            float x,
            float y,
            String text
    ) {
        if (text == null || text.isEmpty()) {
            return;
        }
        content.beginText();
        content.setFontAndSize(baseFont, fontSize);
        content.setTextMatrix(x, y);
        glyphLayoutManager.showText(content, baseFont, fontSize, text);
        content.endText();
    }

    private static String sanitize(BaseFont baseFont, String text) {
        if (text == null) {
            return "";
        }
        String normalized = text.replace('\r', ' ').replace('\n', ' ').replace('\t', ' ');
        StringBuilder sanitized = new StringBuilder(normalized.length());
        for (int i = 0; i < normalized.length(); ) {
            int codePoint = normalized.codePointAt(i);
            i += Character.charCount(codePoint);
            if (baseFont.charExists(codePoint)) {
                sanitized.appendCodePoint(codePoint);
            } else {
                sanitized.append('?');
            }
        }
        return sanitized.toString();
    }

    private static String fitText(
            GlyphLayoutManager glyphLayoutManager,
            BaseFont baseFont,
            float fontSize,
            String text,
            float maxWidth
    ) {
        if (text.isEmpty() || textWidth(glyphLayoutManager, baseFont, fontSize, text) <= maxWidth) {
            return text;
        }
        String suffix = "...";
        float suffixWidth = textWidth(glyphLayoutManager, baseFont, fontSize, suffix);
        if (suffixWidth > maxWidth) {
            return "";
        }
        StringBuilder fitted = new StringBuilder();
        for (int codePoint : text.codePoints().toArray()) {
            String candidate = new String(Character.toChars(codePoint));
            String next = fitted.toString() + candidate;
            if (textWidth(glyphLayoutManager, baseFont, fontSize, next) + suffixWidth > maxWidth) {
                break;
            }
            fitted.append(candidate);
        }
        return fitted + suffix;
    }

    private static float textWidth(
            GlyphLayoutManager glyphLayoutManager,
            BaseFont baseFont,
            float fontSize,
            String text
    ) {
        if (text == null || text.isEmpty()) {
            return 0f;
        }
        return (float) glyphLayoutManager
                .computeGlyphVector(baseFont, fontSize, text)
                .getLogicalBounds()
                .getWidth();
    }
}
