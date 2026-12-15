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
package HwpDoc.paragraph;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * 글자 겹침 (HWP 컨트롤 "tcps", HWPX hp:compose).
 * HWP: WORD 길이 + WCHAR[] 겹칠 글자, BYTE 테두리 종류(CIRCLE_TYPES 순서), INT8 글자 크기, BYTE 겹치기 방식(0 SPREAD, 1 OVERLAP),
 * BYTE 글자 모양 개수 + UINT32[] 글자 모양 ID (한글 2018 이 HWPX 를 HWP 로 저장한 값으로 확인)
 */
public class Ctrl_Compose extends Ctrl {
    private static final Logger log = Logger.getLogger(Ctrl_Compose.class.getName());

    public static final String[] CIRCLE_TYPES = {
        "CHAR", "SHAPE_CIRCLE", "SHAPE_REVERSAL_CIRCLE", "SHAPE_RECTANGLE", "SHAPE_REVERSAL_RECTANGLE",
        "SHAPE_TRIANGLE", "SHAPE_REVERSAL_TIRANGLE", "SHAPE_LIGHT", "SHAPE_RHOMBUS", "SHAPE_REVERSAL_RHOMBUS",
        "SHAPE_ROUNDED_RECTANGLE", "SHAPE_EMPTY_CIRCULATE_TRIANGLE", "SHAPE_THIN_CIRCULATE_TRIANGLE",
        "SHAPE_THICK_CIRCULATE_TRIANGLE" };

    private int size;
    /** HWP: 문단 글자 안 위치 (글자 모양 구간을 찾는다). 모르면 -1 */
    public int startIdx = -1;

    public String composeText = "";       // 겹칠 글자 (원래 값)
    public String circleType = "CHAR";    // 테두리 종류
    public int charSz;                    // 테두리 안 글자 크기 (한글 값 그대로)
    public String composeType = "SPREAD"; // SPREAD, OVERLAP
    public List<Integer> charShapeIds = new ArrayList<Integer>();  // 글자 모양 ID (없으면 -1)

    public Ctrl_Compose(String ctrlId) {
        super(ctrlId);
    }

    /** HWP 컨트롤 헤더 (ctrlId 뒤부터) */
    public Ctrl_Compose(String ctrlId, int size, byte[] buf, int off, int version) {
        super(ctrlId);
        this.size = size;
        try {
            ByteBuffer bb = ByteBuffer.wrap(buf, off, size).order(ByteOrder.LITTLE_ENDIAN);
            int len = bb.getShort() & 0xFFFF;
            char[] cs = new char[len];
            for (int i = 0; i < len; i++) {
                cs[i] = bb.getChar();
            }
            composeText = new String(cs);
            int ct = bb.get() & 0xFF;
            circleType = ct < CIRCLE_TYPES.length ? CIRCLE_TYPES[ct] : CIRCLE_TYPES[0];
            charSz = bb.get();
            composeType = (bb.get() & 0xFF) == 1 ? "OVERLAP" : "SPREAD";
            int cnt = bb.get() & 0xFF;
            for (int i = 0; i < cnt && bb.remaining() >= 4; i++) {
                charShapeIds.add(bb.getInt());
            }
        } catch (java.nio.BufferUnderflowException | IllegalArgumentException e) {
            log.warning("Compose control is shorter than expected. size=" + size);
        }
        this.fullfilled = true;
    }

    /** HWPX hp:compose */
    public Ctrl_Compose(String ctrlId, Node node, int version) {
        super(ctrlId);
        NamedNodeMap attrs = node.getAttributes();
        if (attrs.getNamedItem("composeText") != null) composeText = attrs.getNamedItem("composeText").getNodeValue();
        if (attrs.getNamedItem("circleType") != null) circleType = attrs.getNamedItem("circleType").getNodeValue();
        if (attrs.getNamedItem("composeType") != null) composeType = attrs.getNamedItem("composeType").getNodeValue();
        if (attrs.getNamedItem("charSz") != null) {
            try {
                charSz = Integer.parseInt(attrs.getNamedItem("charSz").getNodeValue());
            } catch (NumberFormatException e) {
                charSz = 0;
            }
        }
        NodeList children = node.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if ("hp:charPr".equals(child.getNodeName()) && child.getAttributes().getNamedItem("prIDRef") != null) {
                try {
                    charShapeIds.add((int) Long.parseLong(child.getAttributes().getNamedItem("prIDRef").getNodeValue()));
                } catch (NumberFormatException e) {
                    charShapeIds.add(-1);
                }
            }
        }
        this.fullfilled = true;
    }

    /** 첫 글자 모양 ID. 없으면 -1 */
    public int firstCharShapeId() {
        return charShapeIds.isEmpty() ? -1 : charShapeIds.get(0);
    }

    @Override
    public int getSize() {
        return size;
    }
}
