package com.example.asistenciaqr.document;

import com.example.asistenciaqr.model.labor.CredentialModels.Format;
import com.example.asistenciaqr.model.labor.PeopleModels.Worker;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.qrcode.QRCodeWriter;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.contentstream.operator.Operator;
import org.apache.pdfbox.contentstream.operator.OperatorName;
import org.apache.pdfbox.cos.COSFloat;
import org.apache.pdfbox.cos.COSName;
import org.apache.pdfbox.cos.COSNumber;
import org.apache.pdfbox.pdfparser.PDFStreamParser;
import org.apache.pdfbox.pdfwriter.ContentStreamWriter;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.PDResources;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.common.PDStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts.FontName;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;
import org.springframework.stereotype.Component;

@Component
public class WorkerCardPdf {
    private static final PDType1Font REGULAR = new PDType1Font(FontName.HELVETICA);
    private static final PDType1Font BOLD = new PDType1Font(FontName.HELVETICA_BOLD);
    private static final int INK = 0x102f50;

    public byte[] render(Format format, Worker worker, byte[] photo, String code) {
        float width = format.anchoMm() * 72 / 25.4f;
        float height = format.altoMm() * 72 / 25.4f;
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            PDPage page = new PDPage(new PDRectangle(width, height));
            document.addPage(page);
            try (PDPageContentStream contents = new PDPageContentStream(document, page)) {
                float top = height * .847f;
                fill(contents, INK, 0, top, width, height - top);
                shade(contents, 0x1667a8, width * .69f, top, width * .88f, height, width);
                shade(contents, 0x2e87c8, width * .87f, top, width, height, width);
                text(contents, BOLD, format.marca(), 9.5f, width * .07f, height * .931f, width * .68f, false, 0xffffff);
                text(contents, REGULAR, "Carné de trabajador", 6.8f, width * .07f, height * .884f, width * .68f, false, 0xe1efff);
                fill(contents, 0xeaf3fc, 0, height * .618f, width, top - height * .618f);
                PDImageXObject image = PDImageXObject.createFromByteArray(document, photo, "retrato.jpg");
                float fit = width * .326f / Math.max(image.getWidth(), image.getHeight());
                float imageWidth = image.getWidth() * fit;
                float imageHeight = image.getHeight() * fit;
                fill(contents, 0xffffff, width * .321f, height * .611f, width * .358f, width * .358f);
                contents.drawImage(image, (width - imageWidth) / 2,
                        height * .611f + (width * .358f - imageHeight) / 2, imageWidth, imageHeight);
                text(contents, BOLD, worker.nombre(), 13f, width * .05f, height * .534f, width * .9f, true, INK);
                text(contents, REGULAR, worker.cargo(), 7.5f, width * .05f, height * .488f, width * .9f, true, 0x506880);
                text(contents, BOLD, worker.area(), 7.1f, width * .05f, height * .446f, width * .9f, true, 0x205d8b);
                qr(contents, code, width, height);
                text(contents, REGULAR, "Escanea para marcar asistencia", 6.5f, width * .05f,
                        height * .116f, width * .9f, true, INK);
                fill(contents, 0xf3f7fc, 0, 0, width, height * .09f);
                text(contents, REGULAR, "Código de trabajador", 6.2f, width * .055f,
                        height * .035f, width * .48f, false, 0x506880);
                text(contents, BOLD, worker.codigo(), 6.5f, width * .58f,
                        height * .035f, width * .36f, true, INK);
            }
            document.save(output);
            return output.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("No se pudo generar el PDF del carné.", ex);
        }
    }

    public byte[] replacePhoto(byte[] issuedPdf, byte[] photo) {
        try (var document = Loader.loadPDF(issuedPdf); var output = new ByteArrayOutputStream()) {
            var page = document.getPage(0);
            var parser = new PDFStreamParser(page);
            List<Object> content;
            try {
                content = parser.parse();
            } finally {
                parser.close();
            }
            var portrait = PDImageXObject.createFromByteArray(document, photo, "retrato.jpg");
            replacePortrait(content, page.getResources(), portrait);

            var stream = new PDStream(document);
            try (var encoded = stream.createOutputStream(COSName.FLATE_DECODE)) {
                new ContentStreamWriter(encoded).writeTokens(content);
            }
            page.setContents(stream);
            document.save(output);
            return output.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("No se pudo actualizar la foto del carné.", ex);
        }
    }

    private static void replacePortrait(List<Object> content, PDResources resources, PDImageXObject portrait)
            throws IOException {
        // El retrato es la única imagen del carné. El QR forma parte del dibujo vectorial.
        for (int index = 6; index + 2 < content.size(); index++) {
            if (content.get(index) instanceof Operator transform && OperatorName.CONCAT.equals(transform.getName())
                    && content.get(index + 1) instanceof COSName name && resources.isImageXObject(name)
                    && content.get(index + 2) instanceof Operator draw && OperatorName.DRAW_OBJECT.equals(draw.getName())) {
                int matrix = index - 6;
                float oldWidth = ((COSNumber) content.get(matrix)).floatValue();
                float oldHeight = ((COSNumber) content.get(matrix + 3)).floatValue();
                float x = ((COSNumber) content.get(matrix + 4)).floatValue();
                float y = ((COSNumber) content.get(matrix + 5)).floatValue();
                float fit = Math.max(oldWidth, oldHeight) / Math.max(portrait.getWidth(), portrait.getHeight());
                float width = portrait.getWidth() * fit;
                float height = portrait.getHeight() * fit;
                content.set(matrix, new COSFloat(width));
                content.set(matrix + 3, new COSFloat(height));
                content.set(matrix + 4, new COSFloat(x + (oldWidth - width) / 2));
                content.set(matrix + 5, new COSFloat(y + (oldHeight - height) / 2));
                resources.put(name, portrait);
                return;
            }
        }
        throw new IOException("No se encontró el retrato del carné.");
    }

    private static void qr(PDPageContentStream out, String code, float width, float height) throws IOException {
        com.google.zxing.common.BitMatrix matrix;
        try {
            matrix = new QRCodeWriter().encode(code, BarcodeFormat.QR_CODE, 1, 1);
        } catch (com.google.zxing.WriterException ex) {
            throw new IOException("No se pudo renderizar el QR.", ex);
        }
        float side = width * .435f;
        float unit = side / matrix.getWidth();
        float x = (width - side) / 2;
        float y = height * .144f;
        color(out, INK);
        for (int row = 0; row < matrix.getHeight(); row++) {
            for (int column = 0; column < matrix.getWidth(); column++) {
                if (matrix.get(column, row)) out.addRect(x + column * unit,
                        y + (matrix.getHeight() - 1 - row) * unit, unit + .006f, unit + .006f);
            }
        }
        out.fill();
    }

    private static void text(PDPageContentStream out, PDType1Font font, String input, float size, float left,
                             float baseline, float available, boolean centered, int color) throws IOException {
        if (input == null || input.isBlank()) return;
        String value = java.text.Normalizer.normalize(input, java.text.Normalizer.Form.NFC)
                .replaceAll("[^\\x20-\\x7e\\xa0-\\xff]", " ");
        float units = font.getStringWidth(value) / 1000;
        float actual = units == 0 ? size : Math.min(size, available / units);
        color(out, color);
        out.beginText();
        out.setFont(font, actual);
        out.newLineAtOffset(centered ? left + (available - units * actual) / 2 : left, baseline);
        out.showText(value);
        out.endText();
    }

    private static void shade(PDPageContentStream out, int rgb, float leftBottom, float y,
                              float leftTop, float top, float right) throws IOException {
        color(out, rgb);
        out.moveTo(leftBottom, y);
        out.lineTo(leftTop, top);
        out.lineTo(right, top);
        out.lineTo(right, y);
        out.closePath();
        out.fill();
    }

    private static void fill(PDPageContentStream out, int rgb, float x, float y, float w, float h) throws IOException {
        color(out, rgb);
        out.addRect(x, y, w, h);
        out.fill();
    }

    private static void color(PDPageContentStream out, int rgb) throws IOException {
        out.setNonStrokingColor(((rgb >> 16) & 255) / 255f, ((rgb >> 8) & 255) / 255f, (rgb & 255) / 255f);
    }
}
