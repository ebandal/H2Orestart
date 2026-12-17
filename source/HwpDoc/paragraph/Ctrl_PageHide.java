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

import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

import HwpDoc.IContext;

/**
 * 감추기 (명세 표 147, HWPX hp:pageHiding). 이 조판부호가 있는 쪽에서만 머리말/꼬리말/바탕쪽/테두리/배경/쪽 번호를 감춘다.
 */
public class Ctrl_PageHide extends Ctrl {
    public static final int HEADER      = 0x01;
    public static final int FOOTER      = 0x02;
    public static final int MASTER_PAGE = 0x04;
    public static final int BORDER      = 0x08;
    public static final int FILL        = 0x10;
    public static final int PAGE_NUM    = 0x20;

    private int size;
    /** 감출 것 (위 비트들) */
    public int hide;

    public Ctrl_PageHide(String ctrlId) {
        super(ctrlId);
    }

    public Ctrl_PageHide(String ctrlId, int size, byte[] buf, int off, int version) {
        super(ctrlId);
        if (size >= 4) {
            hide = (buf[off+3]<<24&0xFF000000 | buf[off+2]<<16&0x00FF0000 | buf[off+1]<<8&0x0000FF00 | buf[off]&0x000000FF) & 0x3F;
        }
        this.size = size;
        this.fullfilled = true;
    }

    public Ctrl_PageHide(String ctrlId, Node node, int version, IContext context) {
        super(ctrlId);
        NamedNodeMap attrs = node.getAttributes();
        String[] names = { "hideHeader", "hideFooter", "hideMasterPage", "hideBorder", "hideFill", "hidePageNum" };
        for (int i = 0; i < names.length; i++) {
            Node a = attrs.getNamedItem(names[i]);
            if (a != null && "1".equals(a.getNodeValue())) {
                hide |= 1 << i;
            }
        }
        this.fullfilled = true;
    }

    @Override
    public int getSize() {
        return size;
    }

    public String toString() {
        return "CTRL(" + ctrlId + ")=감추기:" + Integer.toHexString(hide);
    }
}
