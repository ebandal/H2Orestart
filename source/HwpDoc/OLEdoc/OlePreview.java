/* Copyright (C) 2026 ebandal
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <http://www.gnu.org/licenses/>
 */
/* 본 제품은 한글과컴퓨터의 ᄒᆞᆫ글 문서 파일(.hwp) 공개 문서를 참고하여 개발하였습니다.
 * OLE 개체의 저장 구조는 Microsoft [MS-OLEDS] Object Linking and Embedding (OLE) Data Structures 를 참고하였습니다.
 * 작성자 : 반희수 ebandal@gmail.com
 * 작성일 : 2026.12
 */
package HwpDoc.OLEdoc;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * OLE 개체(한글 BinData 의 .ole)에서 화면에 그릴 미리보기 그림을 꺼낸다.
 *
 * 한글의 OLE BinData 는 앞 4바이트(길이) 뒤에 OLE 복합 파일이 온다. 복합 파일에서 다음 순서로 그림을 찾는다.
 *  1. CONTENTS: 정적 그림 개체(Picture (Metafile), Picture (Enhanced Metafile) 등)의 그림 자체
 *  2. \002OlePresNNN: 프레젠테이션 스트림 ([MS-OLEDS] 2.3.4 OLEPresentationStream).
 *     보기 방식(aspect)이 CONTENT(1) 인 것을 먼저 쓴다
 *  3. \001Ole10Native: OLE1 개체(그림판 등)의 원본 데이터 중 BMP
 */
public class OlePreview {
    private static final Logger log = Logger.getLogger(OlePreview.class.getName());

    private static final int CF_METAFILEPICT = 3;
    private static final int CF_DIB = 8;
    private static final int CF_ENHMETAFILE = 14;
    private static final int DVASPECT_CONTENT = 1;
    private static final int PLACEABLE_KEY = 0x9AC6CDD7;     // WMF 의 placeable 머리 (APM)

    /** 꺼낸 그림: data 와 형식(확장자 wmf, emf, bmp) */
    public static class Image {
        public final byte[] data;
        public final String format;

        Image(byte[] data, String format) {
            this.data = data;
            this.format = format;
        }
    }

    /**
     * @param oleBin  BinData 의 바이트 (앞 4바이트 길이가 있어도, 없어도 된다)
     * @param tmpDir  복합 파일을 읽기 위한 임시 파일 위치 (null 이면 시스템 임시 폴더)
     * @return 그림, 없으면 null
     */
    public static Image extract(byte[] oleBin, Path tmpDir) {
        if (oleBin == null || oleBin.length < 8) {
            return null;
        }
        int skip = isCompound(oleBin, 0) ? 0 : isCompound(oleBin, 4) ? 4 : -1;
        if (skip < 0) {
            return null;
        }
        // CompoundFile 은 파일로만 읽으므로 임시 파일에 쓴다
        File tmp = null;
        CompoundFile cf = null;
        try {
            tmp = (tmpDir == null ? Files.createTempFile("H2O_OLE_", ".ole") : Files.createTempFile(tmpDir, "H2O_OLE_", ".ole")).toFile();
            Files.write(tmp.toPath(), Arrays.copyOfRange(oleBin, skip, oleBin.length));
            cf = new CompoundFile(tmp);
            cf.open();
            return extract(cf);
        } catch (Exception e) {
            log.log(Level.WARNING, "OLE preview: " + e.toString(), e);
            return null;
        } finally {
            if (cf != null) {
                try { cf.close(); } catch (IOException e) { }
            }
            if (tmp != null && !tmp.delete()) {
                tmp.deleteOnExit();
            }
        }
    }

    static Image extract(CompoundFile cf) {
        DirectoryEntry contents = null, native10 = null;
        List<DirectoryEntry> pres = new ArrayList<DirectoryEntry>();
        for (DirectoryEntry e : cf.getChildEntries("Root Entry")) {
            String name = rtrim(e.getDirectoryEntryName());   // trim() 은 앞의 \u0001, \u0002 까지 지운다
            if (name.equalsIgnoreCase("CONTENTS")) {
                contents = e;
            } else if (name.startsWith("\u0002OlePres")) {
                pres.add(e);
            } else if (name.equals("\u0001Ole10Native")) {
                native10 = e;
            }
        }

        // 1. 정적 그림 개체의 그림
        if (contents != null) {
            Image img = picture(cf.read(contents));
            if (img != null) return img;
        }
        // 2. 프레젠테이션 스트림: CONTENT 보기를 먼저, 없으면 다른 보기
        Image other = null;
        for (DirectoryEntry e : pres) {
            byte[] b = cf.read(e);
            int aspect = presentationAspect(b);
            Image img = presentation(b);
            if (img == null) continue;
            if (aspect == DVASPECT_CONTENT) return img;
            if (other == null) other = img;
        }
        if (other != null) return other;
        // 3. OLE1 원본 데이터 (앞 4바이트 길이) 가 BMP 이면
        if (native10 != null) {
            byte[] b = cf.read(native10);
            if (b.length > 6 && b[4] == 'B' && b[5] == 'M') {
                return new Image(Arrays.copyOfRange(b, 4, b.length), "bmp");
            }
        }
        return null;
    }

    /** 그림 데이터의 형식을 머리로 알아본다: placeable WMF, EMF (앞 4바이트 길이가 붙은 경우 포함), BMP */
    static Image picture(byte[] b) {
        if (b == null || b.length < 48) return null;
        ByteBuffer bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
        if (bb.getInt(0) == PLACEABLE_KEY) {
            return new Image(b, "wmf");
        }
        if (isEmfHeader(bb, 0)) {
            return new Image(b, "emf");
        }
        // 정적 EMF 개체의 CONTENTS: [머리 크기 4바이트][EMR_HEADER 사본][EMF]. 사본까지 넘기면 LibreOffice 가 그리지 못한다
        int headerSize = bb.getInt(0);
        if (isEmfHeader(bb, 4)) {
            int skip = (headerSize > 0 && isEmfHeader(bb, 4 + headerSize)) ? 4 + headerSize : 4;
            return new Image(Arrays.copyOfRange(b, skip, b.length), "emf");
        }
        if (b[0] == 'B' && b[1] == 'M') {
            return new Image(b, "bmp");
        }
        return null;
    }

    /** [MS-OLEDS] 2.3.4 OLEPresentationStream 의 Aspect. 읽을 수 없으면 0 */
    static int presentationAspect(byte[] b) {
        int off = presentationHeader(b);
        return off < 0 ? 0 : ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).getInt(off);
    }

    /** Aspect 필드 위치: ClipboardFormat(8) + TargetDeviceSize(4, 자신 포함) + TargetDevice */
    private static int presentationHeader(byte[] b) {
        if (b == null || b.length < 40) return -1;
        ByteBuffer bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
        if (bb.getInt(0) != -1) return -1;          // 표준 클립보드 형식(0xFFFFFFFF + 번호)만 다룬다
        int tds = bb.getInt(8);
        if (tds < 4 || 8 + tds + 28 > b.length) return -1;
        return 8 + tds;
    }

    /**
     * 프레젠테이션 스트림의 그림. 구조: Aspect, Lindex, Advf, Reserved1, Width, Height, Size, Data
     *  - CF_METAFILEPICT: Data 는 WMF (placeable 머리 없음)
     *  - CF_DIB: Data 는 BITMAPINFO + 픽셀. BMP 파일 머리를 붙인다
     *  - CF_ENHMETAFILE: Data 는 EMF
     */
    static Image presentation(byte[] b) {
        int off = presentationHeader(b);
        if (off < 0) return null;
        ByteBuffer bb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN);
        int format = bb.getInt(4);
        int size = bb.getInt(off + 24);
        int dataOff = off + 28;
        if (size <= 0 || dataOff + size > b.length) return null;
        byte[] data = Arrays.copyOfRange(b, dataOff, dataOff + size);
        switch (format) {
        case CF_METAFILEPICT:
            return new Image(data, "wmf");
        case CF_ENHMETAFILE:
            return new Image(data, "emf");
        case CF_DIB:
            byte[] bmp = dibToBmp(data);
            return bmp == null ? null : new Image(bmp, "bmp");
        default:
            return null;
        }
    }

    /** DIB (BITMAPINFOHEADER 로 시작) 앞에 BITMAPFILEHEADER(14바이트)를 붙여 BMP 파일로 만든다 */
    static byte[] dibToBmp(byte[] dib) {
        if (dib.length < 40) return null;
        ByteBuffer d = ByteBuffer.wrap(dib).order(ByteOrder.LITTLE_ENDIAN);
        int headerSize = d.getInt(0);
        if (headerSize < 12 || headerSize > dib.length) return null;
        int palette = 0;
        if (headerSize >= 40) {
            int bitCount = d.getShort(14) & 0xFFFF;
            int compression = d.getInt(16);
            int clrUsed = d.getInt(32);
            if (headerSize == 40 && (compression == 3 || compression == 6)) palette += (compression == 3 ? 12 : 16);  // BI_BITFIELDS 마스크
            int colors = clrUsed != 0 ? clrUsed : (bitCount <= 8 ? (1 << bitCount) : 0);
            palette += colors * 4;
        } else {
            int bitCount = d.getShort(10) & 0xFFFF;                 // BITMAPCOREHEADER
            palette = bitCount <= 8 ? (1 << bitCount) * 3 : 0;
        }
        ByteBuffer out = ByteBuffer.allocate(14 + dib.length).order(ByteOrder.LITTLE_ENDIAN);
        out.put((byte) 'B').put((byte) 'M').putInt(14 + dib.length).putInt(0).putInt(14 + headerSize + palette);
        out.put(dib);
        return out.array();
    }

    /** EMR_HEADER: 종류 1, 크기, ... , 40바이트 위치에 " EMF" */
    private static boolean isEmfHeader(ByteBuffer bb, int off) {
        return off >= 0 && bb.limit() > off + 44 && bb.getInt(off) == 1 && bb.getInt(off + 40) == 0x464D4520;
    }

    /** 이름 뒤의 공백과 NUL 만 지운다 */
    private static String rtrim(String s) {
        int end = s.length();
        while (end > 0 && (s.charAt(end - 1) == ' ' || s.charAt(end - 1) == '\u0000')) end--;
        return s.substring(0, end);
    }

    private static boolean isCompound(byte[] b, int off) {
        return b.length >= off + 8 && (b[off] & 0xFF) == 0xD0 && (b[off + 1] & 0xFF) == 0xCF
                && (b[off + 2] & 0xFF) == 0x11 && (b[off + 3] & 0xFF) == 0xE0;
    }
}
