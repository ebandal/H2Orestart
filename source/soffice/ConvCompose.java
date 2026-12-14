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
 * 글자 겹침의 테두리(원 · 네모 · 세모 · 마름모 · 둥근 네모, 반전 포함)와 겹친 글자.
 * 테두리는 글자 자리에 놓는 도형(글자처럼 취급)으로 그리고 글은 도형 안의 글자로 둔다(찾기 · 글자 층에 남는다).
 * 겹친 글자는 글자마다 문단을 나누고 줄 높이를 아주 작게 해 한 자리에 포갠다(글자 간격으로는 겹쳐지지 않는다).
 * 원 테두리의 숫자 · 글자 하나는 원문자(Ctrl_TextOverlay.displayText)로 그리고 여기를 거치지 않는다.
 */
package soffice;

import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.sun.star.awt.Size;
import com.sun.star.beans.PropertyValue;
import com.sun.star.beans.XPropertySet;
import com.sun.star.drawing.FillStyle;
import com.sun.star.drawing.LineStyle;
import com.sun.star.drawing.TextHorizontalAdjust;
import com.sun.star.drawing.TextVerticalAdjust;
import com.sun.star.drawing.XShape;
import com.sun.star.style.ParagraphAdjust;
import com.sun.star.text.TextContentAnchorType;
import com.sun.star.text.VertOrientation;
import com.sun.star.text.XText;
import com.sun.star.text.XTextContent;
import com.sun.star.text.XTextCursor;
import com.sun.star.uno.UnoRuntime;

import HwpDoc.HwpElement.HwpRecord_CharShape;
import HwpDoc.paragraph.Ctrl_TextOverlay;

public class ConvCompose {
    private static final Logger log = Logger.getLogger(ConvCompose.class.getName());

    /** 테두리 이름 → LibreOffice 도형 종류와 안쪽 글자 비율. 모양을 알 수 없는 테두리(빛 · 원형 삼각형)는 글자만 그린다 */
    private static String[] frame(String circleType) {
        switch (circleType == null ? "" : circleType.replace("REVERSAL_", "")) {
        case "SHAPE_CIRCLE":            return new String[] { "ellipse", "0.62" };
        case "SHAPE_RECTANGLE":         return new String[] { "rectangle", "0.72" };
        case "SHAPE_ROUNDED_RECTANGLE": return new String[] { "round-rectangle", "0.72" };
        case "SHAPE_TRIANGLE":
        case "SHAPE_TIRANGLE":          return new String[] { "isosceles-triangle", "0.45" };
        case "SHAPE_RHOMBUS":           return new String[] { "diamond", "0.5" };
        default:                        return null;
        }
    }

    /** 도형으로 그려야 하는가 — 테두리가 있거나(원문자로 바꾼 것 제외) 두 글자 이상을 겹친다 */
    public static boolean needsShape(Ctrl_TextOverlay o) {
        if (!Ctrl_TextOverlay.COMPOSE.equals(o.ctrlId)) return false;
        String text = o.mainText == null ? "" : o.mainText.trim();
        if (text.isEmpty() || !text.equals(o.displayText().trim())) return false;
        return frame(o.circleType) != null || (o.overlap && text.codePointCount(0, text.length()) > 1);
    }

    /** 글자 자리에 도형을 넣는다. 실패하면 false — 부르는 쪽이 글자만 그린다 */
    public static boolean insert(WriterContext ctx, Ctrl_TextOverlay o, int charShapeId, int step) {
        XTextContent content = null;
        try {
            HwpRecord_CharShape cs = ctx.getCharShape((short) charShapeId);
            if (cs == null || cs.height <= 0) return false;
            String text = o.mainText.trim();
            String[] f = frame(o.circleType);
            boolean reversal = o.circleType.contains("REVERSAL");
            int em = Transform.translateHwp2Office(cs.height);      // 1/100 mm
            String fontName = cs.fontName != null && cs.fontName.length > 0 ? cs.fontName[0] : null;
            int n = text.codePointCount(0, text.length());
            double[] adv = new double[n];
            double sum = 0, max = 0;
            for (int i = 0, k = 0; i < text.length(); k++) {
                int cp = text.codePointAt(i);
                adv[k] = advance(fontName, cp) * em;
                sum += adv[k];
                max = Math.max(max, adv[k]);
                i += Character.charCount(cp);
            }
            double run = o.overlap ? max : sum;
            double scale = 1.0;
            int width = (int) Math.ceil(run);
            if (f != null) {
                scale = Double.parseDouble(f[1]) * Math.min(1.0, em / Math.max(1.0, run));
                width = em;
            }

            Object obj = ctx.mMSF.createInstance("com.sun.star.drawing.CustomShape");
            XShape shape = UnoRuntime.queryInterface(XShape.class, obj);
            shape.setSize(new Size(Math.max(1, width), em));
            XPropertySet props = UnoRuntime.queryInterface(XPropertySet.class, obj);
            props.setPropertyValue("AnchorType", TextContentAnchorType.AS_CHARACTER);
            props.setPropertyValue("VertOrient", VertOrientation.CHAR_CENTER);
            content = UnoRuntime.queryInterface(XTextContent.class, obj);
            ctx.mText.insertTextContent(ctx.mTextCursor, content, false);

            PropertyValue type = new PropertyValue();
            type.Name = "Type";
            type.Value = f == null ? "rectangle" : f[0];
            props.setPropertyValue("CustomShapeGeometry", new PropertyValue[] { type });
            if (f == null) {
                props.setPropertyValue("LineStyle", LineStyle.NONE);
                props.setPropertyValue("FillStyle", FillStyle.NONE);
            } else {
                props.setPropertyValue("LineStyle", LineStyle.SOLID);
                props.setPropertyValue("LineColor", Integer.valueOf(cs.textColor & 0xFFFFFF));
                props.setPropertyValue("LineWidth", Integer.valueOf(Math.max(1, em / 20)));
                props.setPropertyValue("FillStyle", reversal ? FillStyle.SOLID : FillStyle.NONE);
                if (reversal) props.setPropertyValue("FillColor", Integer.valueOf(cs.textColor & 0xFFFFFF));
            }
            props.setPropertyValue("TextAutoGrowHeight", Boolean.FALSE);
            props.setPropertyValue("TextAutoGrowWidth", Boolean.FALSE);
            props.setPropertyValue("TextWordWrap", Boolean.FALSE);
            props.setPropertyValue("TextHorizontalAdjust", TextHorizontalAdjust.CENTER);
            props.setPropertyValue("TextVerticalAdjust", TextVerticalAdjust.CENTER);
            for (String d : new String[] { "TextLeftDistance", "TextRightDistance", "TextUpperDistance", "TextLowerDistance" }) {
                props.setPropertyValue(d, Integer.valueOf(0));
            }
            if (o.overlap && n > 1) {
                // 포갠 줄은 높이가 없어 글자가 기준선 위에 선다 — 기준선을 글자 아래쪽 자리(글자 크기의 0.15)에 둔다
                props.setPropertyValue("TextVerticalAdjust", TextVerticalAdjust.BOTTOM);
                props.setPropertyValue("TextLowerDistance", Integer.valueOf((int) Math.round(em * 0.15)));
            }

            XText shapeText = UnoRuntime.queryInterface(XText.class, obj);
            if (o.overlap && n > 1) {
                // 글자마다 문단을 나누고 줄 높이를 고정해 한 자리에 포갠다(도형 안의 글은 글자 간격으로는 겹쳐지지 않는다)
                StringBuilder sb = new StringBuilder();
                text.codePoints().forEach(cp -> { if (sb.length() > 0) sb.append('\n'); sb.appendCodePoint(cp); });
                shapeText.setString(sb.toString());
            } else {
                shapeText.setString(text);
            }
            XTextCursor all = shapeText.createTextCursor();
            all.gotoStart(false);
            all.gotoEnd(true);
            XPropertySet tp = UnoRuntime.queryInterface(XPropertySet.class, all);
            try {
                ConvPara.setCharacterProperties(tp, cs, WriterContext.getBorderFill(cs.borderFillIDRef), step);
            } catch (Exception e) {
                log.log(Level.FINE, e.toString(), e);
            }
            Float size = Float.valueOf((float) (cs.height / 100.0 * scale));
            tp.setPropertyValue("CharHeight", size);         // 라틴
            tp.setPropertyValue("CharHeightAsian", size);    // 한글 · 한자
            tp.setPropertyValue("CharHeightComplex", size);
            tp.setPropertyValue("ParaAdjust", ParagraphAdjust.CENTER);
            if (reversal) tp.setPropertyValue("CharColor", Integer.valueOf(0xFFFFFF));
            if (o.overlap && n > 1) {
                // 비율 1% — 고정 높이는 글자를 그리지 않았다
                com.sun.star.style.LineSpacing ls = new com.sun.star.style.LineSpacing();
                ls.Mode = com.sun.star.style.LineSpacingMode.PROP;
                ls.Height = 1;
                tp.setPropertyValue("ParaLineSpacing", ls);
                // 글자마다 가운데에 두되 시작 자리는 앞 글자보다 오른쪽으로(같거나 왼쪽이면 PDF 글 추출이 한 줄의 글자를
                // 시작 자리 순으로 놓아 글자 층의 순서가 뒤집힌다 — "AO"가 "OA"로). 어긋남은 글자 폭 차이의 반 이내
                tp.setPropertyValue("ParaAdjust", ParagraphAdjust.LEFT);
                com.sun.star.container.XEnumeration paras = UnoRuntime.queryInterface(com.sun.star.container.XEnumerationAccess.class,
                        shapeText).createEnumeration();
                int prev = -1;
                for (int k = 0; k < n && paras.hasMoreElements(); k++) {
                    int left = Math.max(prev + 2, (int) Math.round((width - adv[k]) / 2));
                    UnoRuntime.queryInterface(XPropertySet.class, paras.nextElement()).setPropertyValue("ParaLeftMargin", Integer.valueOf(left));
                    prev = left;
                }
            }
            return true;
        } catch (Exception e) {
            log.log(Level.SEVERE, e.toString(), e);
            // 넣다 만 도형은 지운다 — 부르는 쪽이 글만 그린다(도형과 글이 함께 남으면 글이 두 번 보인다)
            if (content != null) {
                try {
                    ctx.mText.removeTextContent(content);
                } catch (Exception ignore) {
                }
            }
            return false;
        }
    }

    /** 글자 폭(글자 크기에 대한 비율). 글꼴을 재지 못하면 한중일 글자 1, 그 밖 0.6 */
    private static double advance(String fontName, int cp) {
        try {
            if (fontName != null && !fontName.isEmpty()) {
                Font font = new Font(fontName, Font.PLAIN, 1000);
                if (font.canDisplay(cp)) {
                    return font.createGlyphVector(new FontRenderContext(null, true, true), new String(Character.toChars(cp)))
                               .getGlyphMetrics(0).getAdvanceX() / 1000.0;
                }
            }
        } catch (Throwable t) {
            log.log(Level.FINE, t.toString(), t);
        }
        return Character.UnicodeScript.of(cp) == Character.UnicodeScript.HANGUL
                || Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN ? 1.0 : 0.6;
    }
}
