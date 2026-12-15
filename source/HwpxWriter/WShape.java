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

/**
 * 그리기 개체: 그림(hp:pic) 또는 글상자(글이 든 사각형, hp:rect + hp:drawText).
 * 크기/위치 단위는 HWPUNIT.
 */
public class WShape {
    /** 그림, 글상자, 선, 사각형(글 없음), 타원, 호, 다각형, 곡선 */
    public enum Kind { PICTURE, TEXTBOX, LINE, RECT, ELLIPSE, ARC, POLYGON, CURVE, TEXTART }

    public final Kind kind;
    public int width;
    public int height;

    /** 글자처럼 취급 */
    public boolean treatAsChar;
    /** PAPER, PAGE, PARA */
    public String vertRelTo = "PARA";
    /** PAPER, PAGE, COLUMN, PARA */
    public String horzRelTo = "PARA";
    /** TOP, CENTER, BOTTOM */
    public String vertAlign = "TOP";
    /** LEFT, CENTER, RIGHT */
    public String horzAlign = "LEFT";
    public int vertOffset;
    public int horzOffset;
    /** 위치가 정렬(위/가운데/왼쪽...)이 아니라 기준에서의 거리로 정해졌는가 (내보내기에서만 쓴다) */
    public boolean vertByOffset;
    public boolean horzByOffset;
    /** SQUARE, TOP_AND_BOTTOM, BEHIND_TEXT, IN_FRONT_OF_TEXT */
    public String textWrap = "TOP_AND_BOTTOM";
    /** BOTH_SIDES, LEFT_ONLY, RIGHT_ONLY, LARGEST_ONLY */
    public String textFlow = "BOTH_SIDES";
    public int zOrder;
    /** 바탕쪽 개체 (가져오기가 머리말에 넣은 것). 머리말이 아니라 바탕쪽에 쓴다 */
    public boolean masterPage;
    /** 사각형 모서리 곡률(%) */
    public int ratio;

    // 그림
    /** content.hpf 의 항목 id (예: image1) */
    public String binItemId;
    /** 원본 그림 크기 (HWPUNIT) */
    public int imgWidth;
    public int imgHeight;
    /** 자르기: 원본 그림 크기(imgWidth/imgHeight) 기준의 보이는 사각형. clipRight < 0 이면 자르지 않음 (전체) */
    public int clipLeft, clipTop, clipRight = -1, clipBottom = -1;

    // 글상자
    /** 테두리 선: NONE 이면 선 없음 */
    public String lineStyle = "NONE";
    public int lineColor;
    public int lineWidth;
    /** 채우기 색. null 이면 채우지 않음 */
    public Integer fillColor;

    /** 글맵시: 내용(줄 바꿈은 \n), 글꼴, 모양 정보 (가져오기가 남긴 값, 없으면 한글 기본값) */
    public String artText = "";
    public String artFontName = "함초롬바탕";
    public String artFontStyle = "REGULAR";
    public String artFontType = "TTF";
    public String artTextShape = "WAVE1";
    public int artLineSpacing = 120;
    public int artCharSpacing = 100;
    public String artAlign = "LEFT";
    /** 글맵시 기준 크기(orgSz). 한글은 글자 모양을 이 크기로 만들고 배율(scaMatrix)로 늘린다. 한글이 새로 만드는 글맵시는 50 mm 정사각형 */
    public int artOrgWidth = 14173;
    public int artOrgHeight = 14173;
    /** 그러데이션 채우기 종류 (LINEAR, RADIAL, CONICAL, SQUARE). null 이면 그러데이션이 아님 */
    public String gradType;
    /** 기울임(도), 가로/세로 중심, 번짐 정도 */
    public int gradAngle, gradCenterX, gradCenterY, gradStep;
    /** 시작 색, 끝 색 */
    public final int[] gradColors = new int[2];
    /** 글과 테두리 사이 (왼쪽, 오른쪽, 위, 아래) */
    public final int[] textMargin = { 283, 283, 283, 283 };
    /** 글 세로 정렬: TOP, CENTER, BOTTOM */
    public String textVertAlign = "TOP";
    public final List<WParagraph> paragraphs = new ArrayList<WParagraph>();

    // 캡션 (개체 아래)
    /** 캡션 문단. 비어 있으면 캡션 없음 */
    public final List<WParagraph> captionParagraphs = new ArrayList<WParagraph>();
    /** 개체와 캡션 사이 간격 (HWPUNIT) */
    public int captionGap = 850;

    // 선
    /** 선이 오른쪽에서 왼쪽으로 / 아래에서 위로 그어졌는가 (시작점과 끝점의 방향) */
    public boolean lineReverseX, lineReverseY;

    // 다각형, 곡선
    /** 꼭짓점(다각형) 또는 곡선이 지나는 점. 개체 왼쪽 위 기준 (HWPUNIT) */
    public final List<int[]> points = new ArrayList<int[]>();

    // 호
    /** NORMAL(호), PIE(부채꼴), CHORD(활) */
    public String arcType = "NORMAL";
    /** 중심, 제1축(시작), 제2축(끝) 좌표 */
    public final int[] arcCenter = new int[2];
    public final int[] arcAxis1 = new int[2];
    public final int[] arcAxis2 = new int[2];

    public WShape(Kind kind) {
        this.kind = kind;
    }
}
