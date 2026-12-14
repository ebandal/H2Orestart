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
package HwpDoc.HwpElement;

import java.util.logging.Logger;

import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import HwpDoc.HwpDocInfo;
import HwpDoc.Exception.HwpParseException;
import HwpDoc.HwpElement.HwpRecordTypes.LineStyle1;
import HwpDoc.HwpElement.HwpRecordTypes.LineStyle2;

public class HwpRecord_CharShape extends HwpRecord {
	private static final Logger log = Logger.getLogger(HwpRecord_CharShape.class.getName());
	private HwpDocInfo	parent;
	
	public String[]		fontName	= new String[Lang.MAX.num];	// 언어별 글꼴명(FaceID에서 유도)	// f#
	public short[]		ratio		= new short[Lang.MAX.num];	// 언어별 장평, 50%~200%		// r#
	public short[]		spacing		= new short[Lang.MAX.num];	// 언어별 자간, -50%~50%		// s#
	public short[]		relSize		= new short[Lang.MAX.num];	// 언어별 상대 크기, 10%~250%	// e#
	public short[]		charOffset	= new short[Lang.MAX.num];	// 언어별 글자 위치, -100%~100%	// o#
	public int			height;									// 기준 크기, 0pt~4096pt		// he
	
	// public int		attribute;								// 속성
	public boolean 		italic;									// 기울임 여부					// it
	public boolean 		bold;									// 진하게 여부					// bo
	public Underline	underline;								// 밑줄 종류					// ut
	public LineStyle1	underlineShape;							// 밑줄 모양					// us
	public int			underlineColor;							// 밑줄 색
	public Outline		outline;								// 외곽선종류					// 
	public Shadow		shadow;									// 그림자 종류					// 
	public boolean		emboss;									// 양각 여부					// em?
	public boolean 		engrave;								// 음각 여부					// en?
	public boolean		superScript;							// 위 첨자 여부					// su?
	public boolean		subScript;								// 아래 첨자 여부				// sb?
	public byte			strikeOut;								// 취소선 여부
	public Accent		symMark;								// 강조점 종류
	public boolean		useFontSpace;							// 글꼴에 어울리는 빈칸 사용 여부		// uf?
	public LineStyle2	strikeOutShape;							// 취소선 모양
	public boolean		useKerning;								// kerning여부				// uk?
	
	public byte			shadowOffsetX;							// 그림자 간격, -100%~100%
    public byte         shadowOffsetY;                          // 그림자 간격, -100%~100%
	public int			textColor;								// 글자 색						// 
	public int			shadeColor;								// 음영 색
	public int			shadowColor;							// 그림자 색
	public short		borderFillIDRef;						// 글자 테두리/배경 ID(CharShapeBorderFill ID) 참조 값
	public int			strikeOutColor;							// 취소선 색
	
	public double		lineSpaceAlpha = 0.87;					// 한컴 vs. 리브레오피스 폰트에 따른 행간거리 보정 값. 디폴트 0.87
	public String[]		origFontName;							// 대체폰트로 바뀐 경우 원래 언어별 글꼴명. 대체되지 않았으면 null
	
	HwpRecord_CharShape(int tagNum, int level, int size) {
		super(tagNum, level, size);
	}
	
	public HwpRecord_CharShape(HwpDocInfo docInfo, int tagNum, int level, int size, byte[] buf, int off, int version) throws HwpParseException {
		this(tagNum, level, size);
		this.parent = docInfo;

		int offset = off;
		for (int i=0; i < Lang.MAX.num; i++) {
			short fontID 	= (short) (buf[offset+1]<<8&0xFF00 | buf[offset]&0x00FF);
			fontName[i] 	= parent.getFaceName(i, fontID);
			offset += 2;
		}
		for (int i=0; i < Lang.MAX.num; i++) {
			ratio[i] 	= (short) (buf[offset++] & 0x00FF);
		}
		for (int i=0; i < Lang.MAX.num; i++) {
			spacing[i] 	= (byte) (buf[offset++] & 0x00FF);
		}
		for (int i=0; i < Lang.MAX.num; i++) {
			relSize[i] 	= (short) (buf[offset++] & 0x00FF);
		}
		for (int i=0; i < Lang.MAX.num; i++) {
			charOffset[i] = (byte) (buf[offset++] & 0x00FF);
		}
		
		
		height			= buf[offset+3]<<24&0xFF000000 | buf[offset+2]<<16&0x00FF0000 | buf[offset+1]<<8&0x0000FF00 | buf[offset]&0x000000FF;
		offset += 4;
		int attrBits	= buf[offset+3]<<24&0xFF000000 | buf[offset+2]<<16&0x00FF0000 | buf[offset+1]<<8&0x0000FF00 | buf[offset]&0x000000FF;
		offset += 4;

		// Attributes
		italic			= (attrBits&0x01)==0x01?true:false;
		bold			= (attrBits&0x02)==0x02?true:false;
		underline   	= Underline.from((attrBits>>>2)&0x03);
		underlineShape 	= LineStyle1.from((attrBits>>>4)&0x0F);
		outline			= Outline.from((attrBits>>>8)&0x7);
		shadow			= Shadow.from((attrBits>>11)&0x03);
		emboss			= (attrBits&0x2000)==0x2000?true:false;
		engrave			= (attrBits&0x4000)==0x4000?true:false;
		superScript		= (attrBits&0x8000)==0x8000?true:false;
		subScript		= (attrBits&0x10000)==0x10000?true:false;	// bit 16 (기존: 0xF000 으로 비교해 아래 첨자를 읽지 못했음)
		strikeOut		= (byte) ((attrBits>>>18)&0x07);
		symMark			= Accent.from((attrBits>>>21)&0x0F);
		useFontSpace	= (attrBits&0x2000000)==0x2000000?true:false;
		strikeOutShape	= LineStyle2.from((attrBits>>>26)&0x0F);
		useKerning		= (attrBits&0x40000000)==0x40000000?true:false;
		if (underline==Underline.CENTER) {
		    // 밑줄 종류 2(글자 중간)는 명세에 없는 값. 한글은 이를 밑줄 없음 + 취소선으로 해석하고,
		    // 취소선 모양은 밑줄 모양 비트를 쓴다 (HWP->HWPX 변환 쌍에서 확인).
		    // 밑줄 모양이 3D 계열이면 한글은 취소선 모양을 "3D" 로 저장하며 취소선을 그리지 않는다.
		    underline = Underline.NONE;
		    if (strikeOut!=0 && strikeOutShape==LineStyle2.NONE) {
		        switch(underlineShape) {
		        case THICK_3D:
		        case THICK_3D_REVERS_LI:
		        case SOLID_3D:
		        case SOLID_3D_REVERS_LI:
		            strikeOut = 0;
		            underlineShape = LineStyle1.SOLID;     // 한글이 HWPX 에 쓰는 값
		            break;
		        case WAVE:
		        case DOUBLE_WAVE:
		            strikeOutShape = LineStyle2.SOLID;     // 취소선에는 물결 모양이 없다
		            break;
		        default:
		            strikeOutShape = LineStyle2.valueOf(underlineShape.name());  // 같은 이름 (SOLID ~ SLIM_THICK_SLIM)
		            break;
		        }
		    }
		}
		// Attributes
		
		shadowOffsetX	= buf[offset++];
        shadowOffsetY   = buf[offset++];
        textColor       = buf[offset+3]<<24&0xFF000000 | buf[offset]<<16&0x00FF0000 | buf[offset+1]<<8&0x0000FF00 | buf[offset+2]&0x000000FF;
		offset += 4;
        underlineColor  = buf[offset+3]<<24&0xFF000000 | buf[offset]<<16&0x00FF0000 | buf[offset+1]<<8&0x0000FF00 | buf[offset+2]&0x000000FF;
		offset += 4;
        shadeColor      = buf[offset+3]<<24&0xFF000000 | buf[offset]<<16&0x00FF0000 | buf[offset+1]<<8&0x0000FF00 | buf[offset+2]&0x000000FF;
		offset += 4;
        shadowColor     = buf[offset+3]<<24&0xFF000000 | buf[offset]<<16&0x00FF0000 | buf[offset+1]<<8&0x0000FF00 | buf[offset+2]&0x000000FF;
		offset += 4;
		if (offset-off < size) {
		    borderFillIDRef	= (short) (buf[offset+1]<<8&0xFF00 | buf[offset]&0x00FF);
			offset += 2;
		}
		if (version > 5030 && offset-off < size) {
            strikeOutColor  = buf[offset+3]<<24&0xFF000000 | buf[offset]<<16&0x00FF0000 | buf[offset+1]<<8&0x0000FF00 | buf[offset+2]&0x000000FF;
			offset += 4;
		}
		
		log.fine("                                                  "
				+"ID="+(parent.charShapeList.size())
				+",폰트명[0]="+fontName[0]
				+",장평="+ratio[0]+"%"
				+",자간="+spacing[0]+"%"
				+",크기="+relSize[0]+"%"
				+",위치="+charOffset[0]+"%"
				+",크기="+height+"pt"
				+",기울임="+(italic?"Y":"N")
				+",진하게="+(bold?"Y":"N")
				+",밑줄="+(underline==null?"???":underline.toString())
				+",외곽선="+(outline==null?"???":outline.toString())
				+",그림자="+(shadow==null?"???":shadow.toString())
				+",글자색="+String.format("%06X", textColor)
				+",음영색="+String.format("%06X", shadeColor)
				+",테두리ID="+borderFillIDRef
				+(borderFillIDRef>0?",테두리=("+(((HwpRecord_BorderFill) (parent.borderFillList.get(borderFillIDRef-1))).left.style):"")
				+(borderFillIDRef>0?","+(((HwpRecord_BorderFill) (parent.borderFillList.get(borderFillIDRef-1))).right.style):"")
				+(borderFillIDRef>0?","+(((HwpRecord_BorderFill) (parent.borderFillList.get(borderFillIDRef-1))).top.style):"")
				+(borderFillIDRef>0?","+(((HwpRecord_BorderFill) (parent.borderFillList.get(borderFillIDRef-1))).bottom.style):"")+")"
		 	);
		
		if (offset-off-size != 0 && offset-off-size+1 != 0) {
			log.fine("[TAG]=" + tagNum + ", size=" + size + ", but currentSize=" + (offset-off));
			dump(buf, off, size);
			// throw new HwpParseException();
		}
	}

	public HwpRecord_CharShape(HwpDocInfo docInfo, Node node, int version) {
        super(HwpTag.HWPTAG_CHAR_SHAPE, 0, 0);
        this.parent = docInfo;
        
        NamedNodeMap attributes = node.getAttributes();
        
        // 초기값. 속성이 없을 경우, null 방지
        underline       = Underline.NONE;
        underlineShape  = LineStyle1.DASH;
        outline         = Outline.NONE;
        shadow          = Shadow.NONE;
        symMark         = Accent.NONE;
        strikeOutShape  = LineStyle2.NONE;
        
        // id값은 처리하지 않는다. List<HwpRecord_CharShape>에 순차적으로 추가한다.
        // String id = attributes.getNamedItem("height").getNodeValue();
        
        height = 1000;
        String numStr = attributes.getNamedItem("height").getNodeValue();
        height = Integer.parseInt(numStr);
        
        textColor = 0x000000; 
        numStr = attributes.getNamedItem("textColor").getNodeValue();
        if (!numStr.equals("none")) {
            numStr = numStr.replaceAll("#", "");
            textColor = (int) Long.parseLong(numStr, 16);      // RGBColor (0xRRGGBB) 값으로 저장
        }

        shadeColor = 0xFFFFFFFF;
        if (attributes.getNamedItem("shadeColor") != null) {
            numStr = attributes.getNamedItem("shadeColor").getNodeValue();
            if (!numStr.equals("none")) {
                numStr = numStr.replaceAll("#", "");
                shadeColor = (int) Long.parseLong(numStr, 16);      // RGBColor (0xRRGGBB) 값으로 저장
            }
        }
        
        useFontSpace = false;
        switch(attributes.getNamedItem("useFontSpace").getNodeValue()) {
        case "0":
            useFontSpace = false;   break;
        case "1":
            useFontSpace = true;    break;
        }

        useKerning = false;
        switch(attributes.getNamedItem("useKerning").getNodeValue()) {
        case "0":
            useKerning = false;   break;
        case "1":
            useKerning = true;    break;
        }
        
        switch(attributes.getNamedItem("symMark").getNodeValue()) {
        case "NONE":
            symMark = Accent.NONE;      break;
        case "DOT_ABOVE":
            symMark = Accent.DOT;       break;
        case "RING_ABOVE":
            symMark = Accent.RING;     break;
        case "TILDE":
            symMark = Accent.TILDE;     break;
        case "CARON":
        case "SIDE":
        case "COLON":
        case "GRAVE_ACCENT":
        case "ACUTE_ACCENT":
        case "CIRCUMFLEX":
        case "MACRON":
        case "HOOK_ABOVE":
        case "DOT_BELOW":
        default:
            symMark = Accent.NONE;
        }
        
        numStr = attributes.getNamedItem("borderFillIDRef").getNodeValue();
        borderFillIDRef = (short)Integer.parseInt(numStr);
        
        NodeList nodeList = node.getChildNodes();
        for (int i=0; i<nodeList.getLength(); i++) {
            Node child = nodeList.item(i);
            
            switch(child.getNodeName()) {
            case "hh:fontRef":
                {
                    NamedNodeMap childAttrs = child.getAttributes();
                    numStr = childAttrs.getNamedItem("hangul").getNodeValue();
                    short fontID = (short)Integer.parseInt(numStr);
                    fontName[Lang.HANGUL.num]     = parent.getFaceName(Lang.HANGUL.num, fontID);
                    numStr = childAttrs.getNamedItem("latin").getNodeValue();
                    fontID = (short)Integer.parseInt(numStr);
                    fontName[Lang.LATIN.num]     = parent.getFaceName(Lang.LATIN.num, fontID);
                    numStr = childAttrs.getNamedItem("hanja").getNodeValue();
                    fontID = (short)Integer.parseInt(numStr);
                    fontName[Lang.HANJA.num]     = parent.getFaceName(Lang.HANJA.num, fontID);
                    numStr = childAttrs.getNamedItem("japanese").getNodeValue();
                    fontID = (short)Integer.parseInt(numStr);
                    fontName[Lang.JAPANESE.num]     = parent.getFaceName(Lang.JAPANESE.num, fontID);
                    numStr = childAttrs.getNamedItem("other").getNodeValue();
                    fontID = (short)Integer.parseInt(numStr);
                    fontName[Lang.OTHER.num]     = parent.getFaceName(Lang.OTHER.num, fontID);
                    numStr = childAttrs.getNamedItem("symbol").getNodeValue();
                    fontID = (short)Integer.parseInt(numStr);
                    fontName[Lang.SYMBOL.num]     = parent.getFaceName(Lang.SYMBOL.num, fontID);
                    numStr = childAttrs.getNamedItem("user").getNodeValue();
                    fontID = (short)Integer.parseInt(numStr);
                    fontName[Lang.USER.num]     = parent.getFaceName(Lang.USER.num, fontID);
                }
                break;
            case "hh:ratio":
                {
                    ratio[Lang.HANGUL.num] = 100;   ratio[Lang.LATIN.num] = 100;
                    ratio[Lang.HANJA.num] = 100;    ratio[Lang.JAPANESE.num] = 100;
                    ratio[Lang.OTHER.num] = 100;    ratio[Lang.SYMBOL.num] = 100;   ratio[Lang.USER.num] = 100;
                    NamedNodeMap childAttrs = child.getAttributes();
                    numStr = childAttrs.getNamedItem("hangul").getNodeValue();
                    ratio[Lang.HANGUL.num]      = (short) Integer.parseInt(numStr);
                    numStr = childAttrs.getNamedItem("latin").getNodeValue();
                    ratio[Lang.LATIN.num]       = (short) Integer.parseInt(numStr);
                    numStr = childAttrs.getNamedItem("hanja").getNodeValue();
                    ratio[Lang.HANJA.num]       = (short) Integer.parseInt(numStr);
                    numStr = childAttrs.getNamedItem("japanese").getNodeValue();
                    ratio[Lang.JAPANESE.num]    = (short) Integer.parseInt(numStr);
                    numStr = childAttrs.getNamedItem("other").getNodeValue();
                    ratio[Lang.OTHER.num]       = (short) Integer.parseInt(numStr);
                    numStr = childAttrs.getNamedItem("symbol").getNodeValue();
                    ratio[Lang.SYMBOL.num]      = (short) Integer.parseInt(numStr);
                    numStr = childAttrs.getNamedItem("user").getNodeValue();
                    ratio[Lang.USER.num]        = (short) Integer.parseInt(numStr);
                }
                break;
            case "hh:spacing":
                {
                    NamedNodeMap childAttrs = child.getAttributes();
                    numStr = childAttrs.getNamedItem("hangul").getNodeValue();
                    spacing[Lang.HANGUL.num]      = (short) Integer.parseInt(numStr);
                    numStr = childAttrs.getNamedItem("latin").getNodeValue();
                    spacing[Lang.LATIN.num]       = (short) Integer.parseInt(numStr);
                    numStr = childAttrs.getNamedItem("hanja").getNodeValue();
                    spacing[Lang.HANJA.num]       = (short) Integer.parseInt(numStr);
                    numStr = childAttrs.getNamedItem("japanese").getNodeValue();
                    spacing[Lang.JAPANESE.num]    = (short) Integer.parseInt(numStr);
                    numStr = childAttrs.getNamedItem("other").getNodeValue();
                    spacing[Lang.OTHER.num]       = (short) Integer.parseInt(numStr);
                    numStr = childAttrs.getNamedItem("symbol").getNodeValue();
                    spacing[Lang.SYMBOL.num]      = (short) Integer.parseInt(numStr);
                    numStr = childAttrs.getNamedItem("user").getNodeValue();
                    spacing[Lang.USER.num]        = (short) Integer.parseInt(numStr);
                }
                break;
            case "hh:relSz":
                {
                    relSize[Lang.HANGUL.num] = 100;   relSize[Lang.LATIN.num] = 100;
                    relSize[Lang.HANJA.num] = 100;    relSize[Lang.JAPANESE.num] = 100;
                    relSize[Lang.OTHER.num] = 100;    relSize[Lang.SYMBOL.num] = 100;   relSize[Lang.USER.num] = 100;
                    NamedNodeMap childAttrs = child.getAttributes();
                    numStr = childAttrs.getNamedItem("hangul").getNodeValue();
                    relSize[Lang.HANGUL.num]      = (short) Integer.parseInt(numStr);
                    numStr = childAttrs.getNamedItem("latin").getNodeValue();
                    relSize[Lang.LATIN.num]       = (short) Integer.parseInt(numStr);
                    numStr = childAttrs.getNamedItem("hanja").getNodeValue();
                    relSize[Lang.HANJA.num]       = (short) Integer.parseInt(numStr);
                    numStr = childAttrs.getNamedItem("japanese").getNodeValue();
                    relSize[Lang.JAPANESE.num]    = (short) Integer.parseInt(numStr);
                    numStr = childAttrs.getNamedItem("other").getNodeValue();
                    relSize[Lang.OTHER.num]       = (short) Integer.parseInt(numStr);
                    numStr = childAttrs.getNamedItem("symbol").getNodeValue();
                    relSize[Lang.SYMBOL.num]      = (short) Integer.parseInt(numStr);
                    numStr = childAttrs.getNamedItem("user").getNodeValue();
                    relSize[Lang.USER.num]        = (short) Integer.parseInt(numStr);
                }
                break;
            case "hh:offset":
                {
                    NamedNodeMap childAttrs = child.getAttributes();
                    numStr = childAttrs.getNamedItem("hangul").getNodeValue();
                    charOffset[Lang.HANGUL.num]      = (short) Integer.parseInt(numStr);
                    numStr = childAttrs.getNamedItem("latin").getNodeValue();
                    charOffset[Lang.LATIN.num]       = (short) Integer.parseInt(numStr);
                    numStr = childAttrs.getNamedItem("hanja").getNodeValue();
                    charOffset[Lang.HANJA.num]       = (short) Integer.parseInt(numStr);
                    numStr = childAttrs.getNamedItem("japanese").getNodeValue();
                    charOffset[Lang.JAPANESE.num]    = (short) Integer.parseInt(numStr);
                    numStr = childAttrs.getNamedItem("other").getNodeValue();
                    charOffset[Lang.OTHER.num]       = (short) Integer.parseInt(numStr);
                    numStr = childAttrs.getNamedItem("symbol").getNodeValue();
                    charOffset[Lang.SYMBOL.num]      = (short) Integer.parseInt(numStr);
                    numStr = childAttrs.getNamedItem("user").getNodeValue();
                    charOffset[Lang.USER.num]        = (short) Integer.parseInt(numStr);
                }
                break;
            case "hh:underline":
                {
                    NamedNodeMap childAttrs = child.getAttributes();
                    underline = Underline.valueOf(childAttrs.getNamedItem("type").getNodeValue());
                    
                    underlineShape = LineStyle1.fromXml(childAttrs.getNamedItem("shape").getNodeValue());
                    
                    numStr = childAttrs.getNamedItem("color").getNodeValue().replaceAll("#", "");
                    if (!numStr.equals("none")) {
                    	underlineColor = (int) Long.parseLong(numStr, 16);     // RGBColor (0xRRGGBB)
                    }
                }
                break;
            case "hh:strikeout":
                {
                    NamedNodeMap childAttrs = child.getAttributes();
                    // shape 는 OWPML 에서 선택 속성이다. 한컴 밖의 도구가 쓴 파일에는 없는 경우가 있으므로 없으면 취소선 없음
                    Node shapeAttr = childAttrs.getNamedItem("shape");
                    String shape = (shapeAttr == null) ? "NONE" : shapeAttr.getNodeValue();
                    switch(shape) {
                    case "NONE":
                   	case "3D":      // 한글이 취소선 없음을 "3D" 로 저장하는 경우가 많다
                   	    strikeOut = 0;
                   		strikeOutShape = LineStyle2.NONE; 	break;
                   	default:
                   	    strikeOut = 1;
                   	    try {
                   	        strikeOutShape = LineStyle2.fromXml(shape);
                   	    } catch (IllegalArgumentException e) {
                   	        log.fine("Not Implemented strikeout shape:" + shape);
                   	        strikeOutShape = LineStyle2.SOLID;
                   	    }
                   	    break;
                    }
                    
                    Node colorNode = childAttrs.getNamedItem("color");
                    if (colorNode != null && !colorNode.getNodeValue().equals("none")) {
                        strikeOutColor = (int) Long.parseLong(colorNode.getNodeValue().replaceAll("#", ""), 16);   // RGBColor (0xRRGGBB)
                    }
                }
                break;
            case "hh:outline":
                {
                    NamedNodeMap childAttrs = child.getAttributes();
                    outline = Outline.valueOf(childAttrs.getNamedItem("type").getNodeValue());
                }
                break;
            case "hh:shadow":
                {
                    NamedNodeMap childAttrs = child.getAttributes();
                    switch(childAttrs.getNamedItem("type").getNodeValue()) {
                    case "NONE":
                        shadow = Shadow.NONE;       break;
                    case "DROP":
                        shadow = Shadow.DISCRETE;   break;
                    case "CONTINUOUS":
                        shadow = Shadow.CONTINUOUS; break;
                    }
                    numStr = childAttrs.getNamedItem("color").getNodeValue().replaceAll("#", "");
                    if (!numStr.equals("none")) {
                    	shadowColor = (int)Integer.parseInt(numStr, 16);
                    }
                    numStr = childAttrs.getNamedItem("offsetX").getNodeValue();
                    shadowOffsetX = (byte)Integer.parseInt(numStr);

                    numStr = childAttrs.getNamedItem("offsetY").getNodeValue();
                    shadowOffsetY = (byte)Integer.parseInt(numStr);
                    
                    // numStr = childAttrs.getNamedItem("alpha").getNodeValue();
                    // shadowOffsetY = (byte)Integer.parseInt(numStr);
                }
                break;
            case "hh:italic":
                italic = true;
                break;
            case "hh:bold":
                bold = true;
                break;
            case "hh:emboss":
                emboss = true;
                break; 
            case "hh:engrave":
                engrave = true;
                break;
            case "hh:supscript":
                superScript = true;
                break;
            case "hh:subscript":
                subScript = true;
                break;
            }
        }
    }

	public static HwpRecord_CharShape clone(HwpRecord_CharShape source) {
		HwpRecord_CharShape cloned = new HwpRecord_CharShape(source.tag.ordinal(), source.level, source.size);
		
		cloned.fontName        = new String[source.fontName.length];
		System.arraycopy(source.fontName, 0, cloned.fontName, 0, source.fontName.length);
		cloned.ratio           = new short[source.ratio.length];
		System.arraycopy(source.ratio, 0, cloned.ratio, 0, source.ratio.length);
		cloned.spacing         = new short[source.spacing.length];
		System.arraycopy(source.spacing, 0, cloned.spacing, 0, source.spacing.length);
		cloned.relSize         = new short[source.relSize.length];
		System.arraycopy(source.relSize, 0, cloned.relSize, 0, source.relSize.length);
		cloned.charOffset      = new short[source.charOffset.length];
		System.arraycopy(source.charOffset, 0, cloned.charOffset, 0, source.charOffset.length);
		cloned.height          = source.height;
		cloned.italic          = source.italic;
		cloned.bold            = source.bold;
		cloned.underline       = source.underline;
		cloned.underlineShape  = source.underlineShape;
		cloned.underlineColor  = source.underlineColor;
		cloned.outline         = source.outline; 
		cloned.shadow          = source.shadow;
		cloned.emboss          = source.emboss;
		cloned.engrave         = source.engrave;
		cloned.superScript     = source.superScript;
		cloned.subScript       = source.subScript;
		cloned.strikeOut       = source.strikeOut;
		cloned.symMark         = source.symMark;
		cloned.useFontSpace    = source.useFontSpace;
		cloned.strikeOutShape  = source.strikeOutShape;
		cloned.useKerning      = source.useKerning;
		cloned.shadowOffsetX   = source.shadowOffsetX;
		cloned.shadowOffsetY   = source.shadowOffsetY;
		cloned.textColor       = source.textColor;
		cloned.shadeColor      = source.shadeColor;
		cloned.shadowColor     = source.shadowColor;
		cloned.borderFillIDRef = source.borderFillIDRef;
		cloned.strikeOutColor  = source.strikeOutColor;
		cloned.origFontName    = source.origFontName;

		return cloned;
	}
	
    public static enum Lang {
		HANGUL		(0x0),
		LATIN		(0x1),
		HANJA		(0x2),
		JAPANESE	(0x3),
		OTHER		(0x4),
		SYMBOL		(0x5),
		USER		(0x6),
		MAX			(0x7);
		
		private int num;
	    private Lang(int num) { 
	    	this.num = num;
	    }
	    public static Lang from(int num) {
	    	for (Lang langNum: values()) {
	    		if (langNum.num == num)
	    			return langNum;
	    	}
	    	return HANGUL;
	    }
	}

	public static enum Underline {
		NONE		(0x0),	// 없음
		BOTTOM		(0x1),	// 글자 아래
		CENTER		(0x2),	// 글자 중간
		TOP			(0x3);	// 글자 위
		
		private int num;
	    private Underline(int num) { 
	    	this.num = num;
	    }
	    public static Underline from(int num) {
	    	for (Underline underline: values()) {
	    		if (underline.num == num)
	    			return underline;
	    	}
	    	return NONE;
	    }
	}

	public static enum Outline {
		NONE		(0x0),	// 없음
		SOLID		(0x1),	// 실선
		DOTTED		(0x2),	// 점선
		BOLD		(0x3),	// 굵은 실선(두꺼운 선)
		DASHED		(0x4),	// 파선(긴 점선)
		DASH_DOT	(0x5),	// 일점쇄선(-.-.-.-)
		DASH_2DOT	(0x6);	// 이점쇄선(-..-..-)
		
		private int num;
	    private Outline(int num) { 
	    	this.num = num;
	    }
	    public static Outline from(int num) {
	    	for (Outline outline: values()) {
	    		if (outline.num == num)
	    			return outline;
	    	}
	    	return NONE;
	    }
	}
	
	public static enum Shadow {
		NONE		(0x0),	// 없음
		DISCRETE	(0x1),	// 비연속 -> 나중에 DROP으로 바꾸자.
		CONTINUOUS	(0x2);	// 연속
		
		private int num;
	    private Shadow(int num) { 
	    	this.num = num;
	    }
	    public static Shadow from(int num) {
	    	for (Shadow shadow: values()) {
	    		if (shadow.num == num)
	    			return shadow;
	    	}
	    	return NONE;
	    }
	}

	public static enum Accent {
		NONE		(0x0),	// 없음
		DOT			(0x1),	// 검정 동그라미 강조점
		RING		(0x2),	// 속 빈 동그라미 강조점
		CARON		(0x3),	// V
		TILDE		(0x4),	// ~
		ARAEA		(0x5),	// ㆍ
		TWOARAEA	(0x6);	// :
		
		private int num;
	    private Accent(int num) { 
	    	this.num = num;
	    }
	    public static Accent from(int num) {
	    	for (Accent accent: values()) {
	    		if (accent.num == num)
	    			return accent;
	    	}
	    	return NONE;
	    }
	}
	


}
