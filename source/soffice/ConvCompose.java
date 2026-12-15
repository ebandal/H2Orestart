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
 * 개방형 워드프로세서 마크업 언어(OWPML) 문서 구조 KS X 6101:2018 문서를 참고하였습니다.
 * 작성자 : 반희수 ebandal@gmail.com
 * 작성일 : 2026.12
 */
package soffice;

import java.util.logging.Level;
import java.util.logging.Logger;

import com.sun.star.beans.XPropertySet;
import com.sun.star.table.BorderLine2;
import com.sun.star.table.BorderLineStyle;
import com.sun.star.text.XText;
import com.sun.star.text.XTextCursor;
import com.sun.star.uno.UnoRuntime;

import HwpDoc.paragraph.Ctrl_Compose;

/**
 * 글자 겹침. LibreOffice 는 글자를 겹치거나 원/사각형으로 두르지 못하므로, 원 숫자처럼 Unicode 에 있으면 그 글자로,
 * 없으면 글자에 테두리를 둘러 보인다. 원래 값은 글자 사용자 정의 속성으로 남겨 HWPX 로 저장할 때 글자 겹침으로 쓴다
 */
public class ConvCompose {
    private static final Logger log = Logger.getLogger(ConvCompose.class.getName());

    /** 글자 사용자 정의 속성 이름. 값: 일련번호|circleType|charSz|composeType|composeText */
    public static final String COMPOSE_ATTR = "h2o-compose";
    private static int serial = 0;

    enum Deco { NONE, CIRCLE, REV_CIRCLE, RECT, REV_RECT }

    /** 보일 글자와 테두리 여부 */
    static class Display {
        final String text;
        final boolean border;
        Display(String text, boolean border) {
            this.text = text;
            this.border = border;
        }
    }

    static Display display(Ctrl_Compose c) {
        Deco deco = decoOf(c.circleType);
        StringBuilder body = new StringBuilder();
        Deco puaDeco = Deco.NONE;
        String s = c.composeText == null ? "" : c.composeText;
        int[] cps = s.codePoints().toArray();
        for (int i = 0; i < cps.length; i++) {
            int cp = cps[i];
            if (cp == 0x3000) continue;                     // HWP: 겹치기 방식 자리 (전각 빈칸)
            if (i == 0 && deco == Deco.NONE && !"CHAR".equals(c.circleType) && isShapeSymbol(cp)) continue;
            if (i == 0 && deco != Deco.NONE && isShapeSymbol(cp)) continue;
            Object[] pua = decodePua(cp);
            if (pua != null) {
                body.append((String) pua[0]);
                if (puaDeco == Deco.NONE) puaDeco = (Deco) pua[1];
                continue;
            }
            body.appendCodePoint(cp);
        }
        if (deco == Deco.NONE) deco = puaDeco;
        String b = body.toString();

        if (deco == Deco.NONE && "OVERLAP".equals(c.composeType) && b.codePointCount(0, b.length()) == 2) {
            // 겹친 두 글자: 네모/원 + 다른 글자
            int[] two = b.codePoints().toArray();
            for (int k = 0; k < 2; k++) {
                int shape = two[k], other = two[1 - k];
                if (shape == 0x25A1 || shape == 0x25A0) {
                    if (isCheck(other)) return new Display("☑", false);
                    if (isCross(other)) return new Display("☒", false);
                    deco = Deco.RECT;
                    b = new String(Character.toChars(other));
                    break;
                }
                if (shape == 0x25CB || shape == 0x25EF) {
                    deco = Deco.CIRCLE;
                    b = new String(Character.toChars(other));
                    break;
                }
            }
        }

        if (b.codePointCount(0, b.length()) == 1 && isEnclosed(b.codePointAt(0))) {
            // 이미 원/네모 두른 글자 (HWP 는 ① 등을 그대로 둔다)
            return new Display(b, false);
        }
        switch (deco) {
        case CIRCLE: {
            String u = circled(b);
            return u != null ? new Display(u, false) : new Display(b, true);
        }
        case REV_CIRCLE: {
            String u = negativeCircled(b);
            return u != null ? new Display(u, false) : new Display(b, true);
        }
        case RECT:
        case REV_RECT:
            return new Display(b, true);
        default:
            return new Display(b, false);
        }
    }

    private static Deco decoOf(String circleType) {
        if (circleType == null) return Deco.NONE;
        switch (circleType) {
        case "SHAPE_CIRCLE":                return Deco.CIRCLE;
        case "SHAPE_REVERSAL_CIRCLE":       return Deco.REV_CIRCLE;
        case "SHAPE_RECTANGLE":
        case "SHAPE_ROUNDED_RECTANGLE":     return Deco.RECT;
        case "SHAPE_REVERSAL_RECTANGLE":    return Deco.REV_RECT;
        default:                            return Deco.NONE;
        }
    }

    /** HWP 가 테두리 모양을 글자로 앞에 두는 기호 (원, 네모, 세모, 마름모, 전구 등) */
    private static boolean isShapeSymbol(int cp) {
        return (cp >= 0x25A0 && cp <= 0x25FF) || cp == 0x263C || (cp >= 0x2672 && cp <= 0x267D);
    }

    /** 원/괄호/네모 두른 글자 (Enclosed Alphanumerics, Dingbats 원 숫자, Enclosed CJK) */
    private static boolean isEnclosed(int cp) {
        return (cp >= 0x2460 && cp <= 0x24FF) || (cp >= 0x2776 && cp <= 0x2793) || (cp >= 0x3200 && cp <= 0x32FF)
                || cp == 0x2611 || cp == 0x2612;
    }

    private static boolean isCheck(int cp) {
        return cp == 0x2713 || cp == 0x2714 || cp == 0x221A || cp == 0x2228 || cp == 'V' || cp == 'v';
    }

    private static boolean isCross(int cp) {
        return cp == 0x00D7 || cp == 0x2715 || cp == 0x2716 || cp == 0x2573 || cp == 'X' || cp == 'x';
    }

    /**
     * 한글 사용자 영역(평면 15)의 글자 겹침용 글자 → (숫자, 테두리). 한글 2018 의 함초롬바탕으로 그려 확인한 범위만.
     * 두 자리 수는 앞 자리(1~9)와 뒷 자리(0~9) 글자를 따로 쓴다 (예: 원 12 = F0289 F0294, 네모 12 = F02BA F02C5).
     * 모르면 null
     */
    static Object[] decodePua(int cp) {
        if (cp >= 0xF0288 && cp <= 0xF0291) return new Object[] { String.valueOf(cp - 0xF0288), Deco.CIRCLE };
        if (cp >= 0xF0292 && cp <= 0xF029B) return new Object[] { String.valueOf(cp - 0xF0292), Deco.CIRCLE };
        if (cp >= 0xF029C && cp <= 0xF02A5) return new Object[] { String.valueOf(cp - 0xF029C), Deco.REV_CIRCLE };
        if (cp >= 0xF02A6 && cp <= 0xF02AF) return new Object[] { String.valueOf(cp - 0xF02A6), Deco.REV_CIRCLE };
        if (cp >= 0xF02B0 && cp <= 0xF02B9) return new Object[] { String.valueOf(cp - 0xF02B0), Deco.RECT };
        if (cp >= 0xF02BA && cp <= 0xF02C2) return new Object[] { String.valueOf(cp - 0xF02BA + 1), Deco.RECT };
        if (cp >= 0xF02C3 && cp <= 0xF02CC) return new Object[] { String.valueOf(cp - 0xF02C3), Deco.RECT };
        if (cp >= 0xF02CD && cp <= 0xF02D6) return new Object[] { String.valueOf(cp - 0xF02CD), Deco.REV_RECT };
        if (cp >= 0xF02D7 && cp <= 0xF02DF) return new Object[] { String.valueOf(cp - 0xF02D7 + 1), Deco.REV_RECT };
        if (cp >= 0xF02E0 && cp <= 0xF02E9) return new Object[] { String.valueOf(cp - 0xF02E0), Deco.REV_RECT };
        if (cp >= 0xF0281 && cp <= 0xF0287) return new Object[] { String.valueOf("日月火水木金土".charAt(cp - 0xF0281)), Deco.REV_RECT };
        return null;
    }

    /** ⓪①…⑳, ⓐ…ⓩ, Ⓐ…Ⓩ. 없으면 null */
    static String circled(String b) {
        if (b.matches("\\d{1,2}")) {
            int n = Integer.parseInt(b);
            if (n == 0) return "⓪";
            if (n <= 20) return new String(Character.toChars(0x2460 + n - 1));
            return null;
        }
        if (b.length() == 1) {
            char ch = b.charAt(0);
            if (ch >= 'a' && ch <= 'z') return String.valueOf((char) (0x24D0 + ch - 'a'));
            if (ch >= 'A' && ch <= 'Z') return String.valueOf((char) (0x24B6 + ch - 'A'));
        }
        return null;
    }

    /** ⓿❶…❿⓫…⓴. 없으면 null */
    static String negativeCircled(String b) {
        if (!b.matches("\\d{1,2}")) return null;
        int n = Integer.parseInt(b);
        if (n == 0) return "⓿";
        if (n <= 10) return new String(Character.toChars(0x2776 + n - 1));
        if (n <= 20) return new String(Character.toChars(0x24EB + n - 11));
        return null;
    }

    /**
     * 방금 넣은 글자(커서 앞 len 글자)에 테두리와 원래 값을 붙인다. 커서(뒤에 넣을 글자)에는 남기지 않는다
     */
    static void decorate(WriterContext wContext, Ctrl_Compose c, int len, boolean border) {
        try {
            XText text = wContext.mTextCursor.getText();
            XTextCursor range = text.createTextCursorByRange(wContext.mTextCursor.getEnd());
            range.goLeft((short) len, true);
            XPropertySet rp = UnoRuntime.queryInterface(XPropertySet.class, range);
            if (border) {
                BorderLine2 line = new BorderLine2();
                line.Color = 0x000000;
                line.LineStyle = BorderLineStyle.SOLID;
                line.LineWidth = 18;    // 0.5pt
                line.OuterLineWidth = 18;
                rp.setPropertyValue("CharTopBorder", line);
                rp.setPropertyValue("CharBottomBorder", line);
                rp.setPropertyValue("CharLeftBorder", line);
                rp.setPropertyValue("CharRightBorder", line);
                rp.setPropertyValue("CharBorderDistance", 0);
            }
            com.sun.star.container.XNameContainer attrs = UnoRuntime.queryInterface(com.sun.star.container.XNameContainer.class,
                    rp.getPropertyValue("TextUserDefinedAttributes"));
            if (attrs != null) {
                com.sun.star.xml.AttributeData d = new com.sun.star.xml.AttributeData();
                d.Type = "CDATA";
                // 일련번호: 이웃한 같은 글자 겹침이 한 글자 덩어리로 합쳐지지 않게
                d.Value = (++serial) + "|" + c.circleType + "|" + c.charSz + "|" + c.composeType + "|" + c.composeText;
                if (attrs.hasByName(COMPOSE_ATTR)) attrs.replaceByName(COMPOSE_ATTR, d);
                else attrs.insertByName(COMPOSE_ATTR, d);
                rp.setPropertyValue("TextUserDefinedAttributes", attrs);
            }
            // 뒤에 넣는 글자에 이어지지 않게 커서 위치의 속성을 지운다
            XPropertySet cp = UnoRuntime.queryInterface(XPropertySet.class, wContext.mTextCursor);
            if (border) {
                BorderLine2 none = new BorderLine2();
                cp.setPropertyValue("CharTopBorder", none);
                cp.setPropertyValue("CharBottomBorder", none);
                cp.setPropertyValue("CharLeftBorder", none);
                cp.setPropertyValue("CharRightBorder", none);
            }
            com.sun.star.container.XNameContainer ca = UnoRuntime.queryInterface(com.sun.star.container.XNameContainer.class,
                    cp.getPropertyValue("TextUserDefinedAttributes"));
            if (ca != null && ca.hasByName(COMPOSE_ATTR)) {
                ca.removeByName(COMPOSE_ATTR);
                cp.setPropertyValue("TextUserDefinedAttributes", ca);
            }
        } catch (Exception e) {
            log.log(Level.WARNING, e.toString(), e);
        }
    }
}
