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

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import HwpDoc.IContext;
import HwpDoc.Exception.HwpParseException;
import HwpDoc.Exception.NotImplementedException;
import HwpDoc.paragraph.Ctrl_Character.CtrlCharType;

public class HwpParagraph {
    private static final Logger log = Logger.getLogger(HwpParagraph.class.getName());
    
    public short            paraShapeID;    // HWPTAG_PARA_HEADER
    public short            paraStyleID;    // HWPTAG_PARA_HEADER
    public byte             breakType;      // HWPTAG_PARA_HEADER
    // public List<CharShape>   charShapes;   // HWPTAG_PARA_CHAR_SHAPE
    public LineSeg          lineSegs;       // HWPTAG_PARA_LINE_SEG (첫 번째 줄)
    public List<LineSeg>    lineSegList;    // HWPTAG_PARA_LINE_SEG (모든 줄)
    public List<RangeTag>   rangeTags;      // HWPTAG_PARA_RANGE_TAG
    
    public LinkedList<Ctrl> p;              // HWPTAG_PARA_TEXT + List<Ctrl>  V2
    
    public HwpParagraph() { }

    public HwpParagraph(Node node, int version, IContext context) throws NotImplementedException {
        
        NamedNodeMap attributes = node.getAttributes();
        
        // id값은 처리하지 않는다. List<HwpRecord_Style>에 순차적으로 추가한다.
        // String id = attributes.getNamedItem("id").getNodeValue();
        
        String numStr = attributes.getNamedItem("paraPrIDRef").getNodeValue();
        paraShapeID = (short) Integer.parseInt(numStr);
        
        numStr = attributes.getNamedItem("styleIDRef").getNodeValue();
        paraStyleID = (short) Integer.parseInt(numStr);
        
        switch(attributes.getNamedItem("pageBreak").getNodeValue()) {
        case "0":
            breakType &= 0b11111011;   break;      // 0:구역나누기, 2:다단나누기, 4:쪽 나누기, 8:단 나누기
        case "1":
            breakType |= 0b00000100;   break;
        default:
            if (log.isLoggable(Level.FINE)) {
                throw new NotImplementedException("HwpParagraph");
            }
            break;
        }

        switch(attributes.getNamedItem("columnBreak").getNodeValue()) {
        case "0":
            breakType &= 0b11110111;   break;      // 0:구역나누기, 2:다단나누기, 4:쪽 나누기, 8:단 나누기
        case "1":
            breakType |= 0b00001000;   break;
        default:
            if (log.isLoggable(Level.FINE)) {
                throw new NotImplementedException("HwpParagraph");
            }
            break;
        }

        // attributes.getNamedItem("merged").getNodeValue();
        // attributes.getNamedItem("paraTcId").getNodeValue();
        int charShapeID = 0;

        NodeList nodeList = node.getChildNodes();
        for (int i=0; i<nodeList.getLength(); i++) {
            Node child = nodeList.item(i);
            switch(child.getNodeName()) {
            case "hp:run":
                {
                    NamedNodeMap childAttrs = child.getAttributes();
                    if (childAttrs.getNamedItem("charPrIDRef")!=null) {
                        numStr = childAttrs.getNamedItem("charPrIDRef").getNodeValue();
                        charShapeID = Integer.parseInt(numStr);
                        if (childAttrs.getNamedItem("charTcId")!=null) {
                            numStr = childAttrs.getNamedItem("charTcId").getNodeValue();
                        }
                    }

                    NodeList childNodeList = child.getChildNodes();
                    for (int j=0; j<childNodeList.getLength(); j++) {
                        Node grandChild = childNodeList.item(j);
                        parseHwpParagraph(grandChild, charShapeID, version, context);
                    }
                }
                break;
            case "hp:linesegarray":
                {
                    NodeList childNodeList = child.getChildNodes();
                    for (int j=0; j<childNodeList.getLength(); j++) {
                        Node grandChild = childNodeList.item(j);
                        switch(grandChild.getNodeName()) {
                        case "hp:lineseg":	
                            {
                                LineSeg seg = new LineSeg(grandChild, version);
                                if (lineSegList == null) {
                                    lineSegList = new ArrayList<LineSeg>();
                                    lineSegs = seg;     // HWP 와 같이 첫 번째 줄
                                }
                                lineSegList.add(seg);
                            }
                            break;
                        }
                    }
                }
                break;
            case "#text":
                break;
            default:
                if (log.isLoggable(Level.FINE)) {
                    throw new NotImplementedException("HwpParagraph");
                }
                break;
            }
        }

        // hp:t 없이 paragraph 끝난다면 
        if (p==null) {
            p = new LinkedList<Ctrl>();
            p.add(new Ctrl_Character("   _", CtrlCharType.PARAGRAPH_BREAK, charShapeID));
        }
        // 마지막에 PARA_BREAK로 끝나지 않았다면 PARA_BREAK를 삽입
        // (문단 끝의 묶음 빈칸/고정폭 빈칸/하이픈/줄바꿈도 Ctrl_Character 이므로 종류까지 본다. 아니면 다음 문단과 합쳐진다)
        if (p.size()==0 || !(p.getLast() instanceof Ctrl_Character)
                || ((Ctrl_Character)p.getLast()).ctrlChar!=CtrlCharType.PARAGRAPH_BREAK) {
            p.add(new Ctrl_Character("   _", CtrlCharType.PARAGRAPH_BREAK, charShapeID));
        }
    }

    // 변경 추적 상태(0 없음, 1 넣은 글, 2 지운 글) — 표시는 글 묶음을 넘어 이어질 수 있다
    private int trackState = 0;

    // 형광펜 색(0xRRGGBB, -1 없음) — hp:markpenBegin의 color부터 hp:markpenEnd까지
    private int markpenColor = -1;

    private void markpenMark(Node node) {
        markpenColor = -1;
        if ("hp:markpenBegin".equals(node.getNodeName()) && node.getAttributes() != null) {
            Node color = node.getAttributes().getNamedItem("color");
            if (color != null && color.getNodeValue().matches("#[0-9A-Fa-f]{6}")) {
                markpenColor = Integer.parseInt(color.getNodeValue().substring(1), 16);
            }
        }
    }

    private void trackMark(String name) {
        switch (name) {
        case "hp:insertBegin": trackState = 1; break;
        case "hp:deleteBegin": trackState = 2; break;
        default: trackState = 0; break;
        }
    }

    private void parseHwpParagraph(Node node, int charShapeId, int version, IContext context) throws NotImplementedException {

        if (p == null) {
            p = new LinkedList<Ctrl>();
        }

        String numStr;
        Ctrl ctrl;

        switch(node.getNodeName()) {
        case "hp:secPr":
            {
                ctrl = new Ctrl_SectionDef("dces", node, version, context);
                p.add(ctrl);
            }
            break;
        case "hp:ctrl":
            {
                NodeList nodeList = node.getChildNodes();
                for (int j=0; j<nodeList.getLength(); j++) {
                    Node child = nodeList.item(j);
                    ctrl = Ctrl.getCtrl(child, version, context);
                    p.add(ctrl);
                }
            }
            break;
        case "hp:t":
            {
                NamedNodeMap attrs = node.getAttributes();
                
                if (attrs.getNamedItem("charPrIDRef")!=null) {
                    CharShape charShape = new CharShape();
                    numStr = attrs.getNamedItem("charPrIDRef").getNodeValue();
                    charShape.charShapeID = Integer.parseInt(numStr);
                }
                
                NodeList nodeList = node.getChildNodes();
                for (int j=0; j<nodeList.getLength(); j++) {
                    Node child = nodeList.item(j);
                    switch(child.getNodeName()) {
                    case "#text":
                        {
                            ParaText text = new ParaText("____", child.getNodeValue(), 0, charShapeId);
                            text.trackChange = trackState;
                            text.markpen = markpenColor;
                            p.add(text);
                        }
                        break;
                    // 탭/줄바꿈/특수 공백도 그 run 의 글자 모양을 갖는다 (기존: 0번 글자 모양이 적용됨)
                    case "hp:lineBreak":
                        p.add(new Ctrl_Character("   _", CtrlCharType.LINE_BREAK, charShapeId));
                        break;
                    case "hp:hyphen":
                        p.add(new Ctrl_Character("   _", CtrlCharType.HARD_HYPHEN, charShapeId));
                        break;
                    case "hp:nbSpace":
                    case "hp:fwSpace":
                        p.add(new Ctrl_Character("   _", CtrlCharType.HARD_SPACE, charShapeId));
                        break;
                    case "hp:tab":
                        p.add(new ParaText("____", "\t", 0, charShapeId));
                        break;
                    case "hp:markpenBegin":    // 134 page
                    case "hp:markpenEnd":
                        markpenMark(child);
                        break;
                    case "hp:insertBegin":     // 변경 추적 — 넣은 글 · 지운 글을 한컴처럼 표시한다
                    case "hp:insertEnd":
                    case "hp:deleteBegin":
                    case "hp:deleteEnd":
                        trackMark(child.getNodeName());
                        break;
                    case "hp:titleMark":
                        if (log.isLoggable(Level.FINE)) {
                            throw new NotImplementedException("hp:t");
                        }
                        break;
                    }
                }
            }
            break;
        case "hp:tbl":
            ctrl = new Ctrl_Table(" lbt" , node, version, context);
            p.add(ctrl);
            break;
        case "hp:pic":
            ctrl = new Ctrl_ShapePic("cip$", node, version, context);
            p.add(ctrl);
            ctrl.runCharShapeId = charShapeId;
            break;
        case "hp:container":
            ctrl = new Ctrl_Container("noc$", node, version, context);
            p.add(ctrl);
            ctrl.runCharShapeId = charShapeId;
            break;
        case "hp:ole":
            ctrl = new Ctrl_ShapeOle("elo$", node, version, context);
            p.add(ctrl);
            ctrl.runCharShapeId = charShapeId;
            break;
        case "hp:equation":
            ctrl = new Ctrl_EqEdit("deqe", node, version, context);
            p.add(ctrl);
            break;
        case "hp:line":
            ctrl = new Ctrl_ShapeLine("nil$", node, version, context);
            p.add(ctrl);
            ctrl.runCharShapeId = charShapeId;
            break;
        case "hp:rect":
            ctrl = new Ctrl_ShapeRect("cer$", node, version, context);
            p.add(ctrl);
            ctrl.runCharShapeId = charShapeId;
            break;
        case "hp:ellipse":
            ctrl = new Ctrl_ShapeEllipse("lle$", node, version, context);
            p.add(ctrl);
            ctrl.runCharShapeId = charShapeId;
            break;
        case "hp:arc":
            ctrl = new Ctrl_ShapeArc("cra$", node, version, context);
            p.add(ctrl);
            ctrl.runCharShapeId = charShapeId;
            break;
        case "hp:polygon":
            ctrl = new Ctrl_ShapePolygon("lop$", node, version, context);
            p.add(ctrl);
            ctrl.runCharShapeId = charShapeId;
            break;
        case "hp:curve":
            ctrl = new Ctrl_ShapeCurve("ruc$", node, version, context);
            p.add(ctrl);
            ctrl.runCharShapeId = charShapeId;
            break;
        case "hp:connectLine":
            ctrl = new Ctrl_ShapeConnectLine("loc$", node, version, context);
            p.add(ctrl);
            ctrl.runCharShapeId = charShapeId;
            break;
        case "hp:textart":
            ctrl = new Ctrl_ShapeTextArt("tat$", node, version, context);
            p.add(ctrl);
            ctrl.runCharShapeId = charShapeId;
            break;
        case "hp:video":
            ctrl = new Ctrl_ShapeVideo("div$", node, version, context);
            p.add(ctrl);
            ctrl.runCharShapeId = charShapeId;
            break;
        case "hp:compose":  // 글자 겹침의 글을 그린다 (기존: 건너뛰어 글이 사라졌다)
            {
                Ctrl_TextOverlay overlay = new Ctrl_TextOverlay(Ctrl_TextOverlay.COMPOSE, node, version);
                overlay.runCharShapeId = charShapeId;
                p.add(overlay);
            }
            break;
        case "hp:dutmal":   // 덧말의 본말 · 덧말을 그린다 (기존: 건너뛰어 본말까지 사라졌다)
            {
                Ctrl_TextOverlay overlay = new Ctrl_TextOverlay(Ctrl_TextOverlay.DUTMAL, node, version);
                overlay.runCharShapeId = charShapeId;
                p.add(overlay);
            }
            break;
        case "hp:switch":
            {
                // hp:case는 특정 기능(예: OOXML 차트)을 아는 프로그램용이고, hp:default는 모르는 프로그램이 대신 그릴 내용
                // (예: 차트의 미리보기 그림이 든 OLE)이다. 기존: 둘 다 건너뛰어 내용이 아무 표시 없이 사라졌다
                NodeList nodeList = node.getChildNodes();
                for (int j=0; j<nodeList.getLength(); j++) {
                    Node child = nodeList.item(j);
                    switch(child.getNodeName()) {
                    case "hp:default":
                        {
                            NodeList defaults = child.getChildNodes();
                            for (int k=0; k<defaults.getLength(); k++) {
                                Node d = defaults.item(k);
                                if (d.getNodeType() == Node.ELEMENT_NODE) {
                                    parseHwpParagraph(d, charShapeId, version, context);
                                }
                            }
                        }
                        break;
                    }
                }
            }
            break;
        case "hp:markpenBegin":     // 형광펜은 다음 글부터 색을 칠한다. 제목 차례 표시는 내용이 아니다
        case "hp:markpenEnd":
            markpenMark(node);
            break;
        case "hp:titleMark":
            break;
        case "hp:insertBegin":
        case "hp:insertEnd":
        case "hp:deleteBegin":
        case "hp:deleteEnd":
            trackMark(node.getNodeName());
            break;
        case "#text":
            break;
        default:
            if (log.isLoggable(Level.FINE)) {
                throw new NotImplementedException("parseHwpPargraph");
            }
            break;
        }
    }

    public static HwpParagraph parse(int tagNum, int level, int size, byte[] buf, int off, int version) throws HwpParseException {
        int offset = off;
        
        HwpParagraph para = new HwpParagraph();
        
        int nchars          = buf[offset+3]<<24&0xFF000000 | buf[offset+2]<<16&0x00FF0000 | buf[offset+1]<<8&0x0000FF00 | buf[offset]&0x000000FF;
        offset += 4;
        if ((nchars&0x80000000)!=0) {
            nchars &= 0x7fffffff;
        }
        int controlMask     = buf[offset+3]<<24&0xFF000000 | buf[offset+2]<<16&0x00FF0000 | buf[offset+1]<<8&0x0000FF00 | buf[offset]&0x000000FF;
        offset += 4;
        para.paraShapeID    = (short) (buf[offset+1]<<8&0xFF00 | buf[offset]&0x00FF);
        offset += 2;
        para.paraStyleID    = (short) (buf[offset++]&0x00FF);
        para.breakType      = buf[offset++];
        short nCharShapeInfo= (short) (buf[offset+1]<<8&0xFF00 | buf[offset]&0x00FF);
        offset += 2;
        short nRangeTags    = (short) (buf[offset+1]<<8&0xFF00 | buf[offset]&0x00FF);
        offset += 2;
        short nLineSeg      = (short) (buf[offset+1]<<8&0xFF00 | buf[offset]&0x00FF);
        offset += 2;
        int paraInstanceID  = buf[offset+3]<<24&0xFF000000 | buf[offset+2]<<16&0x00FF0000 | buf[offset+1]<<8&0x0000FF00 | buf[offset]&0x000000FF;
        offset += 4;
        if (version>=5032 && offset-off<size) {
            short changeTrackingMerge= (short) (buf[offset+1]<<8&0xFF00 | buf[offset]&0x00FF);
            offset += 2;
        }
        log.fine("                                                  "
                +"instance="+String.format("0x%X", paraInstanceID)
                +",문단모양ID="+para.paraShapeID
                +",스타일ID="+para.paraStyleID
                +",단나누기종류="+para.breakType
                +",nchars="+nchars
                +",nLineSeg="+nLineSeg
                +",controlMask="+controlMask
                +",nCharShapeInfo="+nCharShapeInfo
                +",nRangeTags="+nRangeTags
                +",paraInstanceID="+paraInstanceID
                );
        
        if (offset-off-size != 0 && offset-off!=24) {
            log.severe("[TAG]=" + tagNum + ", size=" + size + ", but currentSize=" + (offset-off));
            // throw new HwpParseException();
        }
        
        return para;
    }
	
    public static int parse(HwpParagraph para, int size, byte[] buf, int off, int version) throws HwpParseException {
        int offset = off;
        
        int nchars          = buf[offset+3]<<24&0xFF000000 | buf[offset+2]<<16&0x00FF0000 | buf[offset+1]<<8&0x0000FF00 | buf[offset]&0x000000FF;
        offset += 4;
        if ((nchars&0x80000000)!=0) {
            nchars &= 0x7fffffff;
        }
        int controlMask     = buf[offset+3]<<24&0xFF000000 | buf[offset+2]<<16&0x00FF0000 | buf[offset+1]<<8&0x0000FF00 | buf[offset]&0x000000FF;
        offset += 4;
        para.paraShapeID    = (short) (buf[offset+1]<<8&0xFF00 | buf[offset]&0x00FF);
        offset += 2;
        para.paraStyleID    = (short) (buf[offset++]&0x00FF);
        para.breakType      = buf[offset++];
        short nCharShapeInfo= (short) (buf[offset+1]<<8&0xFF00 | buf[offset]&0x00FF);
        offset += 2;
        short nRangeTags    = (short) (buf[offset+1]<<8&0xFF00 | buf[offset]&0x00FF);
        offset += 2;
        short nLineSegs     = (short) (buf[offset+1]<<8&0xFF00 | buf[offset]&0x00FF);
        offset += 2;
        int paraInstanceID  = buf[offset+3]<<24&0xFF000000 | buf[offset+2]<<16&0x00FF0000 | buf[offset+1]<<8&0x0000FF00 | buf[offset]&0x000000FF;
        offset += 4;
        if (version>=5032 && offset-off<size) {
            short changeTrackingMerge= (short) (buf[offset+1]<<8&0xFF00 | buf[offset]&0x00FF);
            offset += 2;
        }
        log.fine("                                                  "
                +"instance="+String.format("0x%X", paraInstanceID)
                +",문단모양ID="+para.paraShapeID
                +",스타일ID="+para.paraStyleID
                +",단나누기종류="+para.breakType
                +",nchars="+nchars
                +",nLineSeg="+nLineSegs
                +",controlMask="+controlMask
                +",nCharShapeInfo="+nCharShapeInfo
                +",nRangeTags="+nRangeTags
                +",paraInstanceID="+paraInstanceID
                );
        
        if (offset-off-size != 0 && offset-off!=24) {
            log.severe("[PARA] size=" + size + ", but currentSize=" + (offset-off));
            // throw new HwpParseException();
        }
        
        return size;
    }
}
