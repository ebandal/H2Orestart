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
package soffice;

import java.io.IOException;
import java.util.*;
import java.util.function.Function;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import com.sun.star.uno.*;
import com.sun.star.uno.Exception;

import HwpDoc.Exception.HwpParseException;
import HwpDoc.HwpElement.HwpRecord_BorderFill;
import HwpDoc.HwpElement.HwpRecord_CharShape;
import HwpDoc.HwpElement.HwpRecord_ParaShape;
import HwpDoc.HwpElement.HwpRecord_Style;
import HwpDoc.paragraph.Ctrl;
import HwpDoc.paragraph.Ctrl_AutoNumber;
import HwpDoc.paragraph.Ctrl_Character;
import HwpDoc.paragraph.Ctrl_ShapePic;
import HwpDoc.paragraph.Ctrl_Table;
import HwpDoc.paragraph.HwpParagraph;
import HwpDoc.paragraph.ParaText;
import HwpDoc.paragraph.TblCell;
import soffice.HwpCallback.TableFrame;

import com.sun.star.lang.*;
import com.sun.star.lang.IllegalArgumentException;
import com.sun.star.lib.uno.adapter.ByteArrayToXInputStreamAdapter;
import com.sun.star.style.GraphicLocation;
import com.sun.star.table.BorderLine2;
import com.sun.star.table.BorderLineStyle;
import com.sun.star.table.TableBorder;
import com.sun.star.table.XCell;
import com.sun.star.table.XTableRows;
import com.sun.star.awt.Size;
import com.sun.star.beans.PropertyValue;
import com.sun.star.beans.PropertyVetoException;
import com.sun.star.beans.UnknownPropertyException;
import com.sun.star.beans.XPropertySet;
import com.sun.star.drawing.TextVerticalAdjust;
import com.sun.star.drawing.XShape;
import com.sun.star.graphic.XGraphic;
import com.sun.star.graphic.XGraphicProvider;
import com.sun.star.text.*;

public class ConvTable {
    private static final Logger log = Logger.getLogger(ConvTable.class.getName());

    private static int autoNum = 0;

    public static void reset(WriterContext wContext) {
        autoNum = 0;
    }

    public static void endParagraph(XTextCursor cursor) {
        append(cursor, ControlCharacter.PARAGRAPH_BREAK);
    }

    public static void appendPara(XTextCursor cursor, String text) {
        append(cursor, text);
        append(cursor, ControlCharacter.PARAGRAPH_BREAK);
    }

    public static void append(XTextCursor cursor, String text) {
        cursor.setString(text);
        cursor.gotoEnd(false);
    }

    public static void append(XTextCursor cursor, short ctrlChar) {
        XText xText = cursor.getText();
        xText.insertControlCharacter(cursor, ctrlChar, false);
    }

    /**
     * 구분선 위치를 정한다. LibreOffice 는 위치를 내부 단위(twip)로 바꿔 저장해서 넣은 값과 읽은 값이 다르고, 좁은 표는
     * 나타낼 수 없는 위치도 있다. 목표 위치 주변 값(-3..+3)을 넣어 읽어 보고, 읽은 위치를 1/100 mm 로 바꾼 값
     * (HWPX 저장 LoToHwpx.table 의 round(위치 x 폭 / 합))이 열 경계(mm[i])와 가장 가까운 것을 고른다.
     * 그러면 저장한 열 폭을 다시 읽어도 같은 위치가 된다.
     * 기존: 목표 위치를 넣기만 해서 읽으면 1~2 작게 나와, 저장할 때마다 열 폭이 몇 HWPUNIT 씩 바뀌었다
     */
    private static void adjustSeparators(XPropertySet tableProps, TableColumnSeparator[] seps, double[] mm,
                                         int width, int relSum) throws Exception {
        int n = seps.length;
        if (n == 0 || mm.length != n) return;
        short[] target = new short[n];
        for (int i = 0; i < n; i++) target[i] = seps[i].Position;
        final int range = 3;
        // LibreOffice 는 바뀐 구분선만 (이전 위치와의 차이만큼) 옮긴다. 넣은 값과 읽은 값이 다르므로 이미 정한 구분선을
        // 넣은 값으로 다시 넣으면 그 구분선이 또 움직인다. 매번 지금 읽은 위치에서 i 번째만 바꿔 넣는다
        // (기존: 정한 값 배열을 마지막에 다시 넣어 앞 구분선이 움직이고 열 폭이 저장할 때마다 바뀌었다)
        TableColumnSeparator[] cur = (TableColumnSeparator[]) tableProps.getPropertyValue("TableColumnSeparators");
        if (cur == null || cur.length == 0) return;
        // 아주 좁은 열(몇 twip)이 있으면 LibreOffice 는 구분선을 합쳐 돌려준다. 그 개수로 다시 넣으면 열이 지워지므로
        // 맞추지 않는다
        if (cur.length != n) return;
        // 내부 단위는 열 폭이라 앞 구분선에 따라 나타낼 수 있는 위치가 달라진다. 왼쪽부터 하나씩 정한다
        for (int i = 0; i < n; i++) {
            int bestGot = -1;                   // 가장 나은 경우의 읽은 위치
            double bestErr = Double.MAX_VALUE;
            for (int d = -range; d <= range; d++) {
                int lo = i == 0 ? 1 : cur[i - 1].Position + 1;
                int hi = i + 1 < n ? target[i + 1] - 1 : relSum - 1;
                int v = target[i] + d;
                if (v < lo || v > hi) continue;
                TableColumnSeparator[] got = setSeparator(tableProps, cur, i, v);
                if (got == null) return;
                cur = got;
                long back = Math.round(got[i].Position * (double) width / relSum);
                // 같은 1/100 mm 로 돌아오는 것, 그중 목표에 가까운 것
                double err = Math.abs(back - Math.round(mm[i])) * 1000.0 + Math.abs(got[i].Position - target[i]);
                if (err < bestErr) {
                    bestErr = err;
                    bestGot = got[i].Position;
                }
                // 같은 1/100 mm 이면 그 상태로 둔다. 한 내부 단위(twip) 안의 이동은 무시되고, 넣는 값이 같아도 지금
                // 위치에 따라 읽은 위치가 달라서 나중에 다시 맞추기 어렵다
                if (err < 1000) break;
            }
            // 더 나은 위치가 지나간 경우: 읽은 위치가 그 값이 될 때까지 넣어 본다
            for (int d = 0; bestGot >= 0 && cur[i].Position != bestGot && d <= range; d++) {
                for (int sgn = 0; sgn < 2 && cur[i].Position != bestGot; sgn++) {
                    int v = bestGot + (sgn == 0 ? d : -d);
                    if (sgn == 1 && d == 0) continue;
                    TableColumnSeparator[] got = setSeparator(tableProps, cur, i, v);
                    if (got == null) return;
                    cur = got;
                }
            }
        }
    }

    private static TableColumnSeparator[] readSeparators(XPropertySet tableProps, int n) throws Exception {
        TableColumnSeparator[] got = (TableColumnSeparator[]) tableProps.getPropertyValue("TableColumnSeparators");
        return got == null || got.length != n ? null : got;
    }

    /** 지금 위치(cur)에서 i 번째 구분선만 v 로 바꿔 넣고, 읽은 위치를 돌려준다 */
    private static TableColumnSeparator[] setSeparator(XPropertySet tableProps, TableColumnSeparator[] cur, int i, int v)
            throws Exception {
        TableColumnSeparator[] arr = new TableColumnSeparator[cur.length];
        for (int k = 0; k < cur.length; k++) arr[k] = new TableColumnSeparator(cur[k].Position, cur[k].IsVisible);
        arr[i].Position = (short) v;
        tableProps.setPropertyValue("TableColumnSeparators", arr);
        return readSeparators(tableProps, cur.length);
    }

    /** 표/셀의 원래 여백을 담는 InteropGrabBag 항목 이름 (LoToHwpx 가 읽는다) */
    public static final String MARGIN_KEY = "h2o-margin";

    /** InteropGrabBag(PropertyValue 목록)에 항목 하나를 넣는다 */
    private static void setGrabBag(XPropertySet props, String propName, String key, String value) {
        try {
            if (!props.getPropertySetInfo().hasPropertyByName(propName)) return;
            Object o = props.getPropertyValue(propName);
            java.util.List<PropertyValue> list = new java.util.ArrayList<PropertyValue>();
            if (o instanceof PropertyValue[]) {
                for (PropertyValue pv : (PropertyValue[]) o) if (!key.equals(pv.Name)) list.add(pv);
            }
            PropertyValue pv = new PropertyValue();
            pv.Name = key;
            pv.Value = value;
            list.add(pv);
            props.setPropertyValue(propName, list.toArray(new PropertyValue[0]));
        } catch (Exception e) {
            log.log(Level.FINE, e.toString(), e);
        }
    }

    public static void insertTable(WriterContext wContext, Ctrl_Table table, short paraShapeID, HwpCallback callback, int step) throws HwpParseException {
        // 테이블 그리기 전, 문단모양 설정한다. 문단에 Frame을 넣기때문에 문단 margin에 맞게 여백이 들어가야 한다.
        // paraShapeID < 0: 문단 속성은 건드리지 않는다 (바탕쪽 표를 머리말 문단에 틀로 넣을 때, ConvPage.insertMasterPages)
        HwpRecord_ParaShape paraShape = paraShapeID < 0 ? null : wContext.getParaShape((short) paraShapeID);
        if (paraShape != null) {
            // 함께 쓰는 레코드에 앞 문단의 표 다음 간격 표시가 남아 있을 수 있다. 표 문단에는 적용하지 않는다
            paraShape.firstAfterTable = false;
            XParagraphCursor paraCursor = UnoRuntime.queryInterface(XParagraphCursor.class, wContext.mTextCursor);
            XPropertySet paraProps = UnoRuntime.queryInterface(XPropertySet.class, paraCursor);
            ConvPara.setParagraphProperties(paraProps, paraShape, wContext.getDocInfo().compatibleDoc, ConvPara.PARA_SPACING);
        }
        
        XTextFrame xFrame = null;
        XText xFrameText = null;
        XTextCursor xFrameCursor = null;

        try {
            TblCell[][] cellArray = new TblCell[table.nRows][table.nCols];
            for (int index = 0; index < table.cells.size(); index++) {
                TblCell cell = table.cells.get(index);
                cellArray[cell.rowAddr][cell.colAddr] = cell;
            }
            // HWP테이블에는 존재하지 않는 Cell이 포함되어 있는 경우가 있다.
            // 이 경우 TableColumnSeparator의 Position 계산이 어려워질뿐 아니라 CellMerge도 어려워진다. all null
            // 칼럼을 제거하고, colSpan을 조정한다.
            cellArray = removeAllNullColumns(cellArray);
            int maxColSize = Arrays.stream(cellArray).map(row -> row.length)
                    .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()))
                    .entrySet().stream()
                    .max(Map.Entry.comparingByValue()).get().getKey();

            Object tableObj = wContext.mMSF.createInstance("com.sun.star.text.TextTable");
            XTextTable xTextTable = UnoRuntime.queryInterface(XTextTable.class, tableObj);

            if (xTextTable == null) {
                log.severe("Could not create a text table.");
                return;
            }
            XPropertySet tableProps = UnoRuntime.queryInterface(XPropertySet.class, xTextTable);
            xTextTable.initialize(cellArray.length, maxColSize);

            if (callback != null && callback.onTableWithFrame() == TableFrame.MAKE) {
                xFrame = makeOuterFrame(wContext, table);
                xFrameText = xFrame.getText();
                xFrameCursor = xFrameText.createTextCursor();
                boolean captionTop = isCaptionTop(table);
                if (captionTop) {
                    // 위 캡션: 캡션 문단을 먼저 넣고 표를 그 다음 문단 자리에 넣는다
                    addCaptionString(wContext, xFrameText, xFrameCursor, table, step + 1);
                    breakAfterCaption(xFrameText, xFrameCursor);
                }
                xFrameText.insertTextContent(xFrameCursor, xTextTable, false);
                if (wContext.version >= 72) {
                    XPropertySet frameProps = UnoRuntime.queryInterface(XPropertySet.class, xFrame);
                    TextContentAnchorType anchorType = (TextContentAnchorType) frameProps.getPropertyValue("AnchorType");
                    if (anchorType == TextContentAnchorType.AT_PARAGRAPH) {
                        xFrameText.insertString(xFrameCursor, " ", true);
                    }
                }
                if (!captionTop) {
                    addCaptionString(wContext, xFrameText, xFrameCursor, table, step + 1);
                }
                step += 1;
            } else {
                // 캡션이 표시될 문단의 오른쪽 spacing을 임의로 조정
                HwpDoc.section.Page page = ConvPage.getCurrentPage().page;
                int rightSpace = page.width - page.marginLeft - page.marginRight - paraShape.marginLeft - table.width;
                boolean captionTop = isCaptionTop(table);
                if (captionTop) {
                    // 위 캡션: 캡션 문단을 먼저 넣고 표를 그 다음 문단 자리에 넣는다.
                    // 기존: 캡션 위치와 관계없이 표 뒤에 넣어 위 캡션이 표 아래에 보였음
                    addCaptionString(wContext, wContext.mText, wContext.mTextCursor, table, 0, rightSpace, step);
                    breakAfterCaption(wContext.mText, wContext.mTextCursor);
                }
                wContext.mText.insertTextContent(wContext.mTextCursor, xTextTable, false);
                if (wContext.version >= 72) {
                    TextContentAnchorType anchorType = (TextContentAnchorType) tableProps.getPropertyValue("AnchorType");

                    // 한컴에서 AS_CHAR 가 아니면 PARA_BREAK가 추가되어 있을것임, libreoffice에서는 ANCHOR를 붙일수 없으니 마지막
                    // PARA_BREAK를 제거하자.
                    // 여기서는 없애지 못하므로 (아래의 코드로도 PARA_BREAK 지우지 못한다. Table 이후 나오는 PARA_BREAK 한개를 생략한다.
                    // (oweParaBreak)
                    if (table.treatAsChar == false) {
                        HwpRecurs.removeLastParaBreak(wContext.mTextCursor);
                    }
                }
                if (!captionTop) {
                    addCaptionString(wContext, wContext.mText, wContext.mTextCursor, table, 0, rightSpace, step);
                }
                if (callback != null && callback.onTableWithFrame() == TableFrame.MADE) {

                } else {
                    setParaPosition(tableProps, table, paraShape);
                }
                if (table.treatAsChar) {
                    tableProps.setPropertyValue("Split", false);
                } else {
                    // 쪽 경계에서 나눔 (bit 0-1). 0: 나누지 않음, 1: 셀 단위로 나눔 (HWPX "TABLE"), 2: 나눔 (HWPX "CELL")
                    // 명세 표 75 는 2 를 "나누지 않음"으로 적었으나 0 과 중복. 기존: 1 이면 나누지 않았음
                    int pageBreak = table.attr & 0x03;
                    tableProps.setPropertyValue("Split", pageBreak == 0x01 || pageBreak == 0x02);
                }
            }

            // 제목 줄 반복: 위에서부터 연속된 제목 셀 행 수만큼 반복
            int headerRows = countHeaderRows(table);
            if ((table.attr & 0x04) != 0 && headerRows > 0) {
                tableProps.setPropertyValue("RepeatHeadline", true);
                tableProps.setPropertyValue("HeaderRowCount", headerRows);
            }

            HwpRecord_BorderFill tableBorderFill = WriterContext.getBorderFill(table.borderFillID);
            if (tableBorderFill != null) {
                TableBorder tBorder = new TableBorder();
                tBorder.LeftLine = Transform.toBorderLine(tableBorderFill.left);
                tBorder.IsLeftLineValid = true;
                tBorder.RightLine = Transform.toBorderLine(tableBorderFill.right);
                tBorder.IsRightLineValid = true;
                tBorder.TopLine = Transform.toBorderLine(tableBorderFill.top);
                tBorder.IsTopLineValid = true;
                tBorder.BottomLine = Transform.toBorderLine(tableBorderFill.bottom);
                tBorder.IsBottomLineValid = true;
                tBorder.VerticalLine = Transform.toBorderLine((HwpRecord_BorderFill.Border) null);
                tBorder.IsVerticalLineValid = true;
                tBorder.HorizontalLine = Transform.toBorderLine((HwpRecord_BorderFill.Border) null);
                tBorder.IsHorizontalLineValid = true;
                tableProps.setPropertyValue("TableBorder", tBorder);
            }
            if (tableBorderFill != null) {
                if (tableBorderFill.fill.isColorFill()) {
                    tableProps.setPropertyValue("BackTransparent", false);
                    tableProps.setPropertyValue("BackColor", tableBorderFill.fill.faceColor);
                } else if (tableBorderFill.fill.isGradFill()) {
                    // CellProperties에는 Gradient 그릴 수 있는 속성이 없다. 중간색으로 칠한다.
                    if (tableBorderFill.fill.colors.length==2) {
                        short r, g, b;
                        r = (short) (((tableBorderFill.fill.colors[0]>>16&0x00FF) + (tableBorderFill.fill.colors[1]>>16&0x00FF))/2);  
                        g = (short) (((tableBorderFill.fill.colors[0]>>8&0x00FF) + (tableBorderFill.fill.colors[1]>>8&0x00FF))/2);  
                        b = (short) (((tableBorderFill.fill.colors[0]&0x00FF) + (tableBorderFill.fill.colors[1]&0x00FF))/2);  
                        int midColor = (r<<16)|(g<<8)|b;
                        tableProps.setPropertyValue("BackColor", midColor);
                    }
                } else if (!tableBorderFill.fill.isImageFill()) {
                    // 채우기 없음: 한글은 표 뒤가 비쳐 보인다 (불투명으로 두면 흰 바탕이 뒤의 그림/도형을 가린다)
                    tableProps.setPropertyValue("BackTransparent", true);
                }
                if (tableBorderFill.fill.isImageFill()) {
                    // 그림 채우기 (색 채우기와 함께 있으면 색 위에 그린다)
                    setBackGraphic(wContext, tableProps, tableBorderFill.fill.binItemID, tableBorderFill.fill.mode);
                }
            }


            // 표 안 여백(셀에 따로 없을 때의 셀 여백): LibreOffice 에서는 셀 여백을 0 으로 두므로 원래 값을 남긴다 (HWPX 저장)
            setGrabBag(tableProps, "TableInteropGrabBag", MARGIN_KEY,
                    table.inLSpace + "|" + table.inRSpace + "|" + table.inUSpace + "|" + table.inDSpace);
            int width = Transform.translateHwp2Office(table.width);
            short sTableColumnRelativeSum = (Short) tableProps.getPropertyValue("TableColumnRelativeSum");
            double dRatio = (double) sTableColumnRelativeSum / (double) width;

            // adjust cell width
            // prepare column width values, so that adjust cell width.
            int[] colWidth = calculateColumnWidth(cellArray, table.width);
            for (int n = 0; n < colWidth.length; n++) {
                colWidth[n] = Transform.translateHwp2Office(colWidth[n]);
            }

            TableColumnSeparator[] xSeparators = UnoRuntime.queryInterface(TableColumnSeparator[].class,
                    tableProps.getPropertyValue("TableColumnSeparators"));
            double dPosition = 0;
            int prevPosition = 0;
            double[] boundMm = new double[colWidth.length];
            double mmSum = 0;
            for (int col = 0; col < colWidth.length; col++) {
                // [20250817] position gap이 최소 2이상이 되도록 한다. 1에서 머지가 안되는 경우 있음. issue #60
                dPosition += (colWidth[col] * dRatio > 1.0 ? colWidth[col] * dRatio : 3);
                mmSum += colWidth[col];
                boundMm[col] = mmSum;
                // 반올림: HWPX 로 저장(LoToHwpx.table)하면 구분선 위치가 폭으로 바뀌어 다시 읽힌다. 단위 변환 오차로
                // 정수 위치가 조금 넘게 돌아오면 올림(ceil)은 한 칸씩 밀어 저장할 때마다 열 폭이 바뀌었다
                int position = Math.max((int) Math.round(dPosition), prevPosition + 2);
                xSeparators[col].Position = (short) position;
                prevPosition = position;
            }
            tableProps.setPropertyValue("TableColumnSeparators", xSeparators);
            // LibreOffice 는 구분선 위치를 내부 단위로 바꿔 저장해 읽으면 1~2 작게 나온다. 그 차이만큼 더해 다시 넣는다
            // (기존: 줄어든 위치를 HWPX 로 저장해 저장할 때마다 열 폭이 몇 HWPUNIT 씩 바뀌었다)
            adjustSeparators(tableProps, xSeparators,
                    Arrays.copyOf(boundMm, xSeparators.length), width, sTableColumnRelativeSum);
            
            // table row 높이 조정
            XTableRows xTableRows = xTextTable.getRows();
            if (xTableRows != null && !table.treatAsChar && (table.attr & 0x03) == 0x01) {
                // 셀 단위로 나눔: 표는 쪽 경계에서 나뉘지만 행(셀) 안에서는 나누지 않는다
                for (int row = 0; row < xTableRows.getCount(); row++) {
                    XPropertySet rowProps = UnoRuntime.queryInterface(XPropertySet.class, xTableRows.getByIndex(row));
                    rowProps.setPropertyValue("IsSplitAllowed", false);
                }
            }
            if (xTableRows != null) {
                int[] rowHeight = calculateRowHeight(cellArray, table.height);
                if (hasNullRow(rowHeight, table.height) == false) {
                    for (int row = 0; row < xTableRows.getCount(); row++) {
                        Object aRowObj = xTableRows.getByIndex(row);
                        XPropertySet tableRowProps = UnoRuntime.queryInterface(com.sun.star.beans.XPropertySet.class, aRowObj);
                        // IsAutoHeight=true 는 Variable(높이 무시)이 되므로 SizeType.MIN 으로 최소 높이(style:min-row-height)를 지정
                        tableRowProps.setPropertyValue("Height", Transform.translateHwp2Office(rowHeight[row]));
                        tableRowProps.setPropertyValue("SizeType", SizeType.MIN);
                    }
                }
            }
            
            // merge cell and fill text.
            for (int row = 0; row < cellArray.length; row++) {
                for (int col = cellArray[row].length - 1; col >= 0; col--) {
                    TblCell cell = cellArray[row][col];
                    String cellAddr = mkCellNameBeforeMerge(cellArray, col, row, row - 1);
                    XCell xCell = xTextTable.getCellByName(cellAddr);
                    if (xCell != null) {
                        // 인접한 Cell Border때문에 border가 지워지지 않는 현상있음. 모든 Cell에 대해 border가 없는 상태로 먼저 만든다.
                        XPropertySet cellProps = UnoRuntime.queryInterface(XPropertySet.class, xCell);
                        HwpRecord_BorderFill.Border nullBorder = null;
                        cellProps.setPropertyValue("LeftBorder", Transform.toBorderLine(nullBorder));
                        cellProps.setPropertyValue("RightBorder", Transform.toBorderLine(nullBorder));
                        cellProps.setPropertyValue("TopBorder", Transform.toBorderLine(nullBorder));
                        cellProps.setPropertyValue("BottomBorder", Transform.toBorderLine(nullBorder));
                        // 테이블 경계선 근처에서 텍스트 잘리지 않도록 함
                        cellProps.setPropertyValue("LeftBorderDistance", 0);
                        cellProps.setPropertyValue("RightBorderDistance", 0);
                        cellProps.setPropertyValue("TopBorderDistance", 0);
                        cellProps.setPropertyValue("BottomBorderDistance", 0);
                        cellProps.setPropertyValue("BorderDistance", 0);
                    }
                    if (cell == null)
                        continue;

                    if (cell.colSpan > 1 || cell.rowSpan > 1) {
                        try {
                            // 한가지 방식으로 통일하면 좋겠으나 extension에서 동작하지 않아 각각 방식을 달리한다.
                            log.finest("CELL ADDR=" + cellAddr + " out of (" + cell.colAddr + ", " + cell.rowAddr
                                    + ") spans (" + cell.colSpan + "," + cell.rowSpan + ")");
                            XTextTableCursor xCellCursor = xTextTable.createCursorByCellName(cellAddr);
                            // column merge는 goRight() 후 mergeRange(). gotoCellByName()은 extension에서 동작 안함.
                            if (cell.colSpan > 1) {
                            	boolean ret = xCellCursor.goRight((short) (cell.colSpan - 1), true);
                                log.finest("GoRight(" + (cell.colSpan - 1) + ") return=" + ret);
                                ret = xCellCursor.mergeRange();
                                log.finest("Merge=" + ret);
                            }
                            // row merge는 gotoCellByName() 후 mergeRange(). goRight()은 extension에서 동작 안함.
                            if (cell.rowSpan > 1) {
                                String cellAddr2 = mkCellNameBeforeMerge(cellArray, cell.colAddr + cell.colSpan - 1,
                                        cell.rowAddr + cell.rowSpan - 1, row - 1);
                                boolean ret = xCellCursor.gotoCellByName(cellAddr2, true);
                                log.finest("GotoCell(" + cellAddr2 + ") return=" + ret);
                                ret = xCellCursor.mergeRange();
                                log.finest("Merge=" + ret);
                            }
                        } catch (com.sun.star.uno.RuntimeException e1) {
                            log.log(Level.SEVERE, e1.toString(), e1);
                        }
                    }

                    try {
                        // 셀을 병합한 후에 Border를 그린다.
                        if (xCell != null) {
                            XPropertySet cellProps = UnoRuntime.queryInterface(XPropertySet.class, xCell);
                            HwpRecord_BorderFill cellBorderFill = WriterContext.getBorderFill(cell.borderFill);
                            if (cellBorderFill != null) {
                                cellProps.setPropertyValue("LeftBorder", Transform.toBorderLine(cellBorderFill.left));
                                cellProps.setPropertyValue("RightBorder", Transform.toBorderLine(cellBorderFill.right));
                                cellProps.setPropertyValue("TopBorder", Transform.toBorderLine(cellBorderFill.top));
                                cellProps.setPropertyValue("BottomBorder", Transform.toBorderLine(cellBorderFill.bottom));
                            }
                            // 안쪽여백은 한컴값을 사용하지 않고, 0으로 임의조정한다. 가능한 Cell내 모든 문단을 보여주기 위해  
                            cellProps.setPropertyValue("LeftBorderDistance", 0);
                            cellProps.setPropertyValue("RightBorderDistance", 0);
                            cellProps.setPropertyValue("TopBorderDistance", 0);
                            cellProps.setPropertyValue("BottomBorderDistance", 0);
                            cellProps.setPropertyValue("VertOrient", Transform.toVertAlign(cell.verAlign.ordinal()));

                            if (cellBorderFill != null) {
                                applyCellFill(wContext, cellProps, cellBorderFill, callback);
                            }
                            applyCellZones(wContext, cellProps, cell, table, callback);
                            // 셀 여백 (HWPX 저장. 위 표 안 여백과 같은 이유)
                            if (cell.margin != null) {
                                setGrabBag(cellProps, "CellInteropGrabBag", MARGIN_KEY, (cell.hasMargin ? 1 : 0) + "|"
                                        + cell.margin[0] + "|" + cell.margin[1] + "|" + cell.margin[2] + "|" + cell.margin[3]);
                            }
                        }
                    } catch (IllegalArgumentException | UnknownPropertyException | PropertyVetoException
                            | WrappedTargetException e) {
                        log.log(Level.SEVERE, e.toString(), e);
                    }

                    setCellPara(cellAddr, cell, xTextTable, table, wContext, callback, step);
                }
            }
        } catch (IllegalArgumentException | Exception e3) {
            log.log(Level.SEVERE, e3.toString(), e3);
        }
    }

    private static void applyCellFill(WriterContext wContext, XPropertySet cellProps, HwpRecord_BorderFill borderFill,
            HwpCallback callback) throws IllegalArgumentException, UnknownPropertyException, PropertyVetoException,
            WrappedTargetException, HwpParseException {
        if (borderFill.fill == null) {
            return;
        }
        if (borderFill.fill.isColorFill()) {
            if (callback != null && callback.onTableWithFrame() == TableFrame.MAKE_PART) {
                cellProps.setPropertyValue("BackTransparent", true); // ZOrder 변경이 안되어 이런식으로 만듬.
            } else {
                cellProps.setPropertyValue("BackTransparent", false);
                cellProps.setPropertyValue("BackColor", borderFill.fill.faceColor);
            }
        } else if (borderFill.fill.isGradFill()) {
            // CellProperties에는 Gradient 그릴 수 있는 속성이 없다. 중간색으로 칠한다.
            if (borderFill.fill.colors.length==2) {
                short r, g, b;
                r = (short) (((borderFill.fill.colors[0]>>16&0x00FF) + (borderFill.fill.colors[1]>>16&0x00FF))/2);
                g = (short) (((borderFill.fill.colors[0]>>8&0x00FF) + (borderFill.fill.colors[1]>>8&0x00FF))/2);
                b = (short) (((borderFill.fill.colors[0]&0x00FF) + (borderFill.fill.colors[1]&0x00FF))/2);
                int midColor = (r<<16)|(g<<8)|b;
                cellProps.setPropertyValue("BackColor", midColor);
            }
        }
        if (borderFill.fill.isImageFill()) {
            // 셀은 도형 채우기(FillBitmap)를 쓰지 않으므로 배경 그림(BackGraphic)으로 넣는다. 색 채우기와 함께 있으면 색 위에 그린다
            // (기존: fillGraphic 의 도형 채우기 속성이 셀에서 그려지지 않아 그림 배경이 빠졌다)
            try {
                setBackGraphic(wContext, cellProps, borderFill.fill.binItemID, borderFill.fill.mode);
            } catch (Exception e) {
                log.log(Level.WARNING, e.toString(), e);
            }
        }
    }

    /*
     * 셀 영역(cellzone): 셀 범위에 테두리/배경을 지정한다. 셀 자신의 테두리/배경과 별도로 저장된다.
     * 한글 렌더링으로 확인한 규칙 (h23_year_end_settlement.hwpx 의 영역 테두리를 바꿔 PDF 로 비교):
     *  - 배경은 범위 안의 모든 셀에 적용
     *  - 테두리는 범위의 바깥 경계에만 적용 (안쪽 선은 그대로)
     *  - 선 없음(NONE)인 변은 이웃 셀 선과 구분할 수 없어 바꾸지 않는다
     * 기존: 변환기가 영역을 전혀 쓰지 않아 영역으로 지정한 배경/테두리가 빠졌음.
     */
    private static void applyCellZones(WriterContext wContext, XPropertySet cellProps, TblCell cell, Ctrl_Table table,
            HwpCallback callback) throws IllegalArgumentException, UnknownPropertyException, PropertyVetoException,
            WrappedTargetException, HwpParseException {
        if (table.cellzoneList == null || table.cellzoneList.isEmpty()) {
            return;
        }
        int r0 = cell.rowAddr, r1 = cell.rowAddr + Math.max(1, (int) cell.rowSpan) - 1;
        int c0 = cell.colAddr, c1 = cell.colAddr + Math.max(1, (int) cell.colSpan) - 1;
        for (Ctrl_Table.CellZone zone : table.cellzoneList) {
            if (r1 < zone.startRowAddr || r0 > zone.endRowAddr || c1 < zone.startColAddr || c0 > zone.endColAddr) {
                continue;
            }
            HwpRecord_BorderFill zoneFill;
            try {
                zoneFill = WriterContext.getBorderFill(zone.borderFillIDRef);
            } catch (java.lang.IndexOutOfBoundsException e) {
                // 잘못된 참조 하나로 문서 전체 변환이 실패하지 않도록 건너뛴다
                log.warning("cellzone borderFill out of range: " + zone.borderFillIDRef);
                continue;
            }
            if (zoneFill == null) {
                continue;
            }
            applyCellFill(wContext, cellProps, zoneFill, callback);
            if (c0 == zone.startColAddr && hasLine(zoneFill.left)) {
                cellProps.setPropertyValue("LeftBorder", Transform.toBorderLine(zoneFill.left));
            }
            if (c1 == zone.endColAddr && hasLine(zoneFill.right)) {
                cellProps.setPropertyValue("RightBorder", Transform.toBorderLine(zoneFill.right));
            }
            if (r0 == zone.startRowAddr && hasLine(zoneFill.top)) {
                cellProps.setPropertyValue("TopBorder", Transform.toBorderLine(zoneFill.top));
            }
            if (r1 == zone.endRowAddr && hasLine(zoneFill.bottom)) {
                cellProps.setPropertyValue("BottomBorder", Transform.toBorderLine(zoneFill.bottom));
            }
        }
    }

    private static boolean hasLine(HwpRecord_BorderFill.Border border) {
        return border != null && border.style != null && border.style != HwpDoc.HwpElement.HwpRecordTypes.LineStyle2.NONE;
    }

    private static XTextFrame makeOuterFrame(WriterContext wContext, Ctrl_Table table) throws Exception {
        XTextFrame xFrame = null;

        Object oFrame = wContext.mMSF.createInstance("com.sun.star.text.TextFrame");
        xFrame = (XTextFrame) UnoRuntime.queryInterface(XTextFrame.class, oFrame);
        if (xFrame == null) {
            log.severe("Could not create a text frame.");
            return xFrame;
        }

        XShape tfShape = UnoRuntime.queryInterface(XShape.class, xFrame);
        tfShape.setSize(
                new Size(Transform.translateHwp2Office(table.width), Transform.translateHwp2Office(table.height)));
        XPropertySet frameProps = UnoRuntime.queryInterface(XPropertySet.class, xFrame);

        setFramePosition(frameProps, table);
        setFrameWrapStyle(frameProps, table);

        BorderLine2 frameBorder = new BorderLine2();
        frameBorder.Color = 0x000000;
        frameBorder.LineStyle = BorderLineStyle.NONE;
        frameBorder.InnerLineWidth = 0;
        frameBorder.OuterLineWidth = 0;
        frameBorder.LineDistance = 0;
        frameBorder.LineWidth = 0;
        frameProps.setPropertyValue("TopBorder", frameBorder);
        frameProps.setPropertyValue("BottomBorder", frameBorder);
        frameProps.setPropertyValue("LeftBorder", frameBorder);
        frameProps.setPropertyValue("RightBorder", frameBorder);
        // margin 0으로
        frameProps.setPropertyValue("LeftMargin", 0);
        frameProps.setPropertyValue("RightMargin", 0);
        frameProps.setPropertyValue("TopMargin", 0);
        frameProps.setPropertyValue("BottomMargin", 0);
        // 안쪽여백을 0으로...
        frameProps.setPropertyValue("BorderDistance", 0);
        // 틀 자체는 채우지 않는다 (틀 스타일의 바탕이 겹친 자리의 다른 글자를 가리지 않도록. 표 배경은 표와 셀이 그린다)
        frameProps.setPropertyValue("FillStyle", com.sun.star.drawing.FillStyle.NONE);
        frameProps.setPropertyValue("FillTransparence", (short) 100);

        XText xText = wContext.mTextCursor.getText();
        xText.insertTextContent(wContext.mTextCursor, xFrame, false);
        if (wContext.version >= 72) {
            TextContentAnchorType anchorType = (TextContentAnchorType) frameProps.getPropertyValue("AnchorType");
            if (anchorType == TextContentAnchorType.AT_PARAGRAPH) {
                xText.insertString(wContext.mTextCursor, " ", false);
            }
        }

        // 2024.12.25 테이블 이후 PARA_BRAEK 보이지 않도록 고정크기로 하기 위해 false로 변경하고, TOP align으로 변경
        // 높이 고정시에 캡션이 보이지 않으므로, 캡션이 있으면 true로 하자. 
        if (table.caption == null || table.caption.size()==0) {
            frameProps.setPropertyValue("FrameIsAutomaticHeight", false);
        } else {
            frameProps.setPropertyValue("FrameIsAutomaticHeight", true);
        }
        frameProps.setPropertyValue("TextVerticalAdjust", TextVerticalAdjust.TOP);
        wContext.mTextCursor.gotoEnd(false);

        return xFrame;
    }

    private static void setParaPosition(XPropertySet xProps, Ctrl_Table shape, HwpRecord_ParaShape paraShape) {
        int posX = 0;
        int posY = 0;

        HwpDoc.section.Page page = ConvPage.getCurrentPage().page;
        if (shape.treatAsChar == true) {
            posX = Transform.translateHwp2Office(shape.horzOffset) - Transform.translateHwp2Office(page.marginLeft);
            posX = Math.max(posX, 0);
            try {
                xProps.setPropertyValue("LeftMargin", posX);
                xProps.setPropertyValue("Width", Transform.translateHwp2Office(shape.width));
                switch (paraShape.align) {
                case LEFT: // 왼쪽 정렬
                    xProps.setPropertyValue("HoriOrient", HoriOrientation.LEFT);
                    break;
                case RIGHT: // 오른쪽 정렬
                    xProps.setPropertyValue("HoriOrient", HoriOrientation.RIGHT);
                    break;
                case CENTER: // 가운데 정렬
                case JUSTIFY: // 양쪽 정렬
                    xProps.setPropertyValue("HoriOrient", HoriOrientation.CENTER);
                    break;
                case DISTRIBUTE: // 배분 정렬
                case DISTRIBUTE_SPACE: // 나눔 정렬
                    xProps.setPropertyValue("HoriOrient", HoriOrientation.NONE);
                    break;
                }
            } catch (IllegalArgumentException | UnknownPropertyException | PropertyVetoException
                    | WrappedTargetException e) {
                log.log(Level.SEVERE, e.toString(), e);
            }
        } else {
            try {
                switch (shape.vertRelTo) {
                case PARA:
                case PAGE:
                    switch (shape.vertAlign) {
                    case TOP:
                        posY = Transform.translateHwp2Office(shape.vertOffset);
                        if (posY > 0) {
                            xProps.setPropertyValue("TopMargin", posY);
                        }
                        break;
                    case BOTTOM:
                        // TextTable에는 VertOrient가 없으니, 위에서부터 계산해야 함.
                        posY = Transform.translateHwp2Office(page.height)
                               - Transform.translateHwp2Office(shape.height)
                               - Transform.translateHwp2Office(shape.vertOffset);
                        xProps.setPropertyValue("TopMargin", posY);
                        break;
                    }
                    break;
                }
            } catch (IllegalArgumentException | UnknownPropertyException | PropertyVetoException
                    | WrappedTargetException e) {
                log.log(Level.SEVERE, e.toString(), e);
            }

            try {
                switch (shape.horzRelTo) {
                case PAPER:
                    switch (shape.horzAlign) {
                    case LEFT: // LEFT
                    case INSIDE:
                        posX = Transform.translateHwp2Office(shape.horzOffset)
                                - Transform.translateHwp2Office(page.marginLeft);
                        posX = Math.max(posX, 0);
                        xProps.setPropertyValue("LeftMargin", posX);
                        xProps.setPropertyValue("HoriOrient", HoriOrientation.LEFT_AND_WIDTH);
                        xProps.setPropertyValue("Width", Transform.translateHwp2Office(shape.width));
                        break;
                    case CENTER:
                        posX = Transform.translateHwp2Office(page.width) / 2
                                + Transform.translateHwp2Office(shape.horzOffset);
                        posX = posX - Transform.translateHwp2Office(page.marginLeft);
                        posX = posX - Transform.translateHwp2Office(shape.width) / 2;
                        xProps.setPropertyValue("LeftMargin", posX);
                        xProps.setPropertyValue("HoriOrient", HoriOrientation.LEFT_AND_WIDTH);
                        xProps.setPropertyValue("Width", Transform.translateHwp2Office(shape.width));
                        break;
                    case RIGHT: // RIGHT
                    case OUTSIDE:
                        posX = Transform.translateHwp2Office(page.width)
                                - Transform.translateHwp2Office(page.marginLeft)
                                - Transform.translateHwp2Office(shape.horzOffset);
                        posX = posX - Transform.translateHwp2Office(shape.width);
                        xProps.setPropertyValue("LeftMargin", posX);
                        xProps.setPropertyValue("HoriOrient", HoriOrientation.LEFT_AND_WIDTH);
                        xProps.setPropertyValue("Width", Transform.translateHwp2Office(shape.width));
                        break;
                    }
                    break;
                case PAGE:
                    switch (shape.horzAlign) {
                    case LEFT: // LEFT
                    case INSIDE:
                        posX = Transform.translateHwp2Office(shape.horzOffset);
                        posX = Math.max(posX, 0);
                        xProps.setPropertyValue("LeftMargin", posX);
                        xProps.setPropertyValue("HoriOrient", HoriOrientation.LEFT_AND_WIDTH);
                        xProps.setPropertyValue("Width", Transform.translateHwp2Office(shape.width));
                        break;
                    case CENTER:
                        posX = (Transform.translateHwp2Office(page.width)
                                - Transform.translateHwp2Office(page.marginLeft)
                                - Transform.translateHwp2Office(page.marginRight)) / 2;
                        posX = posX + Transform.translateHwp2Office(shape.horzOffset)
                                - Transform.translateHwp2Office(shape.width) / 2;
                        xProps.setPropertyValue("LeftMargin", posX);
                        xProps.setPropertyValue("HoriOrient", HoriOrientation.LEFT_AND_WIDTH);
                        xProps.setPropertyValue("Width", Transform.translateHwp2Office(shape.width));
                        break;
                    case RIGHT: // RIGHT
                    case OUTSIDE:
                        posX = Transform.translateHwp2Office(page.width)
                                - Transform.translateHwp2Office(page.marginLeft)
                                - Transform.translateHwp2Office(page.marginRight);
                        posX = posX - Transform.translateHwp2Office(shape.horzOffset)
                                - Transform.translateHwp2Office(shape.width);
                        xProps.setPropertyValue("LeftMargin", posX);
                        xProps.setPropertyValue("HoriOrient", HoriOrientation.LEFT_AND_WIDTH);
                        xProps.setPropertyValue("Width", Transform.translateHwp2Office(shape.width));
                        break;
                    }
                    break;
                case COLUMN:
                case PARA:
                    switch (shape.horzAlign) {
                    case LEFT: // LEFT. 왼쪽맞춤 일때 width,rightMargin이 필요(width+rightMargin이 전체 Para Width). 왼쪽에서부터
                               // 일때 width,leftMargin이 필요(width+leftMargin이 전체 width일 필요 없음).
                    case INSIDE:
                        posX = Transform.translateHwp2Office(shape.horzOffset)
                                + Transform.translateHwp2Office(paraShape.marginLeft / 2);
                        xProps.setPropertyValue("LeftMargin", posX);
                        xProps.setPropertyValue("HoriOrient", HoriOrientation.LEFT_AND_WIDTH);
                        xProps.setPropertyValue("Width", Transform.translateHwp2Office(shape.width));
                        break;
                    case CENTER: // 가운데맞춤일때 width,leftMargin이 필요 (width+leftMagin+leftMargin이 전체 width.
                                 // leftMargin=rightMargin 으로 봄)
                        posX = (Transform.translateHwp2Office(page.width)
                                - Transform.translateHwp2Office(page.marginLeft)
                                - Transform.translateHwp2Office(page.marginRight)) / 2;
                        posX = posX + Transform.translateHwp2Office(shape.horzOffset)
                                - Transform.translateHwp2Office(shape.width) / 2;
                        xProps.setPropertyValue("LeftMargin", posX);
                        xProps.setPropertyValue("HoriOrient", HoriOrientation.LEFT_AND_WIDTH);
                        xProps.setPropertyValue("Width", Transform.translateHwp2Office(shape.width));
                        break;
                    case RIGHT: // RIGHT. 오른쪽맞춤 일때, width, leftMargin이 필요(width+leftMargin이 전체 Para Width 이어야 함)
                    case OUTSIDE:
                        posX = Transform.translateHwp2Office(page.width)
                                - Transform.translateHwp2Office(page.marginLeft)
                                - Transform.translateHwp2Office(page.marginRight);
                        posX = posX - Transform.translateHwp2Office(shape.horzOffset)
                                - Transform.translateHwp2Office(shape.width);
                        xProps.setPropertyValue("LeftMargin", posX);
                        xProps.setPropertyValue("HoriOrient", HoriOrientation.LEFT_AND_WIDTH);
                        xProps.setPropertyValue("Width", Transform.translateHwp2Office(shape.width));
                        break;
                    }
                    break;
                }
            } catch (IllegalArgumentException | UnknownPropertyException | PropertyVetoException
                    | WrappedTargetException e) {
                log.log(Level.SEVERE, e.toString(), e);
            }
        }
    }

    private static void setParaWrapStyle(XPropertySet xPropSet, Ctrl_Table shape) {

        // wrapStyle; // 0:어울림, 1:자리차지, 2:글 뒤로, 3:글 앞으로
        // wrapText; // 0:양쪽, 1:왼쪽, 2:오른쪽, 3:큰쪽
        try {
            switch (shape.textWrap) {
            case SQUARE: // 어울림
                WrapTextMode wrapText = WrapTextMode.NONE;
                switch (shape.textFlow) {
                case 0x0: // 양쪽
                    wrapText = WrapTextMode.PARALLEL;
                    break;
                case 0x1: // 왼쪽
                    wrapText = WrapTextMode.LEFT;
                    break;
                case 0x2: // 오른쪽
                    wrapText = WrapTextMode.RIGHT;
                    break;
                case 0x3: // 큰쪽
                    wrapText = WrapTextMode.DYNAMIC;
                    break;
                }
                xPropSet.setPropertyValue("TextWrap", wrapText);
                break;
            case TOP_AND_BOTTOM: // 자리차지
                xPropSet.setPropertyValue("TextWrap", WrapTextMode.NONE);
                break;
            case BEHIND_TEXT: // 글 뒤로
                xPropSet.setPropertyValue("TextWrap", WrapTextMode.THROUGH);
                break;
            case IN_FRONT_OF_TEXT: // 글 앞으로
                xPropSet.setPropertyValue("TextWrap", WrapTextMode.THROUGH);
                break;
            }
        } catch (IllegalArgumentException | UnknownPropertyException | PropertyVetoException
                | WrappedTargetException e) {
            log.log(Level.SEVERE, e.toString(), e);
        }
    }

    private static void setFramePosition(XPropertySet xProps, Ctrl_Table table) {
        int posX = 0;
        int posY = 0;

        try {
            if (table.treatAsChar == true) {
                xProps.setPropertyValue("AnchorType", TextContentAnchorType.AS_CHARACTER);
                xProps.setPropertyValue("VertOrient", VertOrientation.CENTER); // Top, Bottom, Center, fromBottom
                // xProps.setPropertyValue("VertOrientPosition", posY);
                xProps.setPropertyValue("VertOrientRelation", RelOrientation.TEXT_LINE); // Base line, Character, Row

                xProps.setPropertyValue("HoriOrient", HoriOrientation.CENTER); // 0:NONE=From left
                xProps.setPropertyValue("HoriOrientRelation", RelOrientation.PRINT_AREA); // 1:paragraph text area
            } else {
                HwpDoc.section.Page page = ConvPage.getCurrentPage().page;

                switch (table.vertRelTo) {
                case PAPER: // Anchor to Page
                    xProps.setPropertyValue("AnchorType", TextContentAnchorType.AT_PARAGRAPH);
                    switch (table.vertAlign) {
                    case TOP:
                        xProps.setPropertyValue("VertOrientRelation", RelOrientation.PAGE_FRAME); // 7:EntirePage,
                                                                                                  // 8:PageTextArea
                        if (table.vertOffset == 0) {
                            xProps.setPropertyValue("VertOrient", VertOrientation.TOP); // 1:Top, 2:Bottom, 2:Center,
                                                                                        // 0:NONE(From top)
                        } else {
                            xProps.setPropertyValue("VertOrient", VertOrientation.NONE); // 0:NONE=From top
                            // page상단으로부터 frame상단까지의 offset
                            posY = Transform.translateHwp2Office(table.vertOffset);
                            xProps.setPropertyValue("VertOrientPosition", posY);
                        }
                        break;
                    case CENTER:
                        xProps.setPropertyValue("VertOrientRelation", RelOrientation.PAGE_FRAME); // 7:EntirePage,
                                                                                                  // 8:PageTextArea
                        if (table.vertOffset == 0) {
                            xProps.setPropertyValue("VertOrient", VertOrientation.CENTER); // 1:Top, 2:Bottom, 2:Center,
                                                                                           // 0:NONE(From top)
                        } else {
                            xProps.setPropertyValue("VertOrient", VertOrientation.NONE); // 0:NONE=From top
                            // 중간지점에서 frame 중심까지의 offset -> page상단부터의 frame상단까지 offset으로 계산
                            posY = (Transform.translateHwp2Office(page.height)
                                    - Transform.translateHwp2Office(table.height)) / 2
                                    + Transform.translateHwp2Office(table.vertOffset);
                            xProps.setPropertyValue("VertOrientPosition", posY);
                        }
                        break;
                    case BOTTOM:
                        xProps.setPropertyValue("VertOrientRelation", RelOrientation.PAGE_FRAME); // 7:EntirePage,
                                                                                                  // 8:PageTextArea
                        if (table.vertOffset == 0) {
                            xProps.setPropertyValue("VertOrient", VertOrientation.BOTTOM); // 1:Top, 2:Bottom, 2:Center,
                                                                                           // 0:NONE(From top)
                        } else {
                            xProps.setPropertyValue("VertOrient", VertOrientation.NONE); // 0:NONE=From top
                            // page하단에서 frame 하단까지의 offset을 -> page상단부터의 frame상단까지 offset으로 계산
                            posY = Transform.translateHwp2Office(page.height)
                                    - Transform.translateHwp2Office(table.height)
                                    - Transform.translateHwp2Office(table.vertOffset);
                            xProps.setPropertyValue("VertOrientPosition", posY);
                        }
                        break;
                    }
                    break;
                case PAGE:
                    // 그림에서 AnchorType을 AT_PAGE로 줄때 crash 발생
                    xProps.setPropertyValue("AnchorType", TextContentAnchorType.AT_PARAGRAPH);
                    switch (table.vertAlign) {
                    case TOP:
                        xProps.setPropertyValue("VertOrientRelation", RelOrientation.PAGE_PRINT_AREA); // 7:EntirePage,
                                                                                                       // 8:PageTextArea
                        if (table.vertOffset == 0) {
                            xProps.setPropertyValue("VertOrient", VertOrientation.TOP); // 1:Top, 2:Bottom, 2:Center,
                                                                                        // 0:NONE(From top)
                        } else {
                            xProps.setPropertyValue("VertOrient", VertOrientation.NONE); // 0:NONE=From top
                            // page상단으로부터 frame상단까지의 offset
                            posY = Transform.translateHwp2Office(table.vertOffset);
                            xProps.setPropertyValue("VertOrientPosition", posY);
                        }
                        break;
                    case CENTER:
                        xProps.setPropertyValue("VertOrientRelation", RelOrientation.PAGE_PRINT_AREA); // 7:EntirePage,
                                                                                                       // 8:PageTextArea
                        if (table.vertOffset == 0) {
                            xProps.setPropertyValue("VertOrient", VertOrientation.CENTER); // 1:Top, 2:Bottom, 2:Center,
                                                                                           // 0:NONE(From top)
                        } else {
                            xProps.setPropertyValue("VertOrient", VertOrientation.NONE); // 0:NONE=From top
                            // 중간지점에서 frame 중심까지의 offset -> page상단부터의 frame상단까지 offset으로 계산
                            int pageHeight = Transform.translateHwp2Office(page.height)
                                    - Transform.translateHwp2Office(page.marginTop)
                                    - Transform.translateHwp2Office(page.marginBottom);
                            posY = (pageHeight - Transform.translateHwp2Office(table.height)) / 2;
                            posY += Transform.translateHwp2Office(table.vertOffset);
                            xProps.setPropertyValue("VertOrientPosition", posY);
                        }
                        break;
                    case BOTTOM:
                        xProps.setPropertyValue("VertOrientRelation", RelOrientation.PAGE_PRINT_AREA); // 7:EntirePage,
                                                                                                       // 8:PageTextArea
                        if (table.vertOffset == 0) {
                            xProps.setPropertyValue("VertOrient", VertOrientation.BOTTOM); // 1:Top, 2:Bottom, 2:Center,
                                                                                           // 0:NONE(From top)
                        } else {
                            xProps.setPropertyValue("VertOrient", VertOrientation.NONE); // 0:NONE=From top
                            // 쪽 하단에서 frame 하단까지의 offset을 -> 쪽 상단부터의 frame상단까지 offset으로 계산
                            int pageHeight = Transform.translateHwp2Office(page.height)
                                    - Transform.translateHwp2Office(page.marginTop)
                                    - Transform.translateHwp2Office(page.marginBottom);
                            posY = pageHeight - Transform.translateHwp2Office(table.height)
                                    - Transform.translateHwp2Office(table.vertOffset);
                            xProps.setPropertyValue("VertOrientPosition", posY);
                        }
                        break;
                    }
                    break;
                case PARA:
                    xProps.setPropertyValue("AnchorType", TextContentAnchorType.AT_PARAGRAPH);
                    switch (table.vertAlign) {
                    case TOP:
                        xProps.setPropertyValue("VertOrientRelation", RelOrientation.PRINT_AREA); // 7:EntirePage,
                                                                                                  // 8:PageTextArea
                        if (table.vertOffset == 0) {
                            xProps.setPropertyValue("VertOrient", VertOrientation.TOP); // 1:Top, 2:Bottom, 2:Center,
                                                                                        // 0:NONE(From top)
                        } else {
                            xProps.setPropertyValue("VertOrient", VertOrientation.NONE); // 0:NONE=From top
                            // para상단으로부터 frame상단까지의 offset
                            posY = Math.max(Transform.translateHwp2Office(table.vertOffset), 0); // 음수값일때 0으로 대체
                            xProps.setPropertyValue("VertOrientPosition", posY);
                        }
                        break;
                    }
                    break;

                }

                switch (table.horzRelTo) {
                case PAPER:
                    switch (table.horzAlign) {
                    case LEFT: // LEFT
                    case INSIDE:
                        xProps.setPropertyValue("HoriOrientRelation", RelOrientation.PAGE_FRAME); // 7:EntirePage,
                                                                                                  // 8:PageTextArea
                        if (table.horzOffset == 0) {
                            xProps.setPropertyValue("HoriOrient", HoriOrientation.LEFT); // 1:Top, 2:Bottom, 2:Center,
                                                                                         // 0:NONE(From top)
                        } else {
                            xProps.setPropertyValue("HoriOrient", HoriOrientation.NONE); // 0:NONE=From top
                            // page상단으로부터 frame상단까지의 offset
                            posX = Transform.translateHwp2Office(table.horzOffset);
                            xProps.setPropertyValue("HoriOrientPosition", posX);
                        }
                        break;
                    case CENTER:
                        xProps.setPropertyValue("HoriOrientRelation", RelOrientation.PAGE_FRAME); // 7:EntirePage,
                                                                                                  // 8:PageTextArea
                        if (table.horzOffset == 0) {
                            xProps.setPropertyValue("HoriOrient", HoriOrientation.CENTER); // 1:Top, 2:Bottom, 2:Center,
                                                                                           // 0:NONE(From top)
                        } else {
                            xProps.setPropertyValue("HoriOrient", HoriOrientation.NONE); // 0:NONE=From top
                            // 중간지점에서 frame 중심까지의 offset -> page상단부터의 frame상단까지 offset으로 계산
                            posX = (Transform.translateHwp2Office(page.width)
                                    - Transform.translateHwp2Office(table.width)) / 2
                                    + Transform.translateHwp2Office(table.horzOffset);
                            xProps.setPropertyValue("HoriOrientPosition", posX);
                        }
                        break;
                    case RIGHT: // RIGHT
                    case OUTSIDE:
                        xProps.setPropertyValue("HoriOrientRelation", RelOrientation.PAGE_FRAME); // 7:EntirePage,
                                                                                                  // 8:PageTextArea
                        if (table.horzOffset == 0) {
                            xProps.setPropertyValue("HoriOrient", HoriOrientation.RIGHT); // 1:Top, 2:Bottom, 2:Center,
                                                                                          // 0:NONE(From top)
                        } else {
                            xProps.setPropertyValue("HoriOrient", HoriOrientation.NONE); // 0:NONE=From top
                            // page하단에서 frame 하단까지의 offset을 -> page상단부터의 frame상단까지 offset으로 계산
                            posX = Transform.translateHwp2Office(page.width)
                                    - Transform.translateHwp2Office(table.width)
                                    - Transform.translateHwp2Office(table.horzOffset);
                            xProps.setPropertyValue("HoriOrientPosition", posX);
                        }
                        break;
                    }
                    break;
                case PAGE:
                    switch (table.horzAlign) {
                    case LEFT: // LEFT
                    case INSIDE:
                        xProps.setPropertyValue("HoriOrientRelation", RelOrientation.PAGE_PRINT_AREA); // 7:EntirePage,
                                                                                                       // 8:PageTextArea
                        if (table.horzOffset == 0) {
                            xProps.setPropertyValue("HoriOrient", HoriOrientation.LEFT); // 1:Top, 2:Bottom, 2:Center,
                                                                                         // 0:NONE(From top)
                        } else {
                            xProps.setPropertyValue("HoriOrient", HoriOrientation.NONE); // 0:NONE=From left
                            // page상단으로부터 frame상단까지의 offset
                            posX = Transform.translateHwp2Office(table.horzOffset);
                            xProps.setPropertyValue("HoriOrientPosition", posX);
                        }
                        break;
                    case CENTER:
                        xProps.setPropertyValue("HoriOrientRelation", RelOrientation.PAGE_PRINT_AREA); // 7:EntirePage,
                                                                                                       // 8:PageTextArea
                        if (table.horzOffset == 0) {
                            xProps.setPropertyValue("HoriOrient", HoriOrientation.CENTER); // 1:Top, 2:Bottom, 2:Center,
                                                                                           // 0:NONE(From top)
                        } else {
                            xProps.setPropertyValue("HoriOrient", HoriOrientation.NONE); // 0:NONE=From left
                            // 중간지점에서 frame 중심까지의 offset -> page상단부터의 frame상단까지 offset으로 계산
                            int pageWidth = Transform.translateHwp2Office(page.width)
                                    - Transform.translateHwp2Office(page.marginLeft)
                                    - Transform.translateHwp2Office(page.marginRight);
                            posX = (pageWidth - Transform.translateHwp2Office(table.width)) / 2;
                            posX += Transform.translateHwp2Office(table.horzOffset);
                            xProps.setPropertyValue("HoriOrientPosition", posX);
                        }
                        break;
                    case RIGHT: // RIGHT
                    case OUTSIDE:
                        xProps.setPropertyValue("HoriOrientRelation", RelOrientation.PAGE_PRINT_AREA); // 7:EntirePage,
                                                                                                       // 8:PageTextArea
                        if (table.horzOffset == 0) {
                            xProps.setPropertyValue("HoriOrient", HoriOrientation.RIGHT); // 1:Top, 2:Bottom, 2:Center,
                                                                                          // 0:NONE(From top)
                        } else {
                            xProps.setPropertyValue("HoriOrient", HoriOrientation.NONE); // 0:NONE=From left
                            // page하단에서 frame 하단까지의 offset을 -> page상단부터의 frame상단까지 offset으로 계산
                            int pageWidth = Transform.translateHwp2Office(page.width)
                                    - Transform.translateHwp2Office(page.marginLeft)
                                    - Transform.translateHwp2Office(page.marginRight);
                            posX = pageWidth - Transform.translateHwp2Office(table.width)
                                    - Transform.translateHwp2Office(table.horzOffset);
                            xProps.setPropertyValue("HoriOrientPosition", posX);
                        }
                        break;
                    }
                    break;
                case COLUMN:
                case PARA:
                    switch (table.horzAlign) {
                    case LEFT: // LEFT
                    case INSIDE:
                        xProps.setPropertyValue("HoriOrientRelation", RelOrientation.PRINT_AREA); // 1:paragraph text
                                                                                                  // area
                        if (table.horzOffset == 0) {
                            xProps.setPropertyValue("HoriOrient", HoriOrientation.LEFT); // 1:Top, 2:Bottom, 2:Center,
                                                                                         // 0:NONE(From top)
                        } else {
                            xProps.setPropertyValue("HoriOrient", HoriOrientation.NONE); // 0:NONE=From left
                            // page상단으로부터 frame상단까지의 offset
                            posX = Transform.translateHwp2Office(table.horzOffset);
                            xProps.setPropertyValue("HoriOrientPosition", posX);
                        }
                        break;
                    case CENTER:
                        xProps.setPropertyValue("HoriOrientRelation", RelOrientation.PRINT_AREA); // 7:EntirePage,
                                                                                                  // 8:PageTextArea
                        if (table.horzOffset == 0) {
                            xProps.setPropertyValue("HoriOrient", HoriOrientation.CENTER); // 1:Top, 2:Bottom, 2:Center,
                                                                                           // 0:NONE(From top)
                        } else {
                            xProps.setPropertyValue("HoriOrient", HoriOrientation.NONE); // 0:NONE=From left
                            // 중간지점에서 frame 중심까지의 offset -> page상단부터의 frame상단까지 offset으로 계산
                            int pageWidth = Transform.translateHwp2Office(page.width)
                                    - Transform.translateHwp2Office(page.marginLeft)
                                    - Transform.translateHwp2Office(page.marginRight);
                            posX = (pageWidth - Transform.translateHwp2Office(table.width)) / 2;
                            posX += Transform.translateHwp2Office(table.horzOffset);
                            xProps.setPropertyValue("HoriOrientPosition", posX);
                        }
                        break;
                    case RIGHT: // RIGHT
                    case OUTSIDE:
                        xProps.setPropertyValue("HoriOrientRelation", RelOrientation.PRINT_AREA); // 7:EntirePage,
                                                                                                  // 8:PageTextArea
                        if (table.horzOffset == 0) {
                            xProps.setPropertyValue("HoriOrient", HoriOrientation.RIGHT); // 1:Top, 2:Bottom, 2:Center,
                                                                                          // 0:NONE(From top)
                        } else {
                            xProps.setPropertyValue("HoriOrient", HoriOrientation.NONE); // 0:NONE=From left
                            // page하단에서 frame 하단까지의 offset을 -> page상단부터의 frame상단까지 offset으로 계산
                            int pageWidth = Transform.translateHwp2Office(page.width)
                                    - Transform.translateHwp2Office(page.marginLeft)
                                    - Transform.translateHwp2Office(page.marginRight);
                            posX = pageWidth - Transform.translateHwp2Office(table.width)
                                    - Transform.translateHwp2Office(table.horzOffset);
                            xProps.setPropertyValue("HoriOrientPosition", posX);
                        }
                        break;
                    }
                    break;
                }
            }
        } catch (IllegalArgumentException | UnknownPropertyException | PropertyVetoException
                | WrappedTargetException e) {
            log.log(Level.SEVERE, e.toString(), e);
        }
    }

    private static void setFrameWrapStyle(XPropertySet xPropSet, Ctrl_Table shape) {

        // wrapStyle; // 0:어울림, 1:자리차지, 2:글 뒤로, 3:글 앞으로
        // wrapText; // 0:양쪽, 1:왼쪽, 2:오른쪽, 3:큰쪽
        try {
            switch (shape.textWrap) {
            case SQUARE: // 어울림
                xPropSet.setPropertyValue("Opaque", true);
                xPropSet.setPropertyValue("AllowOverlap", true); // THROUGH에서는 효과 없음.

                WrapTextMode wrapText = WrapTextMode.NONE;
                switch (shape.textFlow) {
                case 0x0: // 양쪽
                    wrapText = WrapTextMode.PARALLEL;
                    break;
                case 0x1: // 왼쪽
                    wrapText = WrapTextMode.LEFT;
                    break;
                case 0x2: // 오른쪽
                    wrapText = WrapTextMode.RIGHT;
                    break;
                case 0x3: // 큰쪽
                    wrapText = WrapTextMode.DYNAMIC;
                    break;
                }
                if (shape.treatAsChar == false) {
                	try {
                		xPropSet.setPropertyValue("SurroundContour", false);// contour는 THROUGH에서는 효과 없음
                	} catch (UnknownPropertyException e) {
                        log.log(Level.SEVERE, e.toString(), e);
                	}
                }
            	try {
            		xPropSet.setPropertyValue("TextWrap", wrapText);
            	} catch (UnknownPropertyException e) {
                    log.log(Level.SEVERE, e.toString(), e);
            	}
                break;
            case TOP_AND_BOTTOM: // 자리차지
                xPropSet.setPropertyValue("Opaque", true);
                if (shape.treatAsChar == false) {
                	try {
                		xPropSet.setPropertyValue("AllowOverlap", false); // issue #65 수정
                	} catch (UnknownPropertyException e) {
                        log.log(Level.SEVERE, e.toString(), e);
                	}
                }
                try {
                	xPropSet.setPropertyValue("TextWrap", WrapTextMode.NONE);
            	} catch (UnknownPropertyException e) {
                    log.log(Level.SEVERE, e.toString(), e);
            	}
                break;
            case BEHIND_TEXT: // 글 뒤로
                xPropSet.setPropertyValue("Opaque", false);
                if (shape.treatAsChar == false) {
                	try {
	                    xPropSet.setPropertyValue("AllowOverlap", true); // THROUGH에서는 효과 없음.
	                    xPropSet.setPropertyValue("IsAutomaticContour", false);
                	} catch (UnknownPropertyException e) {
                        log.log(Level.SEVERE, e.toString(), e);
                	}
                }
                try {
                	xPropSet.setPropertyValue("TextWrap", WrapTextMode.THROUGH);
            	} catch (UnknownPropertyException e) {
                    log.log(Level.SEVERE, e.toString(), e);
            	}
                break;
            case IN_FRONT_OF_TEXT: // 글 앞으로
                xPropSet.setPropertyValue("Opaque", true);
                if (shape.treatAsChar == false) {
                	try {
                		xPropSet.setPropertyValue("AllowOverlap", true); // THROUGH에서는 효과 없음.
                	} catch (UnknownPropertyException e) {
                        log.log(Level.SEVERE, e.toString(), e);
                	}
                }
                try {
                	xPropSet.setPropertyValue("TextWrap", WrapTextMode.DYNAMIC);
            	} catch (UnknownPropertyException e) {
                    log.log(Level.SEVERE, e.toString(), e);
            	}
                break;
            }
            WriterContext active = WriterContext.getActiveContext();
            if (active != null) {
                active.registerShapeZOrder(xPropSet, shape.zOrder);
            }
        } catch (UnknownPropertyException | PropertyVetoException  | WrappedTargetException e) {
            log.log(Level.SEVERE, e.toString(), e);
        }
    }

    /** 캡션이 표 위에 있는가 (캡션 속성 bit 0-1: 0 왼쪽, 1 오른쪽, 2 위, 3 아래) */
    private static boolean isCaptionTop(Ctrl_Table table) {
        return table.caption != null && table.caption.size() > 0 && (table.captionAttr & 0x03) == 0x02;
    }

    /**
     * 위 캡션 문단을 마무리한다: 다음 문단(표)과 함께 두고(한글은 캡션이 표에 붙어 있다), 캡션 문단이 끝나지 않았으면
     * 문단을 나눈다 (캡션 끝의 문단 나눔은 본문(step 2)에서만 넣는다)
     */
    private static void breakAfterCaption(XText xText, XTextCursor xCursor) {
        XParagraphCursor pc = UnoRuntime.queryInterface(XParagraphCursor.class, xCursor);
        if (pc == null) return;
        try {
            pc.gotoEnd(false);
            if (pc.isStartOfParagraph()) {
                // 이미 나뉘었다: 앞 문단이 캡션
                XParagraphCursor prev = UnoRuntime.queryInterface(XParagraphCursor.class,
                        xText.createTextCursorByRange(xCursor.getStart()));
                if (prev != null && prev.gotoPreviousParagraph(false)) {
                    UnoRuntime.queryInterface(XPropertySet.class, prev).setPropertyValue("ParaKeepTogether", true);
                }
            } else {
                XPropertySet props = UnoRuntime.queryInterface(XPropertySet.class, pc);
                props.setPropertyValue("ParaKeepTogether", true);
                xText.insertControlCharacter(xCursor, com.sun.star.text.ControlCharacter.PARAGRAPH_BREAK, false);
                props.setPropertyValue("ParaKeepTogether", false);
            }
        } catch (com.sun.star.uno.Exception e) {
            log.log(Level.SEVERE, e.toString(), e);
        }
    }

    static void addCaptionString(WriterContext wContext, XText xFrameText, XTextCursor xFrameCursor, Ctrl_Table table, int step) throws HwpParseException {
        addCaptionString(wContext, xFrameText, xFrameCursor, table, 0, 0, step);
    }

    static void addCaptionString(WriterContext wContext, XText xFrameText, XTextCursor xFrameCursor, Ctrl_Table table,
            int leftSpacing, int rightSpacing, int step) throws HwpParseException {
        if (table.caption == null || table.caption.size() == 0)
            return;

        XParagraphCursor paraCursor = UnoRuntime.queryInterface(XParagraphCursor.class, xFrameCursor);
        XPropertySet paraProps = UnoRuntime.queryInterface(XPropertySet.class, paraCursor);

        List<String> capStr = new ArrayList<String>();
        List<Short> capCharShape = new ArrayList<Short>();     // 조각별 글자 모양 (-1: 앞 조각의 모양을 따른다)
        short[] charShapeID = new short[1];
        Optional<Ctrl> ctrlOp = table.caption.stream().filter(c -> c.p != null)
        		                             .flatMap(c -> c.p.stream())
        		                             .filter(c -> c instanceof ParaText).findFirst();
        if (ctrlOp.isPresent()) {
            charShapeID[0] = (short) ((ParaText) ctrlOp.get()).charShapeId;
        }

        HwpCallback callback = new HwpCallback() {
            @Override
            public void onAutoNumber(Ctrl_AutoNumber autoNumber, int paraStyleID, int paraShapeID) {
                capCharShape.add((short) -1);
                capStr.add(Integer.toString(++autoNum));
            };

            @Override
            public boolean onTab(String info) {
                capStr.add("\t");
                capCharShape.add((short) -1);
                return true;
            };

            @Override
            public boolean onText(String content, int charShapeId, int charPos, boolean append) {
                capStr.add(content);
                capCharShape.add((short) charShapeId);
                charShapeID[0] = (short) charShapeId;
                return true;
            }

            @Override
            public boolean onParaBreak() {
                capStr.add("\r");
                capCharShape.add((short) -1);
                return true;
            }
        };
        // 캡션 문단을 모두 넣는다 (기존: 첫 문단만 넣어 첫 문단이 빈 캡션은 글이 사라졌음)
        for (HwpParagraph capPara : table.caption) {
            HwpRecurs.printParaRecurs(wContext, wContext, capPara, callback, step);
        }
        if (capStr.size() > 0) {
            if (step > 2) { // 본문위에 table은 step=2, Frame내에 들어간 table은 step=3
                if (capStr.get(capStr.size() - 1).equals("\r")) { // 마지막이 PARA_BREAK라면 출력하지 않음.
                    capStr.remove(capStr.size() - 1);
                    capCharShape.remove(capCharShape.size() - 1);
                }
            }

            String styleName = ConvPara.getStyleName((int) table.caption.get(0).paraStyleID);
            HwpRecord_ParaShape captionParaShape = wContext.getParaShape(table.caption.get(0).paraShapeID);
            HwpRecord_CharShape captionCharShape = wContext.getCharShape(charShapeID[0]);

            try {
                paraProps.setPropertyValue("ParaStyleName", styleName);
                ConvPara.setParagraphProperties(paraProps, captionParaShape, wContext.getDocInfo().compatibleDoc, captionCharShape.lineSpaceAlpha);
                HwpRecord_BorderFill borderFill = wContext.getBorderFill(captionCharShape.borderFillIDRef);
                ConvPara.setCharacterProperties(paraProps, captionCharShape, borderFill, step);
                paraProps.setPropertyValue("ParaTopMargin", Transform.translateHwp2Office(table.captionSpacing));
                paraProps.setPropertyValue("ParaBottomMargin", Transform.translateHwp2Office(table.captionSpacing));
                paraProps.setPropertyValue("ParaLeftMargin", Transform.translateHwp2Office(leftSpacing));
                paraProps.setPropertyValue("ParaRightMargin", Transform.translateHwp2Office(rightSpacing));
                ConvGraphics.insertCaptionText(wContext, xFrameText, xFrameCursor, paraProps, capStr, capCharShape, step);
            } catch (Exception e) {
                log.log(Level.SEVERE, e.toString(), e);
            }
        }
    }
    
    public static String mkCellNameBeforeMerge(TblCell[][] cellArray, int x, int y, int mergedY) {
        // cell에 대한 알파벳을 가져오려면,
        // null을 포함하고 (아직 머지하기 전의 알파벳을 구해야 하므로), nullColCount
        // 이전 row에서 rowpan으로 인한 colspan 분량을 빼고, otherRowsColSpan
        // 현재 row에서 자리 차지하는 알파벳 갯수 증가. curRowsCount

        int nullColCount = 0;
        for (int col = 0; col < x; col++) {
            if (cellArray[y][col] == null) {
                nullColCount++;
            }
        }

        int otherRowsColSpan = Arrays.stream(cellArray).flatMap(row -> Arrays.stream(row))
                .filter(cell -> cell != null && cell.rowAddr <= mergedY && cell.colAddr <= x
                        && cell.rowAddr + (cell.rowSpan - 1) >= y)
                .map(cell -> Integer.valueOf(cell.colSpan)).reduce(0, Integer::sum);

        int curRowsCount = (int) Arrays.stream(cellArray).flatMap(row -> Arrays.stream(row))
                .filter(cell -> cell != null)
                .filter(cell -> (cell.rowAddr <= mergedY && cell.rowAddr + (cell.rowSpan - 1) >= y && cell.colAddr < x)
                        || (cell.rowAddr == y && cell.colAddr < x))
                .count();

        int xx = (nullColCount + curRowsCount - otherRowsColSpan) / 26;
        int xxx = (nullColCount + curRowsCount - otherRowsColSpan) % 26;
        return (xx > 0 ? "" + ((char) ('a' + (xxx))) : "" + ((char) ('A' + xxx))) + (y + 1);
    }

    /** 첫 행부터 연속으로 제목 셀(header)이 있는 행의 수. 제목 셀 정보가 없으면(HWP) 0 */
    private static int countHeaderRows(Ctrl_Table table) {
        if (table.cells == null) return 0;
        java.util.Set<Integer> headerRowSet = new java.util.HashSet<Integer>();
        for (TblCell cell : table.cells) {
            if (cell.header) headerRowSet.add((int) cell.rowAddr);
        }
        int rows = 0;
        while (headerRowSet.contains(rows)) rows++;
        return rows;
    }

    private static void setCellPara(String cellName, TblCell cell, XTextTable xtable, Ctrl_Table table,
            WriterContext wContext, HwpCallback cb, int step) throws HwpParseException {
        ConvGraphics.cellDepth++;
        try {
            setCellParaImpl(cellName, cell, xtable, table, wContext, cb, step);
        } finally {
            ConvGraphics.cellDepth--;
        }
    }

    private static void setCellParaImpl(String cellName, TblCell cell, XTextTable xtable, Ctrl_Table table,
            WriterContext wContext, HwpCallback cb, int step) throws HwpParseException {
        XCell xCell = xtable.getCellByName(cellName);
        if (xCell == null) {
            log.fine("Can't get CellName:" + cellName);
            return;
        }
        XText cellText = UnoRuntime.queryInterface(XText.class, xCell);
        if (cellText == null) {
            log.fine("Can't get CellText");
            return;
        }
        XTextCursor cellCursor = cellText.createTextCursor();
        if (cellCursor == null)
            return;

        WriterContext childContext = new WriterContext();
        childContext.mContext = wContext.mContext;
        childContext.mDesktop = wContext.mDesktop;
        childContext.mMCF = wContext.mMCF;
        childContext.mMSF = wContext.mMSF;
        childContext.mMyDocument = wContext.mMyDocument;
        childContext.userHomeDir = wContext.userHomeDir;
        childContext.mText = cellText;
        childContext.mTextCursor = cellCursor;

        // parabreak 앞으로 이동
        cellCursor.gotoStart(false);

        for (int paraIndex = 0; paraIndex < cell.paras.size(); paraIndex++) {
            boolean isLastPara = (paraIndex == cell.paras.size() - 1) ? true : false;
            HwpParagraph para = cell.paras.get(paraIndex);

            String styleName = ConvPara.getStyleName((int) para.paraStyleID);
            log.finer("StyleID=" + para.paraStyleID + ", StyleName=" + styleName);
            if (styleName == null || styleName.isEmpty()) {
                log.fine("Style Name is empty");
            }

            short[] charShapeID = new short[1];
            if (para.p != null) {
                Optional<Ctrl> ctrlOp = para.p.stream().filter(ctrl -> ctrl!=null).findFirst();
                if (ctrlOp.isPresent()) {
                    Ctrl ctrl = ctrlOp.get();
                    if (ctrl instanceof ParaText) {
                        charShapeID[0] = (short) ((ParaText) ctrlOp.get()).charShapeId;
                    } else if (ctrl instanceof Ctrl_Character) {
                        charShapeID[0] = (short) ((Ctrl_Character) ctrlOp.get()).charShapeId;
                    }
                }
            }
            HwpRecord_Style paraStyle = wContext.getParaStyle(para.paraStyleID);
            HwpRecord_ParaShape paraShape = wContext.getParaShape(para.paraShapeID);
            HwpRecord_CharShape charShape = wContext.getCharShape(charShapeID[0]);

            if (para.p == null || para.p.size() == 0) {
                if (isLastPara == false) {
                    HwpRecurs.insertParaString(childContext, "\r", para.lineSegs, styleName, paraStyle, paraShape,
                            charShape, true, true, step);
                } else {
                    // 셀의 마지막 빈 문단도 문단/글자 모양을 적용한다 (안 하면 앞 문단 모양이나 기본값이 남는다)
                    HwpRecurs.beforeParaBreak(childContext, cellParaShape(wContext, table, paraShape, cell), charShape, false, true, step);
                }
                continue;
            }
            // 글자가 들어간 문단인지 (마지막 문단에 글자가 없으면 문단 끝에서 문단 모양을 적용한다)
            final boolean[] textDone = new boolean[1];

            HwpCallback callback = new HwpCallback() {
                @Override
                public void onAutoNumber(Ctrl_AutoNumber autoNumber, int paraStyleID, int paraShapeID) {
                    // 머리말/꼬리말 안의 표에 들어있는 쪽번호, 전체쪽수는 필드로 넣는다.
                    if (autoNumber.numType != Ctrl_AutoNumber.NumType.PAGE
                            && autoNumber.numType != Ctrl_AutoNumber.NumType.TOTAL_PAGE) {
                        return;
                    }
                    try {
                        XTextField numField;
                        if (autoNumber.numType == Ctrl_AutoNumber.NumType.TOTAL_PAGE) {
                            numField = UnoRuntime.queryInterface(XTextField.class,
                                    wContext.mMSF.createInstance("com.sun.star.text.textfield.PageCount"));
                        } else {
                            numField = UnoRuntime.queryInterface(XTextField.class,
                                    wContext.mMSF.createInstance("com.sun.star.text.textfield.PageNumber"));
                        }
                        XPropertySet numFieldProp = UnoRuntime.queryInterface(XPropertySet.class, numField);
                        numFieldProp.setPropertyValue("NumberingType", com.sun.star.style.NumberingType.ARABIC);
                        if (autoNumber.numType == Ctrl_AutoNumber.NumType.PAGE) {
                            numFieldProp.setPropertyValue("SubType", PageNumberType.CURRENT);
                        }

                        childContext.mTextCursor.gotoEnd(false);
                        HwpRecord_CharShape fieldCharShape = wContext.getCharShape(charShapeID[0]);
                        if (fieldCharShape != null) {
                            XPropertySet cursorProps = UnoRuntime.queryInterface(XPropertySet.class, childContext.mTextCursor);
                            ConvPara.setCharacterProperties(cursorProps, fieldCharShape,
                                    wContext.getBorderFill(fieldCharShape.borderFillIDRef), step);
                        }
                        childContext.mText.insertTextContent(childContext.mTextCursor, numField, false);
                        childContext.mTextCursor.gotoEnd(false);
                    } catch (Exception e) {
                        log.log(Level.SEVERE, e.toString(), e);
                    }
                };

                @Override
                public boolean onTab(String info) {
                    HwpRecurs.insertParaString(childContext, "\t", para.lineSegs, styleName, paraStyle, paraShape,
                            charShape, true, true, step);
                    return true;
                };

                @Override
                public boolean onText(String content, int charShapeId, int charPos, boolean append) {
                    String styleNameTemp = ConvPara.getStyleName((int) para.paraStyleID);
                    HwpRecord_Style paraStyleTemp = wContext.getParaStyle(para.paraStyleID);
                    HwpRecord_ParaShape paraShape = wContext.getParaShape(para.paraShapeID);
                    HwpRecord_ParaShape paraShapeTemp = cellParaShape(wContext, table, paraShape, cell);
                    HwpRecord_CharShape charShape = wContext.getCharShape((short) charShapeId);
                    charShapeID[0] = (short) charShapeId;
                    HwpRecurs.insertParaString(childContext, content, para.lineSegs, styleNameTemp, paraStyleTemp,
                                               paraShapeTemp, charShape, append, true, step);
                    textDone[0] = true;
                    return true;
                }

                @Override
                public boolean onParaBreak() {
                    if (isLastPara == false) {
                    	return false;
                    } else {
                        if (textDone[0] == false) {
                            // 글자 없는 마지막 문단 (그림/표만 있거나 빈 문단): 문단 끝 글자 모양으로 문단 모양을 적용한다
                            HwpRecurs.beforeParaBreak(childContext, cellParaShape(wContext, table, paraShape, cell),
                                                      wContext.getCharShape(lastCharShapeId(para, charShapeID[0])), false, true, step);
                        }
                    	return true;
                    }
                }
            };
            HwpRecurs.printParaRecurs(childContext, wContext, para, callback, 2);
        }
    }

    /**
     * 셀 문단의 문단 모양 (복사본). 셀에 문단이 하나뿐이고 한 줄이면 줄 간격을 최소 100 으로 한다 (LibreOffice 와 한글의 간격 차이 해소).
     * 한글이 저장한 줄 정보로 여러 줄인 문단은 원래 줄 간격을 둔다 (기존: 여러 줄도 100 이 되어 줄 사이가 한글보다 좁았다).
     * 줄 정보가 없으면 (HWPX 저장 결과, 다른 도구가 만든 파일) 글자 폭으로 줄 수를 어림한다 (estimateMultiLine)
     * 표 다음 문단 간격 보정은 본문에서만 한다 (함께 쓰는 레코드에 남은 값을 지운다)
     */
    private static HwpRecord_ParaShape cellParaShape(WriterContext wContext, Ctrl_Table table,
                                                     HwpRecord_ParaShape paraShape, TblCell cell) {
        if (paraShape == null) {
            return paraShape;
        }
        try {
            HwpRecord_ParaShape temp = HwpRecord_ParaShape.clone(paraShape);
            temp.firstAfterTable = false;
            HwpParagraph only = cell.paras.size() == 1 ? cell.paras.get(0) : null;
            boolean oneLine = only != null && (only.lineSegList == null || only.lineSegList.isEmpty()
                                                ? !estimateMultiLine(wContext, table, cell, only, paraShape)
                                                : only.lineSegList.size() <= 1);
            if (oneLine) {
                temp.origLineSpacingType = paraShape.lineSpacingType;    // HWPX 저장이 원래 값으로 쓴다
                temp.origLineSpacing = paraShape.lineSpacing;
                temp.lineSpacing = 100;
                temp.lineSpacingType = 0x3;
            }
            return temp;
        } catch (java.lang.ClassNotFoundException | IOException e) {
            log.log(Level.SEVERE, e.toString(), e);
            return paraShape;
        }
    }

    /**
     * 줄 정보가 없는 셀 문단이 한글에서 여러 줄이 되는지 어림한다: 줄 바꿈 문자가 있거나, 글자 폭 합이 셀 안쪽 폭보다 크면 여러 줄.
     * 글자 폭은 기준 크기 x 장평 x 상대 크기에 자간을 더한 값으로, 한글/한자 등 전각 글자는 1, 그 밖은 0.5 글자로 본다
     */
    private static boolean estimateMultiLine(WriterContext wContext, Ctrl_Table table, TblCell cell,
                                             HwpParagraph para, HwpRecord_ParaShape paraShape) {
        if (para.p == null) return false;
        int avail = cell.width;
        if (cell.hasMargin && cell.margin != null) {
            avail -= cell.margin[0] + cell.margin[1];
        } else if (table != null) {
            avail -= table.inLSpace + table.inRSpace;
        }
        if (paraShape != null) {
            avail -= Math.max(paraShape.marginLeft, 0) / 2 + Math.max(paraShape.marginRight, 0) / 2;
        }
        if (avail <= 0) return false;
        double width = 0;
        for (Ctrl c : para.p) {
            if (c instanceof Ctrl_Character) {
                if (((Ctrl_Character) c).ctrlChar == Ctrl_Character.CtrlCharType.LINE_BREAK) return true;
            } else if (c instanceof ParaText) {
                ParaText t = (ParaText) c;
                if (t.text == null) continue;
                HwpRecord_CharShape cs = wContext.getCharShape((short) t.charShapeId);
                double size = cs == null || cs.height <= 0 ? 1000 : cs.height;
                for (int i = 0; i < t.text.length(); i++) {
                    char ch = t.text.charAt(i);
                    boolean wide = ch >= 0x1100 && (ch <= 0x11FF || ch >= 0x2E80) && ch < 0xFF61;
                    int lang = wide ? 0 : 1;
                    double ratio = cs == null || cs.ratio[lang] <= 0 ? 1 : cs.ratio[lang] / 100.0;
                    double rel = cs == null || cs.relSize[lang] <= 0 ? 1 : cs.relSize[lang] / 100.0;
                    double spacing = cs == null ? 0 : cs.spacing[lang] / 100.0;
                    double em = size * rel;
                    width += em * ((wide ? 1.0 : 0.5) * ratio + spacing);
                }
                if (width > avail) return true;
            }
        }
        return false;
    }

    /**
     * 문서가 표로 끝나고 그 뒤에 빈 문단 하나만 남으면 그 문단을 숨긴다 (글자 숨김).
     * 한글은 표가 쪽을 거의 채워도 이 빈 문단을 같은 쪽에 두는데, LibreOffice 는 표가 조금만 커도 다음 쪽으로 넘겨 빈 쪽이 생긴다.
     * 숨김은 HWPX 저장에 쓰지 않으므로 저장 결과는 그대로다. 글자나 고정 개체가 있는 문단은 두지 않는다
     */
    public static void hideTrailingEmptyPara(WriterContext wContext) {
        try {
            com.sun.star.container.XEnumerationAccess ea = UnoRuntime.queryInterface(
                    com.sun.star.container.XEnumerationAccess.class, wContext.mText);
            if (ea == null) return;
            com.sun.star.container.XEnumeration en = ea.createEnumeration();
            Object prev = null, last = null;
            while (en.hasMoreElements()) {
                prev = last;
                last = en.nextElement();
            }
            if (prev == null || last == null) return;
            com.sun.star.lang.XServiceInfo prevInfo = UnoRuntime.queryInterface(com.sun.star.lang.XServiceInfo.class, prev);
            com.sun.star.lang.XServiceInfo lastInfo = UnoRuntime.queryInterface(com.sun.star.lang.XServiceInfo.class, last);
            if (prevInfo == null || !prevInfo.supportsService("com.sun.star.text.TextTable")) return;
            if (lastInfo == null || !lastInfo.supportsService("com.sun.star.text.Paragraph")) return;
            com.sun.star.text.XTextRange range = UnoRuntime.queryInterface(com.sun.star.text.XTextRange.class, last);
            if (range == null || !range.getString().isEmpty()) return;
            com.sun.star.container.XContentEnumerationAccess ca = UnoRuntime.queryInterface(
                    com.sun.star.container.XContentEnumerationAccess.class, last);
            if (ca != null && ca.createContentEnumeration("com.sun.star.text.TextContent").hasMoreElements()) return;
            XPropertySet props = UnoRuntime.queryInterface(XPropertySet.class, last);
            if (props != null) props.setPropertyValue("CharHidden", Boolean.TRUE);
        } catch (Exception | com.sun.star.uno.RuntimeException e) {
            log.log(Level.FINE, e.toString(), e);
        }
    }

    /** 문단 끝(PARAGRAPH_BREAK)의 글자 모양. 없으면 def */
    private static short lastCharShapeId(HwpParagraph para, short def) {
        if (para.p != null) {
            for (int i = para.p.size() - 1; i >= 0; i--) {
                Ctrl c = para.p.get(i);
                if (c instanceof Ctrl_Character
                        && ((Ctrl_Character) c).ctrlChar == Ctrl_Character.CtrlCharType.PARAGRAPH_BREAK) {
                    return (short) ((Ctrl_Character) c).charShapeId;
                }
            }
        }
        return def;
    }

    private static TblCell[][] removeAllNullColumns(TblCell[][] cellArray) {
        TblCell[][] newCellArray = null;
        List<Integer> allNullColList = new ArrayList<Integer>();

        int rowSize = cellArray.length;
        int maxColSize = Arrays.stream(cellArray).map(row -> row.length)
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting())).entrySet().stream()
                .max(Map.Entry.comparingByValue()).get().getKey();

        for (int col = 0; col < maxColSize; col++) {
            int nCol = col;
            boolean exists = IntStream.range(0, rowSize).mapToObj(r -> cellArray[r][nCol]).anyMatch(c -> c != null);
            if (exists == false) {
                allNullColList.add(col);
            }
        }

        if (allNullColList.size() > 0) {
            // Collections.reverse(allNullColList);
            newCellArray = new TblCell[cellArray.length][maxColSize - allNullColList.size()];
            for (int oldCol = 0, newCol = 0; oldCol < maxColSize; oldCol++) {
                if (allNullColList.contains(oldCol) == false) {
                    // all null 칼럼이 아니면,
                    for (int row = 0; row < newCellArray.length; row++) {
                        newCellArray[row][newCol] = cellArray[row][oldCol];
                        if (newCellArray[row][newCol] != null) {
                            newCellArray[row][newCol].rowAddr = (short) row;
                            newCellArray[row][newCol].colAddr = (short) newCol;
                        }
                    }
                    newCol++;
                } else {
                    // all null 칼럼이라면,
                    for (int row = 0; row < newCellArray.length; row++) {
                        log.finest("Removing null column. originalCol=" + oldCol + ", row=" + row);
                        if (newCol > 0) {
                            int nRow = row, nNewCol = newCol;
                            Optional<Integer> lastColOp = Arrays.stream(newCellArray[row]).filter(c -> c != null)
                                    .filter(c -> c.colAddr < nNewCol).map(c -> Integer.valueOf(c.colAddr))
                                    .reduce(Integer::max);
                            if (lastColOp.isPresent()) {
                                int lastCol = lastColOp.get();
                                if (newCellArray[row][lastCol].colSpan > 1) {
                                    newCellArray[row][lastCol].colSpan -= 1;
                                }
                            }
                        }
                    }
                }
            }

        } else {
            newCellArray = cellArray;
        }
        return newCellArray;
    }

    private static int calculateEquasion(List<TblCell> list, int[] colWidth, int col, int span, boolean isColumn) {
        int ret = 0;

        if (span == 1) {
            for (TblCell cell : list) {
                if (isColumn) {
                    if (cell.width > 0 && cell.colSpan == 1 && cell.colAddr == col) {
                        ret = cell.width;
                        break;
                    }
                } else {
                    if (cell.height > 0 && cell.rowSpan == 1 && cell.rowAddr == col) {
                        ret = cell.height;
                        break;
                    }
                }
            }
        } else {
            // 예) span==5 일때
            // [-4] [-3] [-2] [-1] [ 0] [ ] [ ] [ ] [ ]
            // [ ] [-3] [-2] [-1] [ 0] [ 1] [ ] [ ] [ ]
            // [ ] [ ] [-2] [-1] [ 0] [ 1] [ 2] [ ] [ ]
            // [ ] [ ] [ ] [-1] [ 0] [ 1] [ 2] [ 3] [ ]
            // [ ] [ ] [ ] [ ] [ 0] [ 1] [ 2] [ 3] [ 4]
            // int span_width[] = new int[5];
            // for (TblCell cell: list) {
            // if (cell.width>0 && cell.colSpan==5 && cell.colAddr==col-4) {
            // span_width[0] = cell.width;
            // } else if (cell.width>0 && cell.colSpan==5 && cell.colAddr==col-3) {
            // span_width[1] = cell.width;
            // } else if (cell.width>0 && cell.colSpan==5 && cell.colAddr==col-2) {
            // span_width[2] = cell.width;
            // } else if (cell.width>0 && cell.colSpan==5 && cell.colAddr==col-1) {
            // span_width[3] = cell.width;
            // } else if (cell.width>0 && cell.colSpan==5 && cell.colAddr==col) {
            // span_width[4] = cell.width;
            // }
            // }
            // if (span_width[0]>0 && colWidth[col-4]>0 && colWidth[col-3]>0 &&
            // colWidth[col-2]>0 && colWidth[col-1]>0) {
            // ret = span_width[0] - colWidth[col-4] - colWidth[col-3] - colWidth[col-2] -
            // colWidth[col-1];
            // } else if (span_width[1]>0 && colWidth[col-3]>0 && colWidth[col-2]>0 &&
            // colWidth[col-1]>0 && colWidth[col+1]>0) {
            // ret = span_width[1] - colWidth[col-3] - colWidth[col-2] - colWidth[col-1] -
            // colWidth[col+1];
            // } else if (span_width[2]>0 && colWidth[col-2]>0 && colWidth[col-1]>0 &&
            // colWidth[col+1]>0 && colWidth[col+2]>0) {
            // ret = span_width[2] - colWidth[col-2] - colWidth[col-1] - colWidth[col+1] -
            // colWidth[col+2];
            // } else if (span_width[3]>0 && colWidth[col-1]>0 && colWidth[col+1]>0 &&
            // colWidth[col+2]>0 && colWidth[col+3]>0) {
            // ret = span_width[3] - colWidth[col-1] - colWidth[col+1] - colWidth[col+2] -
            // colWidth[col+3];
            // } else if (span_width[4]>0 && colWidth[col+1]>0 && colWidth[col+2]>0 &&
            // colWidth[col+3]>0 && colWidth[col+4]>0) {
            // ret = span_width[4] - colWidth[col+1] - colWidth[col+2] - colWidth[col+3] -
            // colWidth[col+4];
            // }

            int span_width[] = new int[span];
            for (TblCell cell : list) {
                for (int idx = 0; idx < span; idx++) {
                    if (isColumn) {
                        if (cell.width > 0 && cell.colSpan == span && cell.colAddr == col - (span - 1) + idx) {
                            span_width[idx] = cell.width;
                        }
                    } else {
                        if (cell.height > 0 && cell.rowSpan == span && cell.rowAddr == col - (span - 1) + idx) {
                            span_width[idx] = cell.height;
                        }
                    }
                }
            }
            for (int idx = 0; idx < span; idx++) {
                boolean proceed = true;
                if (span_width[idx] <= 0)
                    continue;

                for (int colStart = col - (span - 1) + idx; colStart <= col + idx; colStart++) {
                    if (colStart == col)
                        continue;
                    if (colWidth[colStart] <= 0) {
                        proceed = false;
                        break;
                    }
                }

                if (proceed) {
                    ret = span_width[idx];
                    for (int colStart = col - (span - 1) + idx; colStart <= col + idx; colStart++) {
                        if (colStart == col)
                            continue;
                        ret -= colWidth[colStart];
                    }
                    break;
                }
            }
        }

        return ret;
    }

    private static int[] calculateColumnWidth(TblCell[][] cellArray, int totalWidth) {
        int nWidth = cellArray[0].length;
        int[] colWidth = new int[nWidth];

        // print
        for (int row = 0; row < cellArray.length; row++) {
            log.finest("CELLS [" + row + "]=" + Arrays.stream(cellArray[row])
                    .map(cell -> cell == null ? "" : String.valueOf(cell.width)).collect(Collectors.joining(",")));
        }

        // span loop
        for (int span = 1; span < nWidth; span++) {
            if (Arrays.stream(colWidth).filter(w -> w == 0).count() == 0) {
                log.finest("Span Loop:"
                        + Arrays.stream(colWidth).mapToObj(w -> String.valueOf(w)).collect(Collectors.joining(",")));
                break;
            }
            // column loop
            for (int col = 0; col < nWidth; col++) {
                if (colWidth[col] != 0)
                    continue;
                int nSpan = span;
                int nCol = col;
                List<TblCell> colWidthList = Arrays.stream(cellArray).flatMap(Arrays::stream)
                        .filter(cell -> cell != null && cell.colSpan == nSpan && cell.colAddr <= nCol
                                && cell.colAddr + nSpan >= nCol)
                        .collect(Collectors.toList());
                colWidth[col] = calculateEquasion(colWidthList, colWidth, col, span, true);
            }
        }

        // span loop
        for (int span = 2; span < nWidth; span++) {
            if (Arrays.stream(colWidth).filter(w -> w == 0).count() == 0) {
                log.finest("Span Loop:"
                        + Arrays.stream(colWidth).mapToObj(w -> String.valueOf(w)).collect(Collectors.joining(",")));
                break;
            }
            // column loop
            for (int col = 0; col < nWidth; col++) {
                if (colWidth[col] != 0)
                    continue;
                int nSpan = span;
                int nCol = col;
                List<TblCell> colWidthList = Arrays.stream(cellArray).flatMap(Arrays::stream)
                        .filter(cell -> cell != null && cell.colSpan == nSpan && cell.colAddr <= nCol
                                && cell.colAddr + nSpan >= nCol)
                        .collect(Collectors.toList());
                colWidth[col] = calculateEquasion(colWidthList, colWidth, col, span, true);
            }
        }

        log.finest("caculated:"
                + Arrays.stream(colWidth).mapToObj(w -> String.valueOf(w)).collect(Collectors.joining(",")));
        long emptyCols = Arrays.stream(colWidth).filter(w -> w <= 0).count();
        long widthSum = Arrays.stream(colWidth).filter(w -> w > 0).sum();
        if (emptyCols > 0) {
            int delta = (int) ((totalWidth - widthSum) / emptyCols);
            for (int col = 0; col < nWidth; col++) {
                if (colWidth[col] <= 0) {
                    colWidth[col] = delta;
                }
            }
        }

        int[] reducedColWidth = IntStream.range(0, nWidth - 1).map(i -> colWidth[i]).toArray();
        log.finest("reduced:"
                + Arrays.stream(reducedColWidth).mapToObj(w -> String.valueOf(w)).collect(Collectors.joining(",")));

        return reducedColWidth;
    }

    private static int[] calculateRowHeight(TblCell[][] cellArray, int totalHeight) {
        int nRow = cellArray.length;
        int[] rowHeight = new int[nRow];

        if (nRow == 1) {
            rowHeight[0] = Arrays.stream(cellArray[0]).filter(c -> c!=null)
                                 .mapToInt(c -> c.height).min().orElse(0); 
        }
        // print
        for (int row = 0; row < cellArray.length; row++) {
            log.finest("CELLS [" + row + "]=" + Arrays.stream(cellArray[row])
                    .map(cell -> cell == null ? "" : String.valueOf(cell.height)).collect(Collectors.joining(",")));
        }

        // span loop
        for (int span = 1; span < nRow; span++) {
            if (Arrays.stream(rowHeight).filter(w -> w == 0).count() == 0) {
                log.finest("Span Loop:"
                        + Arrays.stream(rowHeight).mapToObj(w -> String.valueOf(w)).collect(Collectors.joining(",")));
                break;
            }
            // row loop
            for (int row = 0; row < nRow; row++) {
                if (rowHeight[row] != 0)
                    continue;
                int nSpan = span;
                int nR = row;
                List<TblCell> rowHeightList = Arrays.stream(cellArray).flatMap(Arrays::stream)
                        .filter(cell -> cell != null && cell.rowSpan == nSpan && cell.rowAddr <= nR
                                && cell.rowAddr + nSpan >= nR)
                        .collect(Collectors.toList());
                rowHeight[row] = calculateEquasion(rowHeightList, rowHeight, row, span, false);
            }
        }

        // span loop
        for (int span = 2; span < nRow; span++) {
            if (Arrays.stream(rowHeight).filter(w -> w == 0).count() == 0) {
                log.finest("Span Loop:"
                        + Arrays.stream(rowHeight).mapToObj(w -> String.valueOf(w)).collect(Collectors.joining(",")));
                break;
            }
            // row loop
            for (int row = 0; row < nRow; row++) {
                if (rowHeight[row] != 0)
                    continue;
                int nSpan = span;
                int nR = row;
                List<TblCell> rowHeightList = Arrays.stream(cellArray).flatMap(Arrays::stream)
                        .filter(cell -> cell != null && cell.rowSpan == nSpan && cell.rowAddr <= nR
                                && cell.rowAddr + nSpan >= nR)
                        .collect(Collectors.toList());
                rowHeight[row] = calculateEquasion(rowHeightList, rowHeight, row, span, false);
            }
        }

        log.finest("caculated:"
                + Arrays.stream(rowHeight).mapToObj(w -> String.valueOf(w)).collect(Collectors.joining(",")));
        return rowHeight;
    }

    /**
     * 행 높이를 얻지 못한 행이 있는가. 행 높이는 최소 높이로 넣으므로 표 높이와 합이 달라도 쓴다
     * (기존: 행 높이 합이 표 높이와 5% 넘게 다르면 모든 행 높이를 버렸다. 여러 쪽에 걸친 표는 표 높이가 첫 쪽 부분만이고,
     *  셀에 그림 등이 있으면 셀 높이가 실제보다 작게 저장되어 있어, 이런 표의 행 높이가 모두 빠졌다)
     */
    private static boolean hasNullRow(int[] rowHeight, int totalHeight) {
        long cnt = Arrays.stream(rowHeight).filter(w -> w <= 0).count();
        if (cnt > 0)
            return true;
        else
            return false;
    }
    
    /** 한글 그림 채우기 방식에 해당하는 배경 그림 위치. 크기에 맞추어/확대는 영역 전체, 바둑판식은 바둑판 */
    static GraphicLocation graphicLocation(HwpRecord_BorderFill.ImageFillType mode) {
        if (mode == null) return GraphicLocation.AREA;
        switch (mode) {
        case TILE:
        case TILE_HORZ_TOP:
        case TILE_HORZ_BOTTOM:
        case TILE_VERT_LEFT:
        case TILE_VERT_RIGHT:   return GraphicLocation.TILED;
        case CENTER:            return GraphicLocation.MIDDLE_MIDDLE;
        case CENTER_TOP:        return GraphicLocation.MIDDLE_TOP;
        case CENTER_BOTTOM:     return GraphicLocation.MIDDLE_BOTTOM;
        case LEFT_CENTER:       return GraphicLocation.LEFT_MIDDLE;
        case LEFT_TOP:          return GraphicLocation.LEFT_TOP;
        case LEFT_BOTTOM:       return GraphicLocation.LEFT_BOTTOM;
        case RIGHT_CENTER:      return GraphicLocation.RIGHT_MIDDLE;
        case RIGHT_TOP:         return GraphicLocation.RIGHT_TOP;
        case RIGHT_BOTTOM:      return GraphicLocation.RIGHT_BOTTOM;
        default:                return GraphicLocation.AREA;
        }
    }

    static void setBackGraphic(WriterContext wContext, XPropertySet xStyleProps, String binDataID,
            HwpRecord_BorderFill.ImageFillType mode) throws Exception, HwpParseException {
        // image ByteArray로 그림 그리기
        Object graphicProviderObject = wContext.mMCF.createInstanceWithContext("com.sun.star.graphic.GraphicProvider", wContext.mContext);
        XGraphicProvider xGraphicProvider = UnoRuntime.queryInterface(XGraphicProvider.class, graphicProviderObject);

        byte[] imageAsByteArray = null;
        String imageType = "";

        imageAsByteArray = wContext.getBinBytes(binDataID);
        imageType = wContext.getBinFormat(binDataID);

        if (imageAsByteArray == null || imageAsByteArray.length == 0) {
            log.severe("Something Wrong!!!. skip drawing");
            return;
        }

        PropertyValue[] v = new PropertyValue[2];
        v[0] = new PropertyValue();
        v[0].Name = "InputStream";
        v[0].Value = new ByteArrayToXInputStreamAdapter(imageAsByteArray);
        v[1] = new PropertyValue();
        v[1].Name = "MimeType";
        switch (imageType.toLowerCase()) {
        case "png":
            v[1].Value = "image/png";
            break;
        case "bmp":
            v[1].Value = "image/bmp";
            break;
        case "wmf":
            v[1].Value = "image/x-wmf";
            break;
        case "jpg":
        case "jpeg":
            v[1].Value = "image/jpeg";
            break;
        case "gif":
            v[1].Value = "image/gif";
            break;
        case "tif":
            v[1].Value = "image/tiff";
            break;
        case "svg":
            v[1].Value = "image/svg+xml";
            break;
        }

        XGraphic graphic = xGraphicProvider.queryGraphic(v);

        if (graphic == null) {
            log.severe("Error loading the image");
        } else {
            xStyleProps.setPropertyValue("BackGraphic", graphic);
            xStyleProps.setPropertyValue("BackTransparent", false);
            xStyleProps.setPropertyValue("BackGraphicLocation", graphicLocation(mode));
        }
    }

}
