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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.sun.star.beans.PropertyValue;
import com.sun.star.text.XRedline;
import com.sun.star.text.XText;
import com.sun.star.text.XTextCursor;
import com.sun.star.uno.UnoRuntime;
import com.sun.star.util.DateTime;

import HwpDoc.HwpDocInfo;
import HwpDoc.paragraph.Ctrl_TrackChange;

/**
 * 변경 추적 (HWPX hp:insertBegin..insertEnd, hp:deleteBegin..deleteEnd) 을 LibreOffice 변경 내용(redline)으로 둔다.
 * 시작 표시에서 위치를 기억하고, 끝 표시에서 그 사이 글자에 XRedline.makeRedline 으로 넣음/지움 표시를 단다.
 * 지운 글자도 문서에 들어 있으므로 LibreOffice 는 취소선으로 보여 준다.
 * 시작 위치는 바로 앞 글자에 둔다 (그 자리에 글자를 넣으면 같은 자리 표시는 뒤로 밀린다).
 */
public class ConvTrackChange {
    private static final Logger log = Logger.getLogger(ConvTrackChange.class.getName());

    private static class Mark {
        XText text;
        XTextCursor before;     // 시작 바로 앞 글자 (atStart 이면 null)
        boolean atStart;        // 텍스트 맨 앞에서 시작
        Ctrl_TrackChange begin;
        Ctrl_TrackChange end;
    }

    private static final Map<Integer, Mark> open = new HashMap<Integer, Mark>();
    /** 문단 끝까지인 것: 다음 문단이 시작될 때 (문단 나누기를 넣은 뒤) 닫는다 */
    private static final List<Mark> pending = new ArrayList<Mark>();

    public static void reset() {
        open.clear();
        pending.clear();
    }

    public static void mark(WriterContext wContext, Ctrl_TrackChange tc) {
        try {
            if (tc.begin) {
                Mark m = new Mark();
                m.text = wContext.mTextCursor.getText();
                m.begin = tc;
                XTextCursor c = m.text.createTextCursorByRange(wContext.mTextCursor.getEnd());
                if (c.goLeft((short) 1, false)) {
                    m.before = c;
                } else {
                    m.atStart = true;
                }
                open.put(tc.id, m);
            } else {
                Mark m = open.remove(tc.id);
                if (m == null) return;
                m.end = tc;
                if (tc.paraEnd) {
                    pending.add(m);
                } else {
                    apply(wContext, m);
                }
            }
        } catch (RuntimeException e) {
            log.log(Level.SEVERE, e.toString(), e);
        }
    }

    /** 문단을 시작할 때: 같은 텍스트에서 문단 끝까지였던 변경을 닫는다 */
    public static void paragraphStarted(WriterContext wContext) {
        if (pending.isEmpty()) return;
        XText text = wContext.mTextCursor.getText();
        for (Iterator<Mark> it = pending.iterator(); it.hasNext();) {
            Mark m = it.next();
            if (UnoRuntime.areSame(m.text, text)) {
                it.remove();
                apply(wContext, m);
            }
        }
    }

    /** 문서 끝: 남은 것을 닫는다 */
    public static void finish(WriterContext wContext) {
        for (Mark m : pending) {
            apply(wContext, m);
        }
        reset();
    }

    private static void apply(WriterContext wContext, Mark m) {
        try {
            XTextCursor c;
            if (m.atStart) {
                c = m.text.createTextCursor();
                c.gotoStart(false);
            } else {
                c = m.before;
                c.goRight((short) 1, false);
            }
            XTextCursor end = UnoRuntime.areSame(m.text, wContext.mTextCursor.getText()) ? wContext.mTextCursor : null;
            if (end == null) return;
            c.gotoRange(end.getEnd(), true);
            if (c.isCollapsed()) return;
            XRedline redline = UnoRuntime.queryInterface(XRedline.class, c);
            if (redline == null) return;

            HwpDocInfo docInfo = wContext.getDocInfo();
            HwpDocInfo.TrackChange info = docInfo == null ? null : docInfo.trackChanges.get(m.begin.tcId);
            String author = null;
            if (docInfo != null) {
                if (info != null) author = docInfo.trackChangeAuthors.get(info.authorId);
                if (author == null && !docInfo.trackChangeAuthors.isEmpty()) {
                    author = docInfo.trackChangeAuthors.values().iterator().next();
                }
            }
            List<PropertyValue> props = new ArrayList<PropertyValue>();
            props.add(prop("RedlineAuthor", author == null ? "" : author));
            DateTime dt = parseDate(info == null ? null : info.date);
            if (dt != null) props.add(prop("RedlineDateTime", dt));
            redline.makeRedline(m.begin.delete ? "Delete" : "Insert", props.toArray(new PropertyValue[0]));
        } catch (Exception e) {
            log.log(Level.SEVERE, e.toString(), e);
        }
    }

    private static PropertyValue prop(String name, Object value) {
        PropertyValue p = new PropertyValue();
        p.Name = name;
        p.Value = value;
        return p;
    }

    /** 2022-04-11T04:50:00Z */
    static DateTime parseDate(String s) {
        if (s == null || s.length() < 16) return null;
        try {
            DateTime dt = new DateTime();
            dt.Year = Short.parseShort(s.substring(0, 4));
            dt.Month = Short.parseShort(s.substring(5, 7));
            dt.Day = Short.parseShort(s.substring(8, 10));
            dt.Hours = Short.parseShort(s.substring(11, 13));
            dt.Minutes = Short.parseShort(s.substring(14, 16));
            if (s.length() >= 19) dt.Seconds = Short.parseShort(s.substring(17, 19));
            dt.IsUTC = s.endsWith("Z");
            return dt;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
