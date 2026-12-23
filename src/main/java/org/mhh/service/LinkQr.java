package org.mhh.service;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import javax.imageio.ImageIO;

public final class LinkQr {
    private LinkQr() {}

    private static BitMatrix matrix(String url, int size) throws WriterException {
        return new QRCodeWriter().encode(url, BarcodeFormat.QR_CODE, size, size);
    }

    public static byte[] png(String url) throws WriterException, IOException {
        var bits = matrix(url,320);
        var image = new BufferedImage(320,320,BufferedImage.TYPE_BYTE_BINARY);
        for (int y=0; y<320; y++)
            for (int x=0; x<320; x++) image.setRGB(x,y,bits.get(x,y) ? 0 : 0xffffff);
        var output = new ByteArrayOutputStream();
        ImageIO.write(image,"png",output);
        return output.toByteArray();
    }

    public static String svg(String url) throws WriterException {
        var bits = matrix(url,0);
        int width = bits.getWidth();
        var path = new StringBuilder();
        for (int y=0; y<width; y++)
            for (int x=0; x<width; x++)
                if (bits.get(x,y)) path.append('M').append(x).append(' ').append(y).append("h1v1h-1z");
        return "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 " + width + " " + width
                + "' shape-rendering='crispEdges'><rect width='100%' height='100%' fill='white'/><path d='" + path + "'/></svg>";
    }
}
