package edu.timeless.service;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;

class QrCodeServiceTest {
    private final QrCodeService qrCodes = new QrCodeService();

    @Test
    void rendersAStandaloneScannableSvgFromTheTicketUrl() {
        String url = "http://localhost:8080/queue/ticket/42?access=" + "a".repeat(64);
        String svg = qrCodes.renderSvg(url);

        assertTrue(svg.startsWith("<svg xmlns=\"http://www.w3.org/2000/svg\""));
        assertTrue(svg.contains("shape-rendering=\"crispEdges\""));
        assertTrue(svg.contains("<path d=\"M"));
        assertTrue(svg.endsWith("</svg>"));
    }

    @Test
    void encodedQrCanBeDecodedBackToTheTicketUrl() throws Exception {
        String url = "http://localhost:8080/queue/ticket/42?access=" + "b".repeat(64);
        var matrix = qrCodes.encodeMatrix(url);
        int[] pixels = new int[matrix.getWidth() * matrix.getHeight()];
        for (int y = 0; y < matrix.getHeight(); y++) {
            for (int x = 0; x < matrix.getWidth(); x++) {
                pixels[y * matrix.getWidth() + x] = matrix.get(x, y) ? 0xff000000 : 0xffffffff;
            }
        }
        var source = new RGBLuminanceSource(matrix.getWidth(), matrix.getHeight(), pixels);
        var decoded = new QRCodeReader().decode(new BinaryBitmap(new HybridBinarizer(source)));

        assertEquals(url, decoded.getText());
    }
}
