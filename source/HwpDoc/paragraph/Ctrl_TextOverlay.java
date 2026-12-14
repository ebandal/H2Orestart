/*
 * 덧말(tdut)과 글자 겹침(tcps).
 * 기존: HWP는 알 수 없는 컨트롤로, HWPX는 건너뛰어 본문 글(본말 · 겹친 글자)이 사라졌다.
 * HWP 5.0 문서 형식(한글과컴퓨터 공개 문서) — 덧말: 본말 · 덧말 문자열, 위치, 크기 비율, 선택 사항, 스타일 번호, 정렬.
 * 글자 겹침: 겹칠 글자, 테두리 종류, 내부 글자 크기, 펼침, 글자 모양 수와 번호들.
 * This file is distributed under the same license as H2Orestart (GPL-3.0-or-later).
 */
package HwpDoc.paragraph;

import java.nio.charset.StandardCharsets;

import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

public class Ctrl_TextOverlay extends Ctrl {
    public static final String DUTMAL = "tudt";
    public static final String COMPOSE = "spct";

    private int size;
    public String mainText = "";   // 덧말: 본말, 글자 겹침: 겹칠 글자
    public String subText = "";    // 덧말: 덧말
    public int position;           // 덧말 위치: 0 위, 1 아래, 2 가운데
    public String circleType = ""; // 글자 겹침 테두리(HWPX 이름. HWP는 번호를 이름으로)
    public boolean overlap;        // 글자 겹침: 글자를 한 자리에 겹친다(HWPX composeType OVERLAP, HWP 펼침 1). 아니면 나란히(SPREAD)
    public int startIdx = -1;      // HWP: 문단 글에서의 위치(글자 모양 구간 적용)
    public int charShapeId = -1;   // HWP: 위치의 글자 모양

    /** HWP 문단 글의 확장 제어 문자 자리 */
    public Ctrl_TextOverlay(String ctrlId) {
        super(ctrlId);
    }

    /** HWP CTRL_HEADER(컨트롤 아이디 뒤) */
    public Ctrl_TextOverlay(String ctrlId, int size, byte[] buf, int off, int version) {
        super(ctrlId);
        this.size = size;
        int end = off + size;
        int[] pos = { off };
        mainText = readString(buf, pos, end);
        if (DUTMAL.equals(ctrlId)) {
            subText = readString(buf, pos, end);
            if (pos[0] + 4 <= end) {
                position = le32(buf, pos[0]);
            }
        } else if (pos[0] + 1 <= end) {
            int border = buf[pos[0]] & 0xFF;
            String[] names = { "CHAR", "SHAPE_CIRCLE", "SHAPE_REVERSAL_CIRCLE", "SHAPE_RECTANGLE",
                    "SHAPE_REVERSAL_RECTANGLE", "SHAPE_TRIANGLE", "SHAPE_REVERSAL_TIRANGLE", "SHAPE_LIGHT",
                    "SHAPE_RHOMBUS", "SHAPE_REVERSAL_RHOMBUS", "SHAPE_ROUNDED_RECTANGLE",
                    "SHAPE_EMPTY_CIRCULATE_TRIANGLE", "SHAPE_THIN_CIRCULATE_TRIANGLE", "SHAPE_THICK_CIRCULATE_TRIANGLE" };
            circleType = border < names.length ? names[border] : "";
            if (pos[0] + 3 <= end) {
                overlap = (buf[pos[0] + 2] & 0xFF) == 1;   // 테두리 · 내부 글자 크기(INT8) 뒤의 펼침
            }
        }
        this.fullfilled = true;
    }

    /** HWPX hp:dutmal · hp:compose */
    public Ctrl_TextOverlay(String ctrlId, Node node, int version) {
        super(ctrlId);
        if (DUTMAL.equals(ctrlId)) {
            Node posType = node.getAttributes().getNamedItem("posType");
            if (posType != null) {
                position = "BOTTOM".equals(posType.getNodeValue()) ? 1 : "CENTER".equals(posType.getNodeValue()) ? 2 : 0;
            }
            NodeList children = node.getChildNodes();
            for (int i = 0; i < children.getLength(); i++) {
                Node c = children.item(i);
                if ("hp:mainText".equals(c.getNodeName())) mainText = c.getTextContent();
                else if ("hp:subText".equals(c.getNodeName())) subText = c.getTextContent();
            }
        } else {
            Node t = node.getAttributes().getNamedItem("composeText");
            if (t != null) mainText = t.getNodeValue();
            Node ct = node.getAttributes().getNamedItem("circleType");
            if (ct != null) circleType = ct.getNodeValue();
            Node type = node.getAttributes().getNamedItem("composeType");
            overlap = type != null && "OVERLAP".equals(type.getNodeValue());
        }
        if (mainText == null) mainText = "";
        if (subText == null) subText = "";
        this.fullfilled = true;
    }

    private static int le32(byte[] b, int o) {
        return (b[o] & 0xFF) | (b[o + 1] & 0xFF) << 8 | (b[o + 2] & 0xFF) << 16 | (b[o + 3] & 0xFF) << 24;
    }

    private static String readString(byte[] buf, int[] pos, int end) {
        if (pos[0] + 2 > end) return "";
        int len = (buf[pos[0]] & 0xFF) | (buf[pos[0] + 1] & 0xFF) << 8;
        pos[0] += 2;
        int bytes = Math.min(len * 2, Math.max(0, end - pos[0]));
        String s = new String(buf, pos[0], bytes, StandardCharsets.UTF_16LE);
        pos[0] += bytes;
        return s;
    }

    /** 그릴 글: 글자 겹침의 원 테두리 숫자 · 글자 하나는 원문자로, 그 밖은 글자 그대로 */
    public String displayText() {
        if (COMPOSE.equals(ctrlId) && circleType.endsWith("CIRCLE") && !circleType.contains("CIRCULATE")) {
            String t = mainText.trim();
            boolean reversal = circleType.contains("REVERSAL");
            if (t.matches("[0-9]{1,2}")) {
                int n = Integer.parseInt(t);
                if (!reversal) {
                    if (n >= 1 && n <= 20) return String.valueOf((char) (0x2460 + n - 1));
                    if (n >= 21 && n <= 35) return String.valueOf((char) (0x3251 + n - 21));
                    if (n >= 36 && n <= 50) return String.valueOf((char) (0x32B1 + n - 36));
                } else {
                    if (n >= 1 && n <= 10) return String.valueOf((char) (0x2776 + n - 1));
                    if (n >= 11 && n <= 20) return String.valueOf((char) (0x24EB + n - 11));
                }
            } else if (t.length() == 1 && !reversal) {
                char ch = t.charAt(0);
                if (ch >= 'A' && ch <= 'Z') return String.valueOf((char) (0x24B6 + ch - 'A'));
                if (ch >= 'a' && ch <= 'z') return String.valueOf((char) (0x24D0 + ch - 'a'));
                String ga = "가나다라마바사아자차카타파하";
                int k = ga.indexOf(ch);
                if (k >= 0) return String.valueOf((char) (0x326E + k));
            }
        }
        return mainText;
    }

    @Override
    public int getSize() {
        return size;
    }
}
