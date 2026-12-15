/* Copyright (C) 2023 ebandal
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
 * 작성일 : 2022.10
 */
package HwpDoc.paragraph;

import java.util.logging.Level;
import java.util.logging.Logger;

import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import HwpDoc.IContext;
import HwpDoc.Exception.HwpParseException;
import HwpDoc.Exception.NotImplementedException;

public class Ctrl_ShapeTextArt extends Ctrl_GeneralShape {
    private static final Logger log = Logger.getLogger(Ctrl_ShapeTextArt.class.getName());
    private int size;
    
    public String  text;        // 글맵시 내용
    public Point   pt0;         // 첫번째 좌표
    public Point   pt1;         // 두번째 좌표
    public Point   pt2;         // 세번째 좌표
    public Point   pt3;         // 네번째 좌표
                                // 글맵시 모양 정보
    public String  fontName;    // 글꼴이름
    public String  fontStyle;   // 글꼴 스타일
    public String  fontType;    // 글꼴 형식
    public String  textShape;   // 글맵시 모양
    public short   lineSpacing; // 줄 간격
    public short   spacing;     // 글자 간격
    public String  align;       // 정렬 방식
    
    public Point[] outline;     // 외곽선 정보
    
    public Ctrl_ShapeTextArt(String ctrlId, int size, byte[] buf, int off, int version) {
        super(ctrlId, size, buf, off, version);
        this.size = offset-off;
        
        log.fine("                                                  " + toString());
    }
    
    public Ctrl_ShapeTextArt(Ctrl_GeneralShape shape) {
        super(shape);
        
        this.size = shape.getSize();
    }
    
    public Ctrl_ShapeTextArt(String ctrlId, Node node, int version, IContext context) throws NotImplementedException {
        super(ctrlId, node, version, context);
        
        NamedNodeMap attributes = node.getAttributes();
        text = attributes.getNamedItem("text").getNodeValue();
        
        String numStr;
        
        NodeList nodeList = node.getChildNodes();
        for (int i=0; i<nodeList.getLength(); i++) {
            Node child = nodeList.item(i);
            NamedNodeMap childAttrs = child.getAttributes();
            switch(child.getNodeName()) {
            case "hc:pt0": // issue#87 에서 확인
            case "hp:pt0":
                pt0 = new Point();
                if (childAttrs.getNamedItem("x")!=null) {
                    numStr = childAttrs.getNamedItem("x").getNodeValue();
                    pt0.x = Integer.parseInt(numStr);
                }
                if (childAttrs.getNamedItem("y")!=null) {
                    numStr = childAttrs.getNamedItem("y").getNodeValue();
                    pt0.y = Integer.parseInt(numStr);
                }
                break;
            case "hc:pt1": // issue#87 에서 확인
            case "hp:pt1":
                pt1 = new Point();
                if (childAttrs.getNamedItem("x")!=null) {
                    numStr = childAttrs.getNamedItem("x").getNodeValue();
                    pt1.x = Integer.parseInt(numStr);
                }
                if (childAttrs.getNamedItem("y")!=null) {
                    numStr = childAttrs.getNamedItem("y").getNodeValue();
                    pt1.y = Integer.parseInt(numStr);
                }
                break;
            case "hc:pt2": // issue#87 에서 확인
            case "hp:pt2":
                pt2 = new Point();
                if (childAttrs.getNamedItem("x")!=null) {
                    numStr = childAttrs.getNamedItem("x").getNodeValue();
                    pt2.x = Integer.parseInt(numStr);
                }
                if (childAttrs.getNamedItem("y")!=null) {
                    numStr = childAttrs.getNamedItem("y").getNodeValue();
                    pt2.y = Integer.parseInt(numStr);
                }
                break;
            case "hc:pt3": // issue#87 에서 확인
            case "hp:pt3":
                pt3 = new Point();
                if (childAttrs.getNamedItem("x")!=null) {
                    numStr = childAttrs.getNamedItem("x").getNodeValue();
                    pt3.x = Integer.parseInt(numStr);
                }
                if (childAttrs.getNamedItem("y")!=null) {
                    numStr = childAttrs.getNamedItem("y").getNodeValue();
                    pt3.y = Integer.parseInt(numStr);
                }
                break;
            case "hp:textartPr":   // 글맵시 모양 정보
                if (childAttrs.getNamedItem("fontName")!=null) {
                    fontName = childAttrs.getNamedItem("fontName").getNodeValue();
                }
                if (childAttrs.getNamedItem("fontStyle")!=null) {
                    fontStyle = childAttrs.getNamedItem("fontStyle").getNodeValue();
                }
                if (childAttrs.getNamedItem("fontType")!=null) {
                    fontType = childAttrs.getNamedItem("fontType").getNodeValue();
                }
                if (childAttrs.getNamedItem("textShape")!=null) {
                    textShape = childAttrs.getNamedItem("textShape").getNodeValue();
                }
                if (childAttrs.getNamedItem("fontStyle")!=null) {
                    fontStyle = childAttrs.getNamedItem("fontStyle").getNodeValue();
                }
                if (childAttrs.getNamedItem("lineSpacing")!=null) {
                    numStr = childAttrs.getNamedItem("lineSpacing").getNodeValue();
                    lineSpacing = (short) Integer.parseInt(numStr);
                }
                if (childAttrs.getNamedItem("charSpacing")!=null) {
                    numStr = childAttrs.getNamedItem("charSpacing").getNodeValue();
                    spacing = (short) Integer.parseInt(numStr);
                }
                if (childAttrs.getNamedItem("align")!=null) {
                    align = childAttrs.getNamedItem("align").getNodeValue();
                }
                /*
                 * [TODO] shadow 처리 미구현
                 */
                break;
            case "hp:outline":   // 외곽선 정보
                numStr = childAttrs.getNamedItem("cnt").getNodeValue();
                int cnt = Integer.parseInt(numStr);
                outline = new Point[cnt];
                
                NodeList childNodeList = child.getChildNodes();
                int k = 0;      // 점 번호 (자식에 공백 글자 노드가 섞일 수 있다)
                for (int j=0; j<childNodeList.getLength(); j++) {
                    Node grandChild = childNodeList.item(j);
                    switch(grandChild.getNodeName()) {
                    case "hp:pt":
                        if (k >= outline.length) break;
                        outline[k] = new Point();
                        NamedNodeMap grandAttrs = grandChild.getAttributes();
                        numStr = grandAttrs.getNamedItem("x").getNodeValue();
                        outline[k].x = Integer.parseInt(numStr);
                        numStr = grandAttrs.getNamedItem("y").getNodeValue();
                        outline[k].y = Integer.parseInt(numStr);
                        k++;
                        break;
                    default:
                        if (log.isLoggable(Level.FINE)) {
                            throw new NotImplementedException("Ctrl_ShapeRect");
                        }
                        break;
                    }
                }
                break;
            case "#text": // issue #79 대응
                break;
            default:
                log.fine(child.getNodeName() + "=" + child.getNodeValue());
                if (log.isLoggable(Level.FINE)) {
                    throw new NotImplementedException("Ctrl_ShapeRect");
                }
                break;
            }
        }
    }
	
    /** HWP 글맵시 모양 번호 순서 (한글 2018 이 HWPX 의 textShape 이름을 HWP 로 저장한 값으로 확인) */
    static final String[] TEXT_SHAPES = {
        "PARALLELOGRAM", "INVERTED_PARALLELOGRAM", "INVERTED_UPWARD_CASCADE", "INVERTED_DOWNWARD_CASCADE",
        "UPWARD_CASCADE", "DOWNWARD_CASCADE", "REDUCE_RIGHT", "REDUCE_LEFT", "ISOSCELES_TRAPEZOID",
        "INVERTED_ISOSCELES_TRAPEZOID", "TOP_RIBBON_RECTANGLE", "BOTTOM_RIBBON_RECTANGLE", "CHEVRON_DOWN", "CHEVRON",
        "BOW_TIE", "HEXAGON", "WAVE1", "WAVE2", "WAVE3", "WAVE4", "LEFT_TILT_CYLINDER", "RIGHT_TILT_CYLINDER",
        "BOTTOM_WIDE_CYLINDER", "TOP_WIDE_CYLINDER", "THIN_CURVE_UP1", "THIN_CURVE_UP2", "THIN_CURVE_DOWN1",
        "THIN_CURVE_DOWN2", "INVERSED_FINGERNAIL", "FINGERNAIL", "GINKO_LEAF1", "GINKO_LEAF2", "INFLATE_RIGHT",
        "INFLATE_LEFT", "INFLATE_UP_CONVEX", "INFLATE_BOTTOM_CONVEX", "DEFLATE_TOP", "DEFLATE_BOTTOM", "DEFLATE",
        "INFLATE", "INFLATE_TOP", "INFLATE_BOTTOM", "RECTANGLE", "LEFT_CYLINDER", "CYLINDER", "RIGHT_CYLINDER",
        "CIRCLE", "CURVE_DOWN", "ARCH_UP", "ARCH_DOWN", "SINGLE_LINE_CIRCLE1", "SINGLE_LINE_CIRCLE2",
        "TRIPLE_LINE_CIRCLE1", "TRIPLE_LINE_CIRCLE2", "DOUBLE_LINE_CIRCLE" };
    static final String[] ALIGNS = { "LEFT", "RIGHT", "CENTER", "FULL", "TABLE" };

    /**
     * HWPTAG_SHAPE_COMPONENT_TEXTART (공개 문서에 없음. 한글 2018 이 저장한 HWP 를 HWPX 와 견주어 확인):
     * 기준 좌표 pt0~pt3 (INT32 x,y × 4), 글자 / 글꼴 이름 / 글꼴 스타일 (각각 WORD 길이 + WCHAR[]),
     * 글꼴 형식 (UINT32, 1=TTF 2=HTF), 모양 (UINT32, TEXT_SHAPES 순서), 줄 간격, 글자 간격, 정렬 (UINT32, ALIGNS 순서),
     * 그림자 종류, X, Y, 색 (UINT32 × 4), 외곽선 점 개수 (UINT32) + 점 (INT32 x,y × 개수).
     * 읽지 못하면 글자를 비워 둔다 (변환은 대체 상자를 그린다)
     */
	public static int parseElement(Ctrl_ShapeTextArt obj, int size, byte[] buf, int off, int version) throws HwpParseException {
        try {
            java.nio.ByteBuffer bb = java.nio.ByteBuffer.wrap(buf, off, size).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            Point[] pts = new Point[4];
            for (int i = 0; i < 4; i++) {
                pts[i] = new Point();
                pts[i].x = bb.getInt();
                pts[i].y = bb.getInt();
            }
            String text = hwpString(bb);
            String fontName = hwpString(bb);
            String fontStyle = hwpString(bb);
            int fontType = bb.getInt();
            int shape = bb.getInt();
            int lineSpacing = bb.getInt();
            int charSpacing = bb.getInt();
            int align = bb.getInt();
            Point[] outline = null;
            if (bb.remaining() >= 20) {
                bb.position(bb.position() + 16);       // 그림자 (쓰지 않는다)
                int cnt = bb.getInt();
                if (cnt >= 0 && cnt <= bb.remaining() / 8) {
                    outline = new Point[cnt];
                    for (int i = 0; i < cnt; i++) {
                        outline[i] = new Point();
                        outline[i].x = bb.getInt();
                        outline[i].y = bb.getInt();
                    }
                }
            }
            obj.pt0 = pts[0]; obj.pt1 = pts[1]; obj.pt2 = pts[2]; obj.pt3 = pts[3];
            obj.text = text;
            obj.fontName = fontName;
            obj.fontStyle = fontStyle;
            obj.fontType = fontType == 2 ? "HTF" : "TTF";
            obj.textShape = shape >= 0 && shape < TEXT_SHAPES.length ? TEXT_SHAPES[shape] : TEXT_SHAPES[0];
            obj.lineSpacing = (short) lineSpacing;
            obj.spacing = (short) charSpacing;
            obj.align = align >= 0 && align < ALIGNS.length ? ALIGNS[align] : ALIGNS[0];
            obj.outline = outline;
        } catch (java.nio.BufferUnderflowException | IllegalArgumentException e) {
            log.warning("TextArt record is shorter than expected. size=" + size);
            obj.text = null;
        }
        return size;
    }

    /** WORD 길이 + WCHAR[] */
    private static String hwpString(java.nio.ByteBuffer bb) {
        int len = bb.getShort() & 0xFFFF;
        char[] cs = new char[len];
        for (int i = 0; i < len; i++) {
            cs[i] = bb.getChar();
        }
        return new String(cs);
    }
    
    public static int parseCtrl(Ctrl_ShapeTextArt shape,  int size, byte[] buf, int off, int version) throws HwpParseException {
        int offset = off;
        int len = Ctrl_GeneralShape.parseCtrl(shape, size,  buf,  off,  version);
        offset += len;
        
        return offset-off;
    }

    public static int parseListHeaderAppend(Ctrl_ShapeTextArt shape, int size, byte[] buf, int off, int version) throws HwpParseException {
        int offset = off;
        // LIST_HEADER 정의는 6byte이지만, 실제 33byte 넘어온다. 알수 없다.
        offset += size;
        
        return offset-off;
    }
	
    public String toString() {
        StringBuffer strb = new StringBuffer();
        strb.append("CTRL("+ctrlId+")")
            .append("=공통속성:"+super.toString());
        return strb.toString();
    }
    
    @Override
    public int getSize() {
        return size;
    }
}
