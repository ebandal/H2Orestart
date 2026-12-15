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
import java.util.logging.Logger;

import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * 덧말 (HWP 컨트롤 "tdut", HWPX hp:dutmal).
 * HWP: WORD 길이 + WCHAR[] 본말, WORD 길이 + WCHAR[] 덧말, UINT 위치(0 TOP, 1 BOTTOM), UINT 크기 비율, UINT 옵션,
 * UINT 스타일 번호, UINT 정렬(ALIGNS 순서) (한글 2018 이 HWPX 를 HWP 로 저장한 값으로 확인)
 */
public class Ctrl_Dutmal extends Ctrl {
    private static final Logger log = Logger.getLogger(Ctrl_Dutmal.class.getName());

    public static final String[] ALIGNS = { "JUSTIFY", "LEFT", "RIGHT", "CENTER", "DISTRIBUTE", "DISTRIBUTE_SPACE" };

    private int size;
    /** HWP: 문단 글자 안 위치 (글자 모양 구간을 찾는다). 모르면 -1 */
    public int startIdx = -1;

    public String mainText = "";
    public String subText = "";
    public String posType = "TOP";
    public int szRatio;
    public int option;
    public int styleId;
    public String align = "CENTER";

    public Ctrl_Dutmal(String ctrlId) {
        super(ctrlId);
    }

    /** HWP 컨트롤 헤더 (ctrlId 뒤부터) */
    public Ctrl_Dutmal(String ctrlId, int size, byte[] buf, int off, int version) {
        super(ctrlId);
        this.size = size;
        try {
            ByteBuffer bb = ByteBuffer.wrap(buf, off, size).order(ByteOrder.LITTLE_ENDIAN);
            mainText = readString(bb);
            subText = readString(bb);
            posType = bb.getInt() == 1 ? "BOTTOM" : "TOP";
            szRatio = bb.getInt();
            option = bb.getInt();
            styleId = bb.getInt();
            int a = bb.getInt();
            align = a >= 0 && a < ALIGNS.length ? ALIGNS[a] : "CENTER";
        } catch (java.nio.BufferUnderflowException | IllegalArgumentException e) {
            log.warning("Dutmal control is shorter than expected. size=" + size);
        }
        this.fullfilled = true;
    }

    private static String readString(ByteBuffer bb) {
        int len = bb.getShort() & 0xFFFF;
        char[] cs = new char[len];
        for (int i = 0; i < len; i++) {
            cs[i] = bb.getChar();
        }
        return new String(cs);
    }

    /** HWPX hp:dutmal */
    public Ctrl_Dutmal(String ctrlId, Node node, int version) {
        super(ctrlId);
        NamedNodeMap attrs = node.getAttributes();
        if (attrs.getNamedItem("posType") != null) posType = attrs.getNamedItem("posType").getNodeValue();
        if (attrs.getNamedItem("align") != null) align = attrs.getNamedItem("align").getNodeValue();
        szRatio = intAttr(attrs, "szRatio");
        option = intAttr(attrs, "option");
        styleId = intAttr(attrs, "styleIDRef");
        NodeList children = node.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if ("hp:mainText".equals(child.getNodeName())) mainText = child.getTextContent();
            else if ("hp:subText".equals(child.getNodeName())) subText = child.getTextContent();
        }
        this.fullfilled = true;
    }

    private static int intAttr(NamedNodeMap attrs, String name) {
        if (attrs.getNamedItem(name) == null) return 0;
        try {
            return (int) Long.parseLong(attrs.getNamedItem(name).getNodeValue());
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    @Override
    public int getSize() {
        return size;
    }
}
