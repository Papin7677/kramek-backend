package cz.kramek.payment.internal;

import java.util.Map;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;

/** Renders a QR code as SVG, which stays sharp on screen and on paper. */
final class QrSvg {
    private QrSvg() {}

    static String render(String text) {
        BitMatrix m;
        try {
            m = new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, Map.of(
                EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M,      // what the QR Platba spec recommends
                EncodeHintType.MARGIN, 4,
                EncodeHintType.CHARACTER_SET, "UTF-8"));
        } catch (WriterException e) {
            throw new IllegalStateException("Can't encode QR code", e);
        }
        var svg = new StringBuilder("<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 %d %d' shape-rendering='crispEdges'>"
            .formatted(m.getWidth(), m.getHeight()));
        svg.append("<rect width='100%' height='100%' fill='#fff'/><path fill='#000' d='");
        for (int y = 0; y < m.getHeight(); y++) {
            for (int x = 0; x < m.getWidth(); x++) {
                if (m.get(x, y)) svg.append("M").append(x).append(' ').append(y).append("h1v1h-1z");
            }
        }
        return svg.append("'/></svg>").toString();
    }
}
