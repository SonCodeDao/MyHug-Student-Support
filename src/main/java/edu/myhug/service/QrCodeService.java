package edu.myhug.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

import org.springframework.stereotype.Service;

import java.util.EnumMap;
import java.util.Map;

@Service
public class QrCodeService {
    private static final int SIZE = 320;

    public String renderSvg(String value) {
        try {
            BitMatrix matrix = encodeMatrix(value);
            StringBuilder path = new StringBuilder(matrix.getWidth() * matrix.getHeight());
            for (int y = 0; y < matrix.getHeight(); y++) {
                for (int x = 0; x < matrix.getWidth(); x++) {
                    if (matrix.get(x, y))
                        path.append('M').append(x).append(' ').append(y).append("h1v1h-1z");
                }
            }
            return "<svg xmlns=\"http://www.w3.org/2000/svg\" role=\"img\" aria-label=\"Mã QR liên"
                    + " kết vé\" viewBox=\"0 0 "
                    + matrix.getWidth()
                    + " "
                    + matrix.getHeight()
                    + "\" shape-rendering=\"crispEdges\"><rect width=\"100%\" height=\"100%\""
                    + " fill=\"#fff\"/><path d=\""
                    + path
                    + "\" fill=\"#102a43\"/></svg>";
        } catch (WriterException error) {
            throw new IllegalArgumentException("Không tạo được mã QR cho vé.", error);
        }
    }

    BitMatrix encodeMatrix(String value) throws WriterException {
        return new QRCodeWriter().encode(value, BarcodeFormat.QR_CODE, SIZE, SIZE, hints());
    }

    private Map<EncodeHintType, Object> hints() {
        Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
        hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
        hints.put(EncodeHintType.MARGIN, 4);
        return hints;
    }
}
