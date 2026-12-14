/* Copyright (C) 2023 ebandal
 * 
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>
 */
/*
 * 그림의 밝기 · 명암 · 효과(회색조 · 흑백)를 그림 화소에 적용한다.
 * 그림 개체는 LibreOffice 그림 속성(AdjustLuminance · AdjustContrast · GraphicColorMode)으로 바꾸지만, 표 칸 · 도형의 그림 채우기는
 * 그런 속성이 없어 그림을 고쳐 넣는다. 계산은 LibreOffice의 밝기 · 명암 조정(BitmapEx::Adjust)과 같게 해 두 경우의 결과를 맞춘다.
 */
package soffice;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.imageio.ImageIO;

public class ImageAdjust {
    private static final Logger log = Logger.getLogger(ImageAdjust.class.getName());

    public static final short COLOR_MODE_STANDARD = 0, COLOR_MODE_GREYS = 1, COLOR_MODE_MONO = 2;

    /** 한글의 그림 효과(0 그대로, 1 회색조, 2 흑백) → LibreOffice GraphicColorMode */
    public static short colorMode(int effect) {
        return effect == 1 ? COLOR_MODE_GREYS : effect == 2 ? COLOR_MODE_MONO : COLOR_MODE_STANDARD;
    }

    /**
     * 효과를 적용한 PNG. 바꿀 것이 없거나 화소 그림이 아니면(WMF · EMF · SVG 등) null — 부르는 쪽이 원래 그림을 쓴다.
     * bright · contrast는 -100 ~ 100(%), effect는 한글의 그림 효과 번호.
     */
    public static byte[] apply(byte[] data, int bright, int contrast, int effect) {
        short mode = colorMode(effect);
        if (data == null || (bright == 0 && contrast == 0 && mode == COLOR_MODE_STANDARD)) return null;
        try {
            BufferedImage src = ImageIO.read(new ByteArrayInputStream(data));
            if (src == null) return null;
            int w = src.getWidth(), h = src.getHeight();
            BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            int[] lut = lut(bright, contrast);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int p = src.getRGB(x, y);
                    int a = p >>> 24, r = lut[p >> 16 & 0xFF], g = lut[p >> 8 & 0xFF], b = lut[p & 0xFF];
                    if (mode != COLOR_MODE_STANDARD) {
                        int l = (r * 77 + g * 151 + b * 28) >> 8;   // 휘도(0.299 · 0.587 · 0.114)
                        if (mode == COLOR_MODE_MONO) l = l < 128 ? 0 : 255;
                        r = g = b = l;
                    }
                    out.setRGB(x, y, a << 24 | r << 16 | g << 8 | b);
                }
            }
            ByteArrayOutputStream png = new ByteArrayOutputStream();
            if (!ImageIO.write(out, "png", png)) return null;
            return png.toByteArray();
        } catch (Exception | OutOfMemoryError e) {
            log.log(Level.WARNING, e.toString(), e);
            return null;
        }
    }

    /** LibreOffice BitmapEx::Adjust의 밝기 · 명암 표(감마 · 색 채널 조정은 쓰지 않는다) */
    static int[] lut(int bright, int contrast) {
        double m = contrast >= 0 ? 128.0 / (128.0 - 1.27 * Math.min(100, contrast))
                                 : (128.0 + 1.27 * Math.max(-100, contrast)) / 128.0;
        double off = Math.max(-100, Math.min(100, bright)) * 2.55 + 128.0 - m * 128.0;
        int[] t = new int[256];
        for (int i = 0; i < 256; i++) t[i] = (int) Math.max(0, Math.min(255, Math.round(i * m + off)));
        return t;
    }
}
