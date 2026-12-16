/* Copyright (C) 2026 ebandal
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */
package HwpDoc.paragraph;

import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

/**
 * 변경 추적 표시 (HWPX hp:insertBegin/insertEnd/deleteBegin/deleteEnd). 글자 사이에 놓이며 길이는 없다.
 * 같은 Id 의 시작과 끝 사이 글자가 넣은(지운) 내용이다. TcId 는 header.xml 의 hh:trackChange id.
 * paraend="1" 이면 문단 끝(문단 나누기)까지 포함한다.
 * HWP 는 한글이 저장할 때 변경 내용을 반영한 결과만 쓰므로 (지운 글자는 빠짐) 따로 읽지 않는다.
 */
public class Ctrl_TrackChange extends Ctrl {
    public static final String CTRL_ID = "tchg";

    public boolean begin;
    public boolean delete;
    public int id;
    public int tcId;
    public boolean paraEnd;

    public Ctrl_TrackChange(Node node) {
        super(CTRL_ID);
        String name = node.getNodeName();
        begin = name.endsWith("Begin");
        delete = name.startsWith("hp:delete");
        NamedNodeMap attrs = node.getAttributes();
        id = intAttr(attrs, "Id");
        tcId = intAttr(attrs, "TcId");
        paraEnd = intAttr(attrs, "paraend") == 1;
        fullfilled = true;
    }

    private static int intAttr(NamedNodeMap attrs, String name) {
        Node n = attrs.getNamedItem(name);
        if (n == null) return -1;
        try {
            return Integer.parseInt(n.getNodeValue().trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    @Override
    public int getSize() {
        return 0;
    }
}
