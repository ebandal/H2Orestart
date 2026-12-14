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

public class ParaText extends Ctrl {
    public String  text;
    public int     startIdx;
    public int     charShapeId;
    public int     trackChange;    // 변경 추적 — 0 없음, 1 넣은 글, 2 지운 글
    public int     markpen = -1;   // 형광펜 색(0xRRGGBB, HWPX) — -1 없음

    public ParaText(String ctrlId, String text, int startIdx) {
        super(ctrlId);
        this.text = text;
        this.startIdx = startIdx;
    }

    public ParaText(String ctrlId, String text, int startIdx, int charShapeId) {
        super(ctrlId);
        this.text = text;
        this.startIdx = startIdx;
        this.charShapeId = charShapeId;
    }

    @Override
    public int getSize() {
        return text==null?0:text.length();
    }

}
