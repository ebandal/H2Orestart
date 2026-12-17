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
package HwpxWriter;

import java.util.ArrayList;
import java.util.List;

/** 문단 (hp:p) */
public class WParagraph {
    public int paraPrId = 0;
    public int styleId = 0;
    public boolean pageBreak;
    /** 감추기 (hp:pageHiding, Ctrl_PageHide 비트). 0 이면 쓰지 않는다 */
    public int pageHide;
    /** 문단에 든 표 (문단의 첫 run 에 쓴다). 없으면 null */
    public WTable table;
    public final List<WRun> runs = new ArrayList<WRun>();

    /** 글자 모양 하나로 된 문단 */
    public static WParagraph of(String text, int charPrId) {
        WParagraph p = new WParagraph();
        p.runs.add(new WRun(charPrId, text));
        return p;
    }

    /** 문단 끝 글자 모양: 마지막 run 의 글자 모양 (없으면 0) */
    public int lastCharPrId() {
        return runs.isEmpty() ? 0 : runs.get(runs.size() - 1).charPrId;
    }

    /** 그리기 개체(그림/글상자)가 있는가 */
    public boolean hasShape() {
        for (WRun r : runs) {
            if (r.shape != null) return true;
        }
        return false;
    }

    /** 같은 run 의 텍스트를 이어 붙인 문자열 */
    public String text() {
        StringBuilder sb = new StringBuilder();
        for (WRun r : runs) sb.append(r.text);
        return sb.toString();
    }

    /** 글자 모양이 같은 run (hp:run). 텍스트의 탭(\t)과 줄바꿈(\n)은 hp:tab, hp:lineBreak 로 쓴다 */
    public static class WRun {
        public int charPrId;
        public String text;
        /** 이 run 의 그리기 개체 (텍스트 앞에 쓴다). 없으면 null */
        public WShape shape;
        /** 각주/미주. 없으면 null */
        public WNote note;
        /** 자동 번호 (hp:autoNum) 종류: PAGE, TOTAL_PAGE. 없으면 null */
        public String autoNum;
        /** 자동 번호 모양 (DIGIT, ROMAN_CAPITAL, ...) */
        public String autoNumFormat = "DIGIT";
        /** 자동 번호 뒤 글자 */
        public String autoNumSuffix = "";
        /** 글자 겹침 (hp:compose). 없으면 null. 값: 일련번호|circleType|charSz|composeType|composeText */
        public String compose;
        /** 덧말 (hp:dutmal) 본말. 없으면 null */
        public String dutmalMain;
        /** 덧말 */
        public String dutmalSub;
        /** 덧말 속성: posType|szRatio|option|styleIDRef|align */
        public String dutmalAttrs;
        /** 이어진 구간을 한 덧말로 합치는 열쇠 (가져오기 일련번호 등) */
        public String dutmalKey;
        /** 변경 추적 표시 (hp:insertBegin 등 XML). 글자 없이 이것만 쓴다. 없으면 null */
        public String track;

        public WRun(int charPrId, String text) {
            this.charPrId = charPrId;
            this.text = text;
        }

        public WRun(int charPrId, WShape shape) {
            this.charPrId = charPrId;
            this.text = "";
            this.shape = shape;
        }
    }
}
