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
import com.sun.star.text.XText;
import com.sun.star.text.XTextCursor;
import com.sun.star.uno.UnoRuntime;

import HwpDoc.paragraph.Ctrl_Dutmal;

/**
 * 덧말 → LibreOffice 윗주(Ruby). 본말을 넣은 뒤 그 범위에 윗주를 단다. 크기 비율/옵션/스타일 등 윗주에 없는 값은
 * 글자 사용자 정의 속성으로 남겨 HWPX 로 저장할 때 원래 값으로 쓴다
 */
public class ConvDutmal {
    private static final Logger log = Logger.getLogger(ConvDutmal.class.getName());

    /** 글자 사용자 정의 속성 이름. 값: 일련번호|posType|szRatio|option|styleIDRef|align */
    public static final String DUTMAL_ATTR = "h2o-dutmal";
    private static int serial = 0;

    /** com.sun.star.text.RubyAdjust 값 */
    static short rubyAdjust(String align) {
        if (align == null) return 1;
        switch (align) {
        case "LEFT":                return 0;
        case "RIGHT":               return 2;
        case "JUSTIFY":
        case "DISTRIBUTE":          return 3;   // BLOCK
        case "DISTRIBUTE_SPACE":    return 4;   // INDENT_BLOCK
        default:                    return 1;   // CENTER
        }
    }

    /** 윗주 정렬 → HWPX align (원래 값이 없을 때) */
    public static String alignOf(short adjust) {
        switch (adjust) {
        case 0:  return "LEFT";
        case 2:  return "RIGHT";
        case 3:  return "DISTRIBUTE";
        case 4:  return "DISTRIBUTE_SPACE";
        default: return "CENTER";
        }
    }

    /** 방금 넣은 본말(커서 앞 len 글자)에 윗주와 원래 값을 붙인다 */
    static void apply(WriterContext wContext, Ctrl_Dutmal d, int len) {
        try {
            XText text = wContext.mTextCursor.getText();
            XTextCursor range = text.createTextCursorByRange(wContext.mTextCursor.getEnd());
            range.goLeft((short) len, true);
            XPropertySet rp = UnoRuntime.queryInterface(XPropertySet.class, range);
            rp.setPropertyValue("RubyText", d.subText);
            rp.setPropertyValue("RubyAdjust", rubyAdjust(d.align));
            if (rp.getPropertySetInfo().hasPropertyByName("RubyPosition")) {
                rp.setPropertyValue("RubyPosition", (short) ("BOTTOM".equals(d.posType) ? 1 : 0));
            } else {
                rp.setPropertyValue("RubyIsAbove", !"BOTTOM".equals(d.posType));
            }
            com.sun.star.container.XNameContainer attrs = UnoRuntime.queryInterface(com.sun.star.container.XNameContainer.class,
                    rp.getPropertyValue("TextUserDefinedAttributes"));
            if (attrs != null) {
                com.sun.star.xml.AttributeData a = new com.sun.star.xml.AttributeData();
                a.Type = "CDATA";
                a.Value = (++serial) + "|" + d.posType + "|" + d.szRatio + "|" + d.option + "|" + d.styleId + "|" + d.align;
                if (attrs.hasByName(DUTMAL_ATTR)) attrs.replaceByName(DUTMAL_ATTR, a);
                else attrs.insertByName(DUTMAL_ATTR, a);
                rp.setPropertyValue("TextUserDefinedAttributes", attrs);
            }
            // 뒤에 넣는 글자에 이어지지 않게
            XPropertySet cp = UnoRuntime.queryInterface(XPropertySet.class, wContext.mTextCursor);
            com.sun.star.container.XNameContainer ca = UnoRuntime.queryInterface(com.sun.star.container.XNameContainer.class,
                    cp.getPropertyValue("TextUserDefinedAttributes"));
            if (ca != null && ca.hasByName(DUTMAL_ATTR)) {
                ca.removeByName(DUTMAL_ATTR);
                cp.setPropertyValue("TextUserDefinedAttributes", ca);
            }
        } catch (Exception e) {
            log.log(Level.WARNING, e.toString(), e);
        }
    }
}
