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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.sun.star.awt.FontDescriptor;
import com.sun.star.awt.SimpleFontMetric;
import com.sun.star.awt.XDevice;
import com.sun.star.awt.XFont;
import com.sun.star.awt.XToolkit;
import com.sun.star.beans.PropertyValue;
import com.sun.star.beans.PropertyVetoException;
import com.sun.star.beans.UnknownPropertyException;
import com.sun.star.beans.XPropertySet;
import com.sun.star.container.NoSuchElementException;
import com.sun.star.container.XNameAccess;
import com.sun.star.container.XNameContainer;
import com.sun.star.graphic.XGraphic;
import com.sun.star.graphic.XGraphicProvider;
import com.sun.star.io.IOException;
import com.sun.star.lang.DisposedException;
import com.sun.star.lang.IllegalArgumentException;
import com.sun.star.lang.WrappedTargetException;
import com.sun.star.lib.uno.adapter.ByteArrayToXInputStreamAdapter;
import com.sun.star.style.BreakType;
import com.sun.star.style.GraphicLocation;
import com.sun.star.style.NumberingType;
import com.sun.star.style.PageStyleLayout;
import com.sun.star.style.ParagraphAdjust;
import com.sun.star.style.VerticalAlignment;
import com.sun.star.style.XStyle;
import com.sun.star.style.XStyleFamiliesSupplier;
import com.sun.star.text.ControlCharacter;
import com.sun.star.text.PageNumberType;
import com.sun.star.text.TextColumn;
import com.sun.star.text.XText;
import com.sun.star.text.XTextColumns;
import com.sun.star.text.XTextCursor;
import com.sun.star.text.XParagraphCursor;
import com.sun.star.text.XTextDocument;
import com.sun.star.text.XTextField;
import com.sun.star.text.XTextCopy;
import com.sun.star.beans.Property;
import com.sun.star.beans.PropertyAttribute;
import com.sun.star.drawing.FillStyle;
import com.sun.star.table.BorderLine2;
import com.sun.star.uno.AnyConverter;
import com.sun.star.container.XNamed;
import com.sun.star.drawing.XDrawPage;
import com.sun.star.drawing.XDrawPageSupplier;
import com.sun.star.uno.Exception;
import com.sun.star.uno.UnoRuntime;

import HwpDoc.Exception.HwpParseException;
import HwpDoc.HwpElement.HwpRecordTypes;
import HwpDoc.HwpElement.HwpRecord_BorderFill;
import HwpDoc.HwpElement.HwpRecord_CharShape;
import HwpDoc.HwpElement.HwpRecord_FaceName;
import HwpDoc.HwpElement.HwpRecord_ParaShape;
import HwpDoc.paragraph.Ctrl_AutoNumber;
import HwpDoc.paragraph.Ctrl_ColumnDef;
import HwpDoc.paragraph.Ctrl_HeadFoot;
import HwpDoc.paragraph.Ctrl_PageHide;
import HwpDoc.paragraph.Ctrl_PageNumPos;
import HwpDoc.paragraph.Ctrl_SectionDef;
import HwpDoc.paragraph.Ctrl;
import HwpDoc.paragraph.Ctrl_Common.TextWrap;
import HwpDoc.paragraph.Ctrl_GeneralShape;
import HwpDoc.paragraph.Ctrl_Common;
import HwpDoc.paragraph.Ctrl_Table;
import HwpDoc.paragraph.Ctrl_ShapePic;
import HwpDoc.paragraph.HwpParagraph;
import HwpDoc.section.Page;
import HwpDoc.section.PageBorderFill;

public class ConvPage {
    private static final Logger log = Logger.getLogger(ConvPage.class.getName());

    private static Map<Integer, String> pageStyleNameMap = new HashMap<Integer, String>();
    private static Map<Integer, Ctrl_SectionDef> pageMap = new HashMap<Integer, Ctrl_SectionDef>();
    private static List<Integer> headerDone = new ArrayList<>();    // Header 중복을 
    private static List<Integer> footerDone = new ArrayList<>();
    private static int customIndex = 0;
    private static int secdIndex = 0;
    private static final String PAGE_STYLE_PREFIX = "HWP ";

    public static int getSectionIndex() {
        return secdIndex;
    }

    public static void setSectionIndex(int index) {
        secdIndex = index;
    }

    public static Ctrl_SectionDef getCurrentPage() {
        return pageMap.get(secdIndex);
    }

    public static void reset(WriterContext wContext) {
        deleteAllCustomPageStyle(wContext);
        pageHideStyles.clear();
        pageNumText.clear();
        pendingPageHide = 0;
        headerDone.clear();
        footerDone.clear();
        secdIndex = 0;
        customIndex = 0;
    }

    private static void deleteAllCustomPageStyle(WriterContext wContext) {
        if (wContext.mMyDocument != null) {
            try {
                XStyleFamiliesSupplier xSupplier = (XStyleFamiliesSupplier) UnoRuntime
                        .queryInterface(XStyleFamiliesSupplier.class, wContext.mMyDocument);
                XNameAccess xFamilies = (XNameAccess) UnoRuntime.queryInterface(XNameAccess.class,
                        xSupplier.getStyleFamilies());
                XNameContainer xFamily = (XNameContainer) UnoRuntime.queryInterface(XNameContainer.class,
                        xFamilies.getByName("PageStyles"));

                for (String name : pageHideStyles.keySet()) {
                    if (xFamily.hasByName(name)) {
                        xFamily.removeByName(name);
                    }
                }
                for (Integer custIndex : pageStyleNameMap.keySet()) {
                    try {
                        if (xFamily.hasByName(pageStyleNameMap.get(custIndex))) {
                            xFamily.removeByName(pageStyleNameMap.get(custIndex));
                        }
                    } catch (DisposedException e) {
                        log.severe(e.getMessage());
                    }
                }
            } catch (NoSuchElementException | WrappedTargetException e) {
                log.severe(e.getMessage());
            }
        }
        pageStyleNameMap.clear();
        pageMap.clear();
    }

    // 시스템에 따라 같은 폰트가 한글명 또는 영문명으로만 등록되므로, 두 이름을 모두 확인한다.
    private static final String[][] FONT_NAME_ALIASES = {
        { "굴림", "Gulim" },
        { "굴림체", "GulimChe" },
        { "돋움", "Dotum" },
        { "돋움체", "DotumChe" },
        { "바탕", "Batang" },
        { "바탕체", "BatangChe" },
        { "궁서", "Gungsuh" },
        { "궁서체", "GungsuhChe" },
        { "새굴림", "New Gulim" },
        { "맑은 고딕", "Malgun Gothic" },
        { "나눔고딕", "NanumGothic" },
        { "나눔명조", "NanumMyeongjo" },
        { "나눔고딕코딩", "NanumGothicCoding" },
        { "나눔바른고딕", "NanumBarunGothic" },
        { "나눔바른펜", "NanumBarunpen" },
        { "함초롬바탕", "HCR Batang" },
        { "함초롬돋움", "HCR Dotum" },
    };

    /**
     * 설치된 폰트 이름을 찾는다. 주어진 이름이 없으면 같은 폰트의 다른 이름(한글명/영문명)을 확인한다.
     * @return 설치된 폰트 이름, 없으면 null
     */
    static String findInstalledFontName(String fontName) {
        if (fontName == null) {
            return null;
        }
        if (WriterContext.fontNameSet.contains(fontName)) {
            return fontName;
        }
        for (String[] aliases : FONT_NAME_ALIASES) {
            boolean matched = false;
            for (String alias : aliases) {
                if (alias.equalsIgnoreCase(fontName)) {
                    matched = true;
                }
            }
            if (matched) {
                for (String alias : aliases) {
                    if (WriterContext.fontNameSet.contains(alias)) {
                        return alias;
                    }
                }
            }
        }
        return null;
    }

    public static void adjustFontIfNotExists(WriterContext wContext) {
    	
        try {
            Object o = wContext.mMCF.createInstanceWithContext("com.sun.star.awt.Toolkit", wContext.mContext);
            XToolkit xToolkit = UnoRuntime.queryInterface(XToolkit.class, o);
            XDevice device = xToolkit.createScreenCompatibleDevice(0, 0);
            FontDescriptor[] fds = device.getFontDescriptors();

            // 장평 조정 대상 폰트가 시스템에서 지원하는 폰트인지 알기 위해 저장
            for (int i = 0; i < fds.length; i++) {
                WriterContext.fontNameSet.add(fds[i].Name);
            }

            // LibreOffice는 폰트마다 줄간격이 달라서 폰트별 줄간격 가중치를 미리 포함해 놓는다.
            // 폰트(크기100)의 Ascent와 Descent 합이 117 이하이면 가중치 0.87.  예) 굴림,돋움,궁서,바탕,새굴림,HY*,휴먼*
            // 폰트(크기100)의 Ascent와 Descent 합이 130 이하이면 가중치 0.857. 예) 휴먼편지체
            // 폰트(크기100)의 Ascent와 Descent 합이 133 이하이면 가중치 0.764. 예) 함초롬*,한컴*
            // 폰트(크기100)의 Ascent와 Descent 합이 133 이상이면 가중치 0.752. 예) 맑은 고딕
            List<HwpRecord_FaceName> fontnameList = WriterContext.getFontNames();
            for (HwpRecord_FaceName fontname: fontnameList) {
                FontDescriptor fd = new FontDescriptor();
                fd.Name = fontname.faceName==null? fontname.substFace: fontname.faceName;
                fd.Height = 100;
                XFont xFont = device.getFont(fd);
                SimpleFontMetric fontMetric = xFont.getFontMetric();
                log.fine("Font[" + fd.Name + "] ascent="+fontMetric.Ascent+", descent="+fontMetric.Descent+", leading="+fontMetric.Leading);

                double fontAscDes = fontMetric.Ascent+fontMetric.Descent;
                double fontLineSpaceAlpha = 0.870; // 기본 0.870
                if (fontAscDes >= 117 && fontAscDes < 130) {
                    fontLineSpaceAlpha = 0.857;
                } else if (fontAscDes >= 130 && fontAscDes < 133) {
                    fontLineSpaceAlpha = 0.764;
                } else if (fontAscDes >= 133) {
                    fontLineSpaceAlpha = 0.752;
                }
                WriterContext.setFontNameLineSpaceAlpha(fontname.faceName, fontLineSpaceAlpha);
            }
            
            for (int i = 0; i < wContext.getDocInfo().charShapeList.size(); i++) {
                HwpRecord_CharShape font = (HwpRecord_CharShape) wContext.getDocInfo().charShapeList.get(i);

                // 같은 폰트가 다른 이름(한글명/영문명)으로 설치되어 있으면 설치된 이름으로 바꾼다.
                for (int j = 0; j < font.fontName.length; j++) {
                    if (font.fontName[j]!=null && WriterContext.fontNameSet.contains(font.fontName[j])==false) {
                        String installedName = findInstalledFontName(font.fontName[j]);
                        if (installedName != null) {
                            log.fine("Font[" + font.fontName[j] + "] is installed as Font[" + installedName + "]");
                            font.fontName[j] = installedName;
                        }
                    }
                }

                if (font.fontName[0]!=null && WriterContext.fontNameSet.contains(font.fontName[0])==false) {
                    String replaceFontName = null;

                    // 한컴 전용폰트이므로, 대체폰트로 교체.
                    // 글자 폭을 측정한 폰트는 나눔고딕으로 대체하고 FontWidthCorrection 으로 폭을 맞춘다.
                    switch (FontWidthCorrection.hasHancomWidths(font.fontName[0]) ? "" : font.fontName[0]) {
                    case "한컴 윤고딕 720":
                        replaceFontName = "나눔스퀘어 Light";
                        break;
                    case "한컴 윤고딕 740":
                        replaceFontName = "나눔스퀘어";
                        break;
                    case "한컴 윤체 M":
                    case "한컴 윤고딕 230":
                    case "한컴 윤고딕 240":
                    case "한컴 윤고딕 760":
                        replaceFontName = "나눔스퀘어 Bold";
                        break;
                    case "한컴 윤체 B":
                    case "한컴 윤고딕 250":
                    case "HY견고딕":
                        replaceFontName = "나눔스퀘어 ExtraBold";
                        break;
                    case "가는안상수체":
                    case "중간안상수체":
                    case "굵은안상수체":
                    case "안상수2006가는":
                    case "안상수2006굵은":
                    case "안상수2006중간":
                        replaceFontName = "나눔바른펜";
                        break;
                    case "HY궁서":
                        replaceFontName = "궁서";
                        break;
                    case "HY그래픽":
                        replaceFontName = "나눔고딕코딩";
                        break;
                    case "휴먼옛체":
                        replaceFontName = "나눔명조 옛한글";
                        break;
                    case "HY견명조":
                        replaceFontName = "나눔명조 ExtraBold";
                        break;
                    default:
                        replaceFontName = null;
                    }
                    String installedReplaceName = findInstalledFontName(replaceFontName);
                    if (installedReplaceName == null) {
                        // 나눔고딕으로 대체. 글자 폭 차이는 FontWidthCorrection 이 글자 종류별 자간으로 보정한다.
                        installedReplaceName = findInstalledFontName(FontWidthCorrection.SUBST_FONT_NAME);
                        if (installedReplaceName != null) {
                            font.origFontName = font.fontName.clone();
                        }
                    }
                    for (int j = 0; j < font.fontName.length; j++) {
                        if (installedReplaceName != null) {
                            log.fine("Font[" + font.fontName[j] + "] does not exist. so replacing with basic Font["
                                    + installedReplaceName + "]");
                            font.fontName[j] = installedReplaceName;
                        }
                    }
                }
            }
        } catch (Exception e) {
            log.log(Level.SEVERE, e.toString(), e);
        }
    }

    // Hwp에 맞는 Page Style을 미리 등록해놓자.
    public static String makeCustomPageStyle(WriterContext wContext, Ctrl_SectionDef secd) throws HwpParseException {
        String styleName = null;
        try {
            XStyle xPageStyle = UnoRuntime.queryInterface(XStyle.class,
                    wContext.mMSF.createInstance("com.sun.star.style.PageStyle"));
            XStyleFamiliesSupplier xSupplier = (XStyleFamiliesSupplier) UnoRuntime
                    .queryInterface(XStyleFamiliesSupplier.class, wContext.mMyDocument);
            XNameAccess xFamilies = (XNameAccess) UnoRuntime.queryInterface(XNameAccess.class,
                    xSupplier.getStyleFamilies());
            XNameContainer xFamily = (XNameContainer) UnoRuntime.queryInterface(XNameContainer.class,
                    xFamilies.getByName("PageStyles"));
            styleName = PAGE_STYLE_PREFIX + customIndex;
            if (xFamily.hasByName(styleName) == false) {
                xFamily.insertByName(styleName, xPageStyle);
            }
            
            XPropertySet xStyleProps = (XPropertySet) UnoRuntime.queryInterface(XPropertySet.class, xPageStyle);
           
            // DEBUG
            XPropertySet propSet = UnoRuntime.queryInterface(XPropertySet.class, wContext.mTextCursor);
            propSet.setPropertyValue("PageDescName", styleName);
            // DEBUG
            
            // Size,Width,Height,Hidden,TextVerticalAdjust,
            // LeftMargin,RightMargin,TopMargin,BottomMargin,
            
            if (secd.page.landscape == false) {
                xStyleProps.setPropertyValue("Width", Integer.valueOf(Transform.translateHwp2Office(secd.page.width)));
                xStyleProps.setPropertyValue("Height",
                        Integer.valueOf(Transform.translateHwp2Office(secd.page.height)));
            } else {
                xStyleProps.setPropertyValue("Width", Integer.valueOf(Transform.translateHwp2Office(secd.page.height)));
                xStyleProps.setPropertyValue("Height", Integer.valueOf(Transform.translateHwp2Office(secd.page.width)));
            }
            xStyleProps.setPropertyValue("LeftMargin",
                    Integer.valueOf(Transform.translateHwp2Office(secd.page.marginLeft)));
            xStyleProps.setPropertyValue("RightMargin",
                    Integer.valueOf(Transform.translateHwp2Office(secd.page.marginRight)));

            // LeftBorder,RightBorder,TopBorder,BottomBorder,BorderDistance,LeftBorderDistance,RightBorderDistance,TopBorderDistance,BottomBorderDistance,
            // TextColumns,
            // UserDefinedAttributes,
            // StandardPageMode,
            // FirstIsShared,
            // IsLandscape,NumberingType,PageStyleLayout,PrinterPaperTray,
            // RegisterParagraphStyle,
            // FollowStyle,IsPhysical,DisplayName,
            // WritingMode,
            // ShadowFormat,ShadowTransparence,
            // RubyBelow,GridRubyHeight,
            // GridMode,GridLines,GridPrint,GridDisplay,GridBaseWidth,GridSnapToChars,GridBaseHeight,GridColor,
            // FillColor,FillStyle,FillColor2,FillBackground,
            // FillBitmapMode,FillBitmapName,FillBitmap,FillBitmapURL,FillBitmapSizeX,FillBitmapLogicalSize,FillBitmapOffsetX,FillBitmapOffsetY,FillBitmapPositionOffsetX,
            // FillBitmapPositionOffsetY,FillBitmapRectanglePoint,FillBitmapSizeY,FillBitmapTile,FillBitmapStretch,
            // FillGradientStepCount,FillGradient,FillGradientName,FillHatch,FillHatchName,
            // FillTransparence,FillTransparenceGradient,FillTransparenceGradientName,

            // FootnoteHeight,FootnoteLineAdjust,FootnoteLineColor,FootnoteLineTextDistance,FootnoteLineWeight,FootnoteLineStyle,FootnoteLineRelativeWidth,FootnoteLineDistance,

            // HeaderIsOn,HeaderText,HeaderTextFirst,HeaderTextLeft,HeaderTextRight,HeaderIsShared,HeaderIsDynamicHeight,HeaderHeight,
            // HeaderDynamicSpacing,HeaderBodyDistance,
            // HeaderLeftMargin,HeaderRightMargin,
            // HeaderLeftBorder,HeaderRightBorder,HeaderTopBorder,HeaderBottomBorder,HeaderBorderDistance,
            // HeaderLeftBorderDistance,HeaderRightBorderDistance,HeaderTopBorderDistance,HeaderBottomBorderDistance,
            // HeaderFillBackground,HeaderFillColor,HeaderFillColor2,HeaderFillHatchName,HeaderFillStyle,
            // HeaderFillBitmap,HeaderFillBitmapName,HeaderFillBitmapSizeY,HeaderFillBitmapPositionOffsetY,HeaderFillBitmapLogicalSize,HeaderFillBitmapStretch,HeaderFillBitmapPositionOffsetX,
            // HeaderFillTransparence,HeaderFillTransparenceGradient,HeaderFillTransparenceGradientName,
            // HeaderFillGradientStepCount,HeaderFillGradient,HeaderFillGradientName,
            // HeaderBackColor,HeaderBackGraphicURL,HeaderBackGraphic,HeaderBackGraphicFilter,HeaderBackTransparent,HeaderBackGraphicLocation,
            // HeaderShadowFormat,
            // HeaderFillBitmapTile,HeaderFillBitmapMode,HeaderFillBitmapOffsetX,HeaderFillBitmapOffsetY,HeaderFillBitmapRectanglePoint,HeaderFillBitmapSizeX,
            // HeaderFillHatch,

            if (secd.hideHeader == false) {
                if (secd.page.marginHeader >= 0) {
                    xStyleProps.setPropertyValue("TopMargin",
                            Integer.valueOf(Transform.translateHwp2Office(secd.page.marginTop)));
                    xStyleProps.setPropertyValue("HeaderIsOn", true); // 한컴(marginHeader) =
                                                                      // LO(HeaderHeight+HeaderBodyDistance)
                    xStyleProps.setPropertyValue("HeaderHeight",
                            Integer.valueOf(Transform.translateHwp2Office(secd.page.marginHeader)));
                    xStyleProps.setPropertyValue("HeaderBodyDistance", 0);
                } else {
                    xStyleProps.setPropertyValue("TopMargin", Integer
                            .valueOf(Transform.translateHwp2Office(secd.page.marginTop + secd.page.marginHeader)));
                }
            } else {
                xStyleProps.setPropertyValue("TopMargin",
                        Integer.valueOf(Transform.translateHwp2Office(secd.page.marginTop)));
                xStyleProps.setPropertyValue("HeaderIsOn", false);
            }

            // FooterIsOn,FooterText,FooterTextFirst,FooterTextLeft,FooterTextRight,FooterIsShared,FooterIsDynamicHeight,FooterHeight,
            // FooterDynamicSpacing,FooterBodyDistance,
            // FooterLeftMargin,FooterRightMargin,
            // FooterLeftBorder,FooterRightBorder,FooterTopBorder,FooterBottomBorder,FooterBorderDistance,
            // FooterLeftBorderDistance,FooterRightBorderDistance,FooterTopBorderDistance,FooterBottomBorderDistance,

            // FooterFillBackground,FooterBackGraphic,FooterBackGraphicLocation,FooterBackColor,FooterBackGraphicURL,FooterBackTransparent,FooterBackGraphicFilter,
            // FooterFillHatch,FooterFillHatchName,FooterFillStyle,
            // FooterFillColor,FooterFillColor2,
            // FooterFillBitmap,FooterFillBitmapName,FooterFillBitmapSizeY,FooterFillBitmapOffsetY,FooterFillBitmapPositionOffsetY,FooterFillBitmapSizeX,FooterFillBitmapStretch,
            // FooterFillBitmapTile,FooterFillBitmapPositionOffsetX,FooterFillBitmapMode,FooterShadowFormat,FooterFillBitmapOffsetX,FooterFillBitmapLogicalSize,FooterFillBitmapRectanglePoint,
            // FooterFillTransparence,FooterFillTransparenceGradient,FooterFillTransparenceGradientName,
            // FooterFillGradient,FooterFillGradientName,FooterFillGradientStepCount,
            if (secd.hideFooter == false) {
                if (secd.page.marginFooter >= 0) {
                    xStyleProps.setPropertyValue("BottomMargin",
                            Integer.valueOf(Transform.translateHwp2Office(secd.page.marginBottom)));
                    xStyleProps.setPropertyValue("FooterIsOn", true); // 한컴(marginHeader) =
                                                                      // LO(HeaderHeight+HeaderBodyDistance)
                    xStyleProps.setPropertyValue("FooterHeight",
                            Integer.valueOf(Transform.translateHwp2Office(secd.page.marginFooter)));
                    xStyleProps.setPropertyValue("FooterBodyDistance", 0);
                } else {
                    xStyleProps.setPropertyValue("BottomMargin", Integer
                            .valueOf(Transform.translateHwp2Office(secd.page.marginBottom + secd.page.marginFooter)));
                }
            } else {
                xStyleProps.setPropertyValue("BottomMargin",
                        Integer.valueOf(Transform.translateHwp2Office(secd.page.marginBottom)));
                xStyleProps.setPropertyValue("FooterIsOn", false);
            }

            // 쪽 테두리/배경. 바탕쪽 개체는 문서를 다 넣은 뒤 머리말에 넣는다 (insertMasterPages)
            setPageBorderFill(wContext, xStyleProps, secd);

        } catch (Exception e) {
            log.log(Level.SEVERE, e.toString(), e);
        }

        pageStyleNameMap.put(customIndex, styleName);
        pageMap.put(customIndex, secd);
        customIndex++;
        return styleName;
    }

    /**
     * 바탕쪽 개체(글자처럼 취급하지 않는 그림/도형/표)를 머리말(없으면 꼬리말)에 쪽 기준 위치로 넣어 매 쪽 글 뒤에 나오게 한다.
     * 표는 쪽 기준 위치의 틀에 넣는다 (ConvTable.makeOuterFrame).
     * LibreOffice 에는 바탕쪽이 없어 머리말에 고정한 개체로 흉내낸다. 머리말/꼬리말이 모두 없으면 첫 그림을 쪽 배경 그림으로 둔다.
     * 머리말 내용을 다 넣은 뒤에 불러야 한다 (머리말을 넣을 때 기존 내용을 지운다)
     */
    /** 바탕쪽에서 온 개체 이름 앞부분 (HWPX 저장에서 바탕쪽으로 되돌린다) */
    public static final String MASTER_PAGE_PREFIX = "h2o-masterpage-";

    private static int masterShapeSeq;

    public static void insertMasterPages(WriterContext wContext) {
        masterShapeSeq = 0;
        java.util.TreeMap<Integer, String> hideAnchors = new java.util.TreeMap<Integer, String>();
        List<HwpParagraph> inherited = null;
        for (Map.Entry<Integer, Ctrl_SectionDef> entry : new java.util.TreeMap<Integer, Ctrl_SectionDef>(pageMap).entrySet()) {
            Ctrl_SectionDef secd = entry.getValue();
            if (secd == null) continue;
            // 바탕쪽이 없는 구역은 앞 구역의 바탕쪽을 쓴다 (한글과 같다)
            List<HwpParagraph> masterParas = secd.paras != null ? secd.paras : inherited;
            inherited = masterParas;
            String baseName = pageStyleNameMap.get(entry.getKey());
            // 감추기 쪽 스타일은 바탕쪽 개체를 넣기 전에 만든다 (넣은 개체 이름이 겹치지 않게 따로 넣는다)
            List<PageHideStyle> hides = new ArrayList<PageHideStyle>();
            for (PageHideStyle h : pageHideStyles.values()) {
                // 감출 것이 없으면 쪽 스타일을 만들지 않는다 (쪽 스타일이 바뀌면 그 쪽의 배치가 조금 달라진다)
                if (h.base.equals(baseName) && pageHideHasEffect(wContext, h, secd, masterParas)
                        && fillPageHideStyle(wContext, h)) {
                    hides.add(h);
                    for (Integer index : h.anchors) {
                        hideAnchors.put(index, h.name);
                    }
                }
            }
            insertMasterPage(wContext, baseName, secd, masterParas, false);
            for (PageHideStyle h : hides) {
                insertMasterPage(wContext, h.name, secd, masterParas, (h.hide & Ctrl_PageHide.MASTER_PAGE) != 0);
            }
        }
        applyPageHideAnchors(wContext, hideAnchors);
    }

    private static void insertMasterPage(WriterContext wContext, String styleName, Ctrl_SectionDef secd,
                                         List<HwpParagraph> masterParas, boolean hideMaster) {
        {
            XPropertySet ps;
            try {
                ps = UnoRuntime.queryInterface(XPropertySet.class, pageStyles(wContext).getByName(styleName));
            } catch (Exception e) {
                log.log(Level.SEVERE, e.toString(), e);
                return;
            }
            List<Ctrl_Common> shapes = new ArrayList<Ctrl_Common>();
            if (masterParas != null && !secd.hideMasterPage && !hideMaster) {
              for (HwpParagraph para : masterParas) {
                if (para.p == null) continue;
                for (Ctrl c : para.p) {
                    if ((c instanceof Ctrl_GeneralShape || c instanceof Ctrl_Table) && !((Ctrl_Common) c).treatAsChar) {
                        shapes.add((Ctrl_Common) c);
                    }
                }
              }
            }
            try {
                // 머리말/꼬리말 감추기: 한글은 머리말/꼬리말 자리를 그대로 두고 내용만 감춘다. 가져오기는 머리말을 끄고 위 여백만
                // 두었으므로 본문이 머리말 높이만큼 올라갔다. 머리말이 끝까지 꺼져 있으면 그 자리를 되살린다 (바탕쪽 개체가
                // 있으면 빈 머리말을 켜서 거기에 넣는다)
                if (secd.hideHeader && secd.page.marginHeader > 0 && !AnyConverter.toBoolean(ps.getPropertyValue("HeaderIsOn"))) {
                    if (shapes.isEmpty()) {
                        ps.setPropertyValue("TopMargin", Transform.translateHwp2Office(secd.page.marginTop + secd.page.marginHeader));
                    } else {
                        ps.setPropertyValue("HeaderIsOn", true);
                        ps.setPropertyValue("HeaderHeight", Transform.translateHwp2Office(secd.page.marginHeader));
                        ps.setPropertyValue("HeaderBodyDistance", 0);
                        ps.setPropertyValue("HeaderIsDynamicHeight", false);
                    }
                }
                if (secd.hideFooter && secd.page.marginFooter > 0 && !AnyConverter.toBoolean(ps.getPropertyValue("FooterIsOn"))) {
                    ps.setPropertyValue("BottomMargin", Transform.translateHwp2Office(secd.page.marginBottom + secd.page.marginFooter));
                }
            } catch (Exception e) {
                log.log(Level.SEVERE, e.toString(), e);
            }
            if (shapes.isEmpty()) return;
            try {
                String which = null;
                if (AnyConverter.toBoolean(ps.getPropertyValue("HeaderIsOn"))) {
                    which = "Header";
                } else if (AnyConverter.toBoolean(ps.getPropertyValue("FooterIsOn"))) {
                    which = "Footer";
                }
                if (which == null) {
                    for (Ctrl_Common shape : shapes) {
                        if (shape instanceof Ctrl_ShapePic) {
                            setBackGraphic(wContext, ps, (Ctrl_ShapePic) shape);
                            break;
                        }
                    }
                    return;
                }
                List<String> texts = new ArrayList<String>();
                texts.add(which + "Text");
                if (!AnyConverter.toBoolean(ps.getPropertyValue(which + "IsShared"))) {
                    texts.add(which + "TextLeft");
                }
                try {
                    if (!AnyConverter.toBoolean(ps.getPropertyValue("FirstIsShared"))) {
                        texts.add(which + "TextFirst");
                    }
                } catch (UnknownPropertyException e) {
                    // 이전 버전 LibreOffice
                }
                XDrawPage drawPage = UnoRuntime.queryInterface(XDrawPageSupplier.class, wContext.mMyDocument).getDrawPage();
                for (String name : texts) {
                    int before = drawPage.getCount();
                    XText xText = UnoRuntime.queryInterface(XText.class, ps.getPropertyValue(name));
                    if (xText == null) continue;
                    WriterContext context2 = new WriterContext();
                    context2.mContext = wContext.mContext;
                    context2.mDesktop = wContext.mDesktop;
                    context2.mMCF = wContext.mMCF;
                    context2.mMSF = wContext.mMSF;
                    context2.mMyDocument = wContext.mMyDocument;
                    context2.userHomeDir = wContext.userHomeDir;
                    context2.mText = xText;
                    context2.mTextCursor = xText.createTextCursor();
                    context2.mTextCursor.gotoEnd(false);
                    for (Ctrl_Common shape : shapes) {
                        // 바탕쪽은 본문 뒤에 그린다
                        TextWrap wrap = shape.textWrap;
                        shape.textWrap = TextWrap.BEHIND_TEXT;
                        try {
                            if (shape instanceof Ctrl_Table) {
                                HwpCallback cb = new HwpCallback();
                                cb.changeTableFrame(HwpCallback.TableFrame.MAKE);
                                ConvTable.insertTable(context2, (Ctrl_Table) shape, (short) -1, cb, 3);
                            } else {
                                ConvGraphics.insertShape(context2, (Ctrl_GeneralShape) shape, 2);
                            }
                        } finally {
                            shape.textWrap = wrap;
                        }
                    }
                    // 저장할 때 바탕쪽으로 되돌리도록 이름에 표시한다
                    // (이름은 문서 안에서 겹치면 안 된다: 같은 바탕쪽을 여러 머리말/구역에 넣는다)
                    for (int i = before; i < drawPage.getCount(); i++) {
                        XNamed named = UnoRuntime.queryInterface(XNamed.class, drawPage.getByIndex(i));
                        if (named != null) {
                            try {
                                named.setName(MASTER_PAGE_PREFIX + (++masterShapeSeq));
                            } catch (RuntimeException e) {
                                log.log(Level.WARNING, e.toString(), e);
                            }
                        }
                    }
                }
            } catch (Exception | HwpParseException e) {
                log.log(Level.SEVERE, e.toString(), e);
            }
        }
    }

    /**
     * 쪽 테두리/배경 (양쪽에 적용하는 것만). 배경은 쪽 스타일 배경 그림/색으로, 테두리는 쪽 스타일 테두리로 둔다.
     * LibreOffice 는 테두리를 여백 경계에 그리고 본문을 테두리 간격만큼 안으로 들이므로, 한글 테두리 위치를 여백으로,
     * 원래 여백과의 차이를 테두리 간격으로 해서 본문 위치는 그대로 둔다.
     * 테두리 위치 기준은 이름과 반대로 그려진다 (한글 2018 로 확인): HWPX textBorder="PAPER"(HWP 속성 bit0=1) 는 본문
     * 경계에서 바깥으로 간격만큼, "CONTENT"(bit0=0) 는 종이 끝에서 안으로 간격만큼. LibreOffice 머리말/꼬리말은 테두리
     * 안에 있으므로 본문 기준 위/아래 테두리는 머리말/꼬리말 바깥에 둔다
     */
    private static void setPageBorderFill(WriterContext wContext, XPropertySet ps, Ctrl_SectionDef secd) {
        if (secd.borderFills == null) return;
        PageBorderFill pbf = null;
        for (PageBorderFill b : secd.borderFills) {
            if ("BOTH".equals(b.type)) {
                pbf = b;
                break;
            }
        }
        if (pbf == null) return;
        HwpRecord_BorderFill bf = wContext.getBorderFill(pbf.borderFill);
        if (bf == null) return;
        try {
            // 배경: 그림 > 색 (흰색/없음은 두지 않는다)
            boolean filled = false;
            HwpRecord_BorderFill.Fill fill = bf.fill;
            if (fill != null && fill.isImageFill() && fill.binItemID != null) {
                ConvTable.setBackGraphic(wContext, ps, fill.binItemID, fill.mode);
                filled = true;
            } else if (fill != null && fill.isColorFill() && fill.faceColor != 0xFFFFFFFF
                    && (fill.faceColor & 0xFFFFFF) != 0xFFFFFF) {
                ps.setPropertyValue("BackColor", fill.faceColor & 0xFFFFFF);
                ps.setPropertyValue("BackTransparent", false);
                filled = true;
            }
            if (filled && ps.getPropertySetInfo().hasPropertyByName("BackgroundFullSize")) {
                ps.setPropertyValue("BackgroundFullSize", pbf.fillArea == 0);   // 종이 전체 / 쪽(여백 안)
            }

            // 테두리
            HwpRecord_BorderFill.Border[] borders = { bf.left, bf.right, bf.top, bf.bottom };
            boolean any = false;
            for (HwpRecord_BorderFill.Border b : borders) {
                if (b != null && b.style != HwpRecordTypes.LineStyle2.NONE) any = true;
            }
            if (!any) return;
            String[] sides = { "Left", "Right", "Top", "Bottom" };
            int[] offsets = { pbf.offsetLeft & 0xFFFF, pbf.offsetRight & 0xFFFF, pbf.offsetTop & 0xFFFF, pbf.offsetBottom & 0xFFFF };
            for (int i = 0; i < 4; i++) {
                BorderLine2 line = Transform.toBorderLine2(borders[i]);
                int margin = AnyConverter.toInt(ps.getPropertyValue(sides[i] + "Margin"));
                int offset = Transform.translateHwp2Office(offsets[i]);
                ps.setPropertyValue(sides[i] + "Border", line);
                int lineWidth = line.OuterLineWidth + line.InnerLineWidth + line.LineDistance;
                Object set = ps.getPropertyValue(sides[i] + "Border");     // LibreOffice 가 조정한 굵기 (저장과 같게)
                if (set instanceof BorderLine2) {
                    BorderLine2 b = (BorderLine2) set;
                    lineWidth = b.OuterLineWidth + b.InnerLineWidth + b.LineDistance;
                }
                int pos;                    // 종이 끝에서 테두리까지
                if (pbf.textBorder) {       // 본문 기준 (위 설명)
                    int body = margin;
                    // 머리말/꼬리말 포함이면 머리말/꼬리말 바깥 경계가 기준
                    if (i == 2 && !pbf.headerInside && AnyConverter.toBoolean(ps.getPropertyValue("HeaderIsOn"))) {
                        body += AnyConverter.toInt(ps.getPropertyValue("HeaderHeight")) + AnyConverter.toInt(ps.getPropertyValue("HeaderBodyDistance"));
                    } else if (i == 3 && !pbf.footerInside && AnyConverter.toBoolean(ps.getPropertyValue("FooterIsOn"))) {
                        body += AnyConverter.toInt(ps.getPropertyValue("FooterHeight")) + AnyConverter.toInt(ps.getPropertyValue("FooterBodyDistance"));
                    }
                    pos = body - offset;
                } else {                    // 종이 기준
                    pos = offset;
                }
                // 선 굵기만큼 여백을 남겨 본문이 줄지 않게 한다 (테두리가 여백 경계에 올 때)
                int newMargin = Math.max(0, Math.min(pos, margin - lineWidth));
                int distance = Math.max(0, margin - newMargin - lineWidth);
                ps.setPropertyValue(sides[i] + "Margin", newMargin);
                ps.setPropertyValue(sides[i] + "BorderDistance", distance);
            }
        } catch (Exception | HwpParseException e) {
            log.log(Level.WARNING, e.toString(), e);
        }
    }

    private static void setBackGraphic(WriterContext wContext, XPropertySet xStyleProps, Ctrl_ShapePic pic) throws Exception, HwpParseException {
        // image ByteArray로 그림 그리기
        Object graphicProviderObject = wContext.mMCF.createInstanceWithContext("com.sun.star.graphic.GraphicProvider", wContext.mContext);
        XGraphicProvider xGraphicProvider = UnoRuntime.queryInterface(XGraphicProvider.class, graphicProviderObject);

        byte[] imageAsByteArray = null;
        String imageType = "";

        imageAsByteArray = wContext.getBinBytes(pic.binDataID);
        imageType = wContext.getBinFormat(pic.binDataID);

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
            // pic.xGrpOffset, pic.yGrpOffset, pic.curWidth, pic.curHeight 로 계산하여, 
            // header, footer, full, Area, tile 여부를 결정
            xStyleProps.setPropertyValue("BackGraphic", graphic);
            xStyleProps.setPropertyValue("BackTransparent", false);
            xStyleProps.setPropertyValue("BackGraphicLocation", GraphicLocation.MIDDLE_MIDDLE);
            xStyleProps.setPropertyValue("BackgroundFullSize", false);
            // 머리말에는 바탕쪽 그래픽 표시 안함
            xStyleProps.setPropertyValue("HeaderBackGraphic", graphic);
            xStyleProps.setPropertyValue("HeaderBackTransparent", false);
            xStyleProps.setPropertyValue("HeaderBackGraphicLocation", GraphicLocation.NONE);
            // 꼬리말에는 바탕쪽 그래픽 표시 안함
            xStyleProps.setPropertyValue("FooterBackGraphic", graphic);
            xStyleProps.setPropertyValue("FooterBackTransparent", false);
            xStyleProps.setPropertyValue("FooterBackGraphicLocation", GraphicLocation.NONE);

        }
	}

	public static String makeCustomPageStyle(Ctrl_SectionDef secd) {
        String styleName = PAGE_STYLE_PREFIX + customIndex;
        pageStyleNameMap.put(customIndex, styleName);
        pageMap.put(customIndex, secd);
        customIndex++;
        return styleName;
    }

    public static void setColumn(WriterContext wContext, Ctrl_ColumnDef cold) {
        try {
            XPropertySet xCursorProps = (XPropertySet) UnoRuntime.queryInterface(XPropertySet.class,
                    wContext.mTextCursor);
            String currentPageStyleName = xCursorProps.getPropertyValue("PageStyleName").toString();
            if (currentPageStyleName.equals("")) {
                currentPageStyleName = "HWP " + ConvPage.getSectionIndex();
            }
            XStyleFamiliesSupplier xSupplier = (XStyleFamiliesSupplier) UnoRuntime
                    .queryInterface(XStyleFamiliesSupplier.class, wContext.mMyDocument);
            XNameAccess xFamilies = (XNameAccess) UnoRuntime.queryInterface(XNameAccess.class,
                    xSupplier.getStyleFamilies());
            XNameContainer xFamily = (XNameContainer) UnoRuntime.queryInterface(XNameContainer.class,
                    xFamilies.getByName("PageStyles"));
            String[] elementNames = xFamily.getElementNames();
            XStyle xCurrentPageStyle = UnoRuntime.queryInterface(XStyle.class, xFamily.getByName(currentPageStyleName));
            XPropertySet xCurrentPageStyleProps = (XPropertySet) UnoRuntime.queryInterface(XPropertySet.class,
                    xCurrentPageStyle);
            XTextColumns xColumns = UnoRuntime.queryInterface(XTextColumns.class,
                    wContext.mMSF.createInstance("com.sun.star.text.TextColumns"));

            xColumns.setColumnCount(cold.colCount);
            if (cold.colSzWidths != null && cold.colSzWidths.length > 0) {
                TextColumn[] aSequence = xColumns.getColumns();
                for (int i = 0; i < cold.colSzWidths.length; i++) {
                    if (i == 0) {
                        aSequence[i].LeftMargin = 0;
                        aSequence[i].Width = (cold.colSzWidths[i] - cold.colSzGaps[i]) / 2; // 대략계산
                        aSequence[i].RightMargin = cold.colSzGaps[i] / 4; // 대략계산
                    } else if (i == cold.colSzWidths.length - 1) {
                        aSequence[i].LeftMargin = cold.colSzGaps[i - 1] / 4; // 대략계산
                        aSequence[i].Width = (cold.colSzWidths[i] - cold.colSzGaps[i - 1]) / 2; // 대략계산
                        aSequence[i].RightMargin = 0;
                    } else {
                        aSequence[i].LeftMargin = cold.colSzGaps[i - 1] / 4; // 대략계산
                        aSequence[i].Width = (cold.colSzWidths[i] - cold.colSzGaps[i]) / 2; // 대략계산
                        aSequence[i].RightMargin = cold.colSzGaps[i] / 4; // 대략계산
                    }
                }
                xColumns.setColumns(aSequence);
            }
            XPropertySet xTextColumnProps = (XPropertySet) UnoRuntime.queryInterface(XPropertySet.class, xColumns);
            boolean isAutomatic = (boolean) xTextColumnProps.getPropertyValue("IsAutomatic");
            if (isAutomatic) {
                xTextColumnProps.setPropertyValue("AutomaticDistance", Transform.translateHwp2Office(cold.sameGap)); // IsAutomatic
                                                                                                                     // ==
                                                                                                                     // true
                                                                                                                     // 일때만
                                                                                                                     // valid
            }
            xTextColumnProps.setPropertyValue("SeparatorLineColor", cold.colLineColor); // aRGB
            xTextColumnProps.setPropertyValue("SeparatorLineIsOn", true);
            xTextColumnProps.setPropertyValue("SeparatorLineRelativeHeight", 100);

            // cold.separatorType
            // xTextColumnProps.setPropertyValue("SeparatorLineStyle", 0);
            xTextColumnProps.setPropertyValue("SeparatorLineVerticalAlignment", VerticalAlignment.TOP);
            xTextColumnProps.setPropertyValue("SeparatorLineWidth", Transform.toLineWidth(cold.colLineWidth) / 2);
            xCurrentPageStyleProps.setPropertyValue("TextColumns", xColumns);

        } catch (Exception e) {
            log.log(Level.SEVERE, e.toString(), e);
        }
    }

    public static void setHeaderFooter(WriterContext wContext, Ctrl_HeadFoot hf) throws HwpParseException {
        String styleName = null;

        try {
            XStyleFamiliesSupplier xSupplier = (XStyleFamiliesSupplier) UnoRuntime
                    .queryInterface(XStyleFamiliesSupplier.class, wContext.mMyDocument);
            XNameAccess xFamilies = (XNameAccess) UnoRuntime.queryInterface(XNameAccess.class,
                    xSupplier.getStyleFamilies());
            XNameContainer xFamily = (XNameContainer) UnoRuntime.queryInterface(XNameContainer.class,
                    xFamilies.getByName("PageStyles"));

            styleName = PAGE_STYLE_PREFIX + ConvPage.getSectionIndex();
            XPropertySet xStyleProps = (XPropertySet) UnoRuntime.queryInterface(XPropertySet.class,
                    xFamily.getByName(styleName));

            HwpDoc.section.Page page = getCurrentPage().page;
            if ((hf.isHeader ? "Header" : "Footer").equals(pageNumText.get(secdIndex))) {
                pageNumText.remove(secdIndex);     // 쪽 번호 위치를 머리말/꼬리말 내용으로 바꾼다
            }
            WriterContext context2 = new WriterContext();
            context2.mContext = wContext.mContext;
            context2.mDesktop = wContext.mDesktop;
            context2.mMCF = wContext.mMCF;
            context2.mMSF = wContext.mMSF;
            context2.mMyDocument = wContext.mMyDocument;
            context2.userHomeDir = wContext.userHomeDir;

            switch (hf.whichPage) {
            case ODD:
                xStyleProps.setPropertyValue("PageStyleLayout", PageStyleLayout.MIRRORED); // 짝수쪽, 홀수쪽 번갈아 header가 나오도록
                                                                                           // 하려면 MIRROED
                xStyleProps.setPropertyValue("FirstIsShared", true); // 첫번째 페이지에도 header가 나오도록 하려면 FirstIsShaed=true
                xStyleProps.setPropertyValue((hf.isHeader == true ? "HeaderIsOn" : "FooterIsOn"), true);
                xStyleProps.setPropertyValue((hf.isHeader == true ? "HeaderIsShared" : "FooterIsShared"), false);
                xStyleProps.setPropertyValue((hf.isHeader == true ? "HeaderHeight" : "FooterHeight"), Integer.valueOf(
                        Transform.translateHwp2Office(hf.isHeader == true ? page.marginHeader : page.marginFooter)));
                xStyleProps.setPropertyValue("HeaderIsDynamicHeight", false);
                // xStyleProps.setPropertyValue("FooterBodyDistance", 0);
                XText headerTextRight = UnoRuntime.queryInterface(XText.class,
                        xStyleProps.getPropertyValue((hf.isHeader == true ? "HeaderTextRight" : "FooterTextRight")));
                XTextCursor headerCursorRight = headerTextRight.createTextCursor();
                headerCursorRight.gotoEnd(false);
                headerCursorRight.gotoStart(true);
                headerCursorRight.setString("");
                headerCursorRight.gotoEnd(false);

                context2.mText = headerTextRight;
                context2.mTextCursor = headerCursorRight;

                HwpCallback callbackOdd = new HwpCallback() {
                    @Override
                    public void onAutoNumber(Ctrl_AutoNumber autoNumber, int paraStyleID, int paraShapeID) {
                        String paraStyleName = ConvPara.getStyleName(paraStyleID);
                        HwpRecord_ParaShape paraShape = wContext.getParaShape((short) paraShapeID);
                        try {
                            XPropertySet paraProps = UnoRuntime.queryInterface(XPropertySet.class, headerCursorRight);
                            paraProps.setPropertyValue("ParaStyleName", paraStyleName);
                            ConvPara.setParagraphProperties(paraProps, paraShape, wContext.getDocInfo().compatibleDoc, ConvPara.PARA_SPACING);
                            // ConvPara.setCharacterProperties(paraProps, charShape);
                            XTextField numField;
                            XPropertySet numFieldProp;
                            switch (autoNumber.numType) {
                            case PAGE:
                            default:
                                numField = UnoRuntime.queryInterface(XTextField.class, wContext.mMSF.createInstance("com.sun.star.text.textfield.PageNumber"));
                                numFieldProp = UnoRuntime.queryInterface(XPropertySet.class, numField);
                                numFieldProp.setPropertyValue("NumberingType", NumberingType.ARABIC);
                                numFieldProp.setPropertyValue("SubType", PageNumberType.CURRENT);
                                break;
                            case TOTAL_PAGE:
                                numField = UnoRuntime.queryInterface(XTextField.class, wContext.mMSF.createInstance("com.sun.star.text.textfield.PageCount"));
                                numFieldProp = UnoRuntime.queryInterface(XPropertySet.class, numField);
                                numFieldProp.setPropertyValue("NumberingType", NumberingType.ARABIC);
                                break;
                            }
                            headerTextRight.insertTextContent(headerCursorRight, numField, false);
                            headerCursorRight.gotoEnd(false);
                        } catch (Exception e) {
                            log.log(Level.SEVERE, e.toString(), e);
                        }
                    };

                    @Override
                    public boolean onTab(String info) {
                        return false;
                    };

                    @Override
                    public boolean onText(String content, int charShapeId, int charPos, boolean append) {
                        return false;
                    }

                    @Override
                    public boolean onParaBreak() {
                        return false;
                    }
                };
                for (HwpParagraph para : hf.paras) {
                    HwpRecurs.printParaRecurs(context2, wContext, para, callbackOdd, 2);
                }
                // REMOVE last PARA_BREAK
                HwpRecurs.removeLastParaBreak(context2.mTextCursor);
                break;
            case EVEN:
                xStyleProps.setPropertyValue("PageStyleLayout", PageStyleLayout.MIRRORED); // 짝수쪽, 홀수쪽 번갈아 header가 나오도록
                                                                                           // 하려면 MIRROED
                xStyleProps.setPropertyValue("FirstIsShared", true); // 첫번째 페이지에도 header가 나오도록 하려면 FirstIsShaed=true
                xStyleProps.setPropertyValue((hf.isHeader == true ? "HeaderIsOn" : "FooterIsOn"), true);
                xStyleProps.setPropertyValue((hf.isHeader == true ? "HeaderIsShared" : "FooterIsShared"), false);
                xStyleProps.setPropertyValue((hf.isHeader == true ? "HeaderHeight" : "FooterHeight"), Integer.valueOf(
                        Transform.translateHwp2Office(hf.isHeader == true ? page.marginHeader : page.marginFooter)));
                xStyleProps.setPropertyValue("HeaderIsDynamicHeight", false);
                XText headerTextLeft = UnoRuntime.queryInterface(XText.class,
                        xStyleProps.getPropertyValue((hf.isHeader == true ? "HeaderTextLeft" : "FooterTextLeft")));
                XTextCursor headerCursorLeft = headerTextLeft.createTextCursor();
                headerCursorLeft.gotoEnd(false);
                headerCursorLeft.gotoStart(true);
                headerCursorLeft.setString("");
                headerCursorLeft.gotoEnd(false);

                context2.mText = headerTextLeft;
                context2.mTextCursor = headerCursorLeft;

                HwpCallback callbackEven = new HwpCallback() {
                    @Override
                    public void onAutoNumber(Ctrl_AutoNumber autoNumber, int paraStyleID, int paraShapeID) {
                        String paraStyleName = ConvPara.getStyleName(paraStyleID);
                        HwpRecord_ParaShape paraShape = wContext.getParaShape((short) paraShapeID);
                        try {
                            XPropertySet paraProps = UnoRuntime.queryInterface(XPropertySet.class, headerCursorLeft);
                            paraProps.setPropertyValue("ParaStyleName", paraStyleName);
                            ConvPara.setParagraphProperties(paraProps, paraShape, wContext.getDocInfo().compatibleDoc, ConvPara.PARA_SPACING);
                            // ConvPara.setCharacterProperties(paraProps, charShape);
                            XTextField numField;
                            XPropertySet numFieldProp;
                            switch (autoNumber.numType) {
                            case PAGE:
                            default:
                                numField = UnoRuntime.queryInterface(XTextField.class, wContext.mMSF.createInstance("com.sun.star.text.textfield.PageNumber"));
                                numFieldProp = UnoRuntime.queryInterface(XPropertySet.class, numField);
                                numFieldProp.setPropertyValue("NumberingType", NumberingType.ARABIC);
                                numFieldProp.setPropertyValue("SubType", PageNumberType.CURRENT);
                                break;
                            case TOTAL_PAGE:
                                numField = UnoRuntime.queryInterface(XTextField.class, wContext.mMSF.createInstance("com.sun.star.text.textfield.PageCount"));
                                numFieldProp = UnoRuntime.queryInterface(XPropertySet.class, numField);
                                numFieldProp.setPropertyValue("NumberingType", NumberingType.ARABIC);
                                break;
                            }
                            headerTextLeft.insertTextContent(headerCursorLeft, numField, false);
                            headerCursorLeft.gotoEnd(false);
                        } catch (Exception e) {
                            log.log(Level.SEVERE, e.toString(), e);
                        }
                    };

                    @Override
                    public boolean onTab(String info) {
                        return false;
                    };

                    @Override
                    public boolean onText(String content, int charShapeId, int charPos, boolean append) {
                        return false;
                    }

                    @Override
                    public boolean onParaBreak() {
                        return false;
                    }
                };
                for (HwpParagraph para : hf.paras) {
                    HwpRecurs.printParaRecurs(context2, wContext, para, callbackEven, 2);
                }
                // REMOVE last PARA_BREAK
                HwpRecurs.removeLastParaBreak(context2.mTextCursor);
                break;
            case BOTH:
                PageStyleLayout layout = (PageStyleLayout) xStyleProps.getPropertyValue("PageStyleLayout");
                if (layout != PageStyleLayout.MIRRORED) {
                    xStyleProps.setPropertyValue("PageStyleLayout", PageStyleLayout.ALL); // 짝수쪽, 홀수쪽 번갈아 header가 나오도록
                                                                                          // 하려면 MIRRORED
                }
                xStyleProps.setPropertyValue((hf.isHeader == true ? "HeaderIsOn" : "FooterIsOn"), true);
                xStyleProps.setPropertyValue((hf.isHeader == true ? "HeaderIsShared" : "FooterIsShared"), true);
                xStyleProps.setPropertyValue((hf.isHeader == true ? "HeaderHeight" : "FooterHeight"), Integer.valueOf(
                        Transform.translateHwp2Office(hf.isHeader == true ? page.marginHeader : page.marginFooter)));
                xStyleProps.setPropertyValue("HeaderIsDynamicHeight", false);
                XText headerTextBoth = UnoRuntime.queryInterface(XText.class,
                        xStyleProps.getPropertyValue((hf.isHeader == true ? "HeaderText" : "FooterText")));
                XTextCursor headerCursorBoth = headerTextBoth.createTextCursor();
                if ((hf.isHeader==true && headerDone.contains(secdIndex)==false) || 
                    (hf.isHeader==false && footerDone.contains(secdIndex)==false)) {    // Header 중복 생성 방지
                    headerCursorBoth.gotoEnd(false);
                    headerCursorBoth.gotoStart(true);
                    headerCursorBoth.setString("");
                    headerCursorBoth.gotoEnd(false);

                    context2.mText = headerTextBoth;
                    context2.mTextCursor = headerCursorBoth;

                    HwpCallback callbackBoth = new HwpCallback() {
                        @Override
                        public void onAutoNumber(Ctrl_AutoNumber autoNumber, int paraStyleID, int paraShapeID) {
                            String paraStyleName = ConvPara.getStyleName(paraStyleID);
                            HwpRecord_ParaShape paraShape = wContext.getParaShape((short) paraShapeID);
                            try {
                                XPropertySet paraProps = UnoRuntime.queryInterface(XPropertySet.class, headerCursorBoth);
                                paraProps.setPropertyValue("ParaStyleName", paraStyleName);
                                ConvPara.setParagraphProperties(paraProps, paraShape, wContext.getDocInfo().compatibleDoc, ConvPara.PARA_SPACING);
                                // ConvPara.setCharacterProperties(paraProps, charShape);
                                XTextField numField;
                                XPropertySet numFieldProp;
                                switch (autoNumber.numType) {
                                case PAGE:
                                default:
                                    numField = UnoRuntime.queryInterface(XTextField.class, wContext.mMSF.createInstance("com.sun.star.text.textfield.PageNumber"));
                                    numFieldProp = UnoRuntime.queryInterface(XPropertySet.class, numField);
                                    numFieldProp.setPropertyValue("NumberingType", NumberingType.ARABIC);
                                    numFieldProp.setPropertyValue("SubType", PageNumberType.CURRENT);
                                    break;
                                case TOTAL_PAGE:
                                    numField = UnoRuntime.queryInterface(XTextField.class, wContext.mMSF.createInstance("com.sun.star.text.textfield.PageCount"));
                                    numFieldProp = UnoRuntime.queryInterface(XPropertySet.class, numField);
                                    numFieldProp.setPropertyValue("NumberingType", NumberingType.ARABIC);
                                    break;
                                }
                                headerTextBoth.insertTextContent(headerCursorBoth, numField, false);
                                headerCursorBoth.gotoEnd(false);
                            } catch (Exception e) {
                                log.log(Level.SEVERE, e.toString(), e);
                            }
                        };

                        @Override
                        public boolean onTab(String info) {
                            return false;
                        };

                        @Override
                        public boolean onText(String content, int charShapeId, int charPos, boolean append) {
                            return false;
                        }

                        @Override
                        public boolean onParaBreak() {
                            return false;
                        }
                    };
                    if (hf.paras != null) {
                        for (HwpParagraph para : hf.paras) {
                            HwpRecurs.printParaRecurs(context2, wContext, para, callbackBoth, 2);
                        }
                        // REMOVE last PARA_BREAK
                        HwpRecurs.removeLastParaBreak(context2.mTextCursor);
                    }
                    if (hf.isHeader==true) {
                        headerDone.add(secdIndex);
                    }
                    if (hf.isHeader==false) {
                        footerDone.add(secdIndex);
                    }
                }
                break;
            }

            // PN = doc.createInstance("com.sun.star.text.textfield.PageNumber")
            // PC = doc.createInstance("com.sun.star.text.textfield.PageCount")
            // PN.NumberingType=4
            // PN.SubType="CURRENT"
            // PC.NumberingType=4

        } catch (Exception e) {
            log.log(Level.SEVERE, e.toString(), e);
        }
    }

    public static void makeNextPage(WriterContext wContext) {
        // 지금 문단에 내용이 있을 때만 문단을 나눈다. 앞 문단 끝에서 이미 새 (빈) 문단에 있으면 나누지 않는다
        // (기존: 두 번째 구역부터 쪽 나눔마다 빈 문단이 하나씩 더 생겼다. 첫 구역에서는 나누지 않았다)
        if (secdIndex > 0 && currentParagraphHasContent(wContext)) {
            wContext.mText.insertControlCharacter(wContext.mTextCursor, ControlCharacter.PARAGRAPH_BREAK, false);
        }

        XPropertySet props = UnoRuntime.queryInterface(XPropertySet.class, wContext.mTextCursor);
        try {
            props.setPropertyValue("BreakType", BreakType.PAGE_BEFORE);
        } catch (IllegalArgumentException | UnknownPropertyException | PropertyVetoException
                | WrappedTargetException e) {
            log.log(Level.SEVERE, e.toString(), e);
        }
    }

    private static boolean currentParagraphHasContent(WriterContext wContext) {
        XParagraphCursor pc = UnoRuntime.queryInterface(XParagraphCursor.class,
                wContext.mText.createTextCursorByRange(wContext.mTextCursor.getEnd()));
        if (pc == null) {
            return true;
        }
        pc.gotoStartOfParagraph(false);
        pc.gotoEndOfParagraph(true);
        return !pc.getString().isEmpty();
    }

    public static void makeNextColumn(WriterContext wContext) {
        XPropertySet props = UnoRuntime.queryInterface(XPropertySet.class, wContext.mTextCursor);
        try {
            props.setPropertyValue("BreakType", BreakType.COLUMN_BEFORE);
        } catch (IllegalArgumentException | UnknownPropertyException | PropertyVetoException
                | WrappedTargetException e) {
            log.log(Level.SEVERE, e.toString(), e);
        }
    }

    public static void setupPage(WriterContext wContext, Page page) {
        String customPageStyleName = pageStyleNameMap.get(secdIndex);
        transSection(customPageStyleName, wContext.mText, wContext.mTextCursor, (secdIndex > 0));
        applyPendingPageHide(wContext);     // 구역 첫 쪽의 감추기
    }

    public static void setupPageTemporary(WriterContext wContext, Page page) {
        XPropertySet propSet = UnoRuntime.queryInterface(XPropertySet.class, wContext.mTextCursor);

        try {
            if (page.landscape) {
                propSet.setPropertyValue("PageDescName", "Landscape");
            } else {
                propSet.setPropertyValue("PageDescName", "Standard");
            }
            propSet.setPropertyValue("BreakType", BreakType.PAGE_BEFORE);
            propSet.setPropertyValue("PageNumberOffset", (short) 1);

            // Page style 변경.
            // https://wiki.openoffice.org/wiki/Documentation/DevGuide/Text/Page_Layout
            int leftMargin = Transform.translateHwp2Office(page.marginLeft);
            int rightMargin = Transform.translateHwp2Office(page.marginRight);
            int topMargin = Transform.translateHwp2Office(page.marginTop)
                    + Transform.translateHwp2Office(page.marginHeader);
            int bottomMargin = Transform.translateHwp2Office(page.marginBottom)
                    + Transform.translateHwp2Office(page.marginFooter);
            setPageMargin(wContext.mMyDocument, wContext.mTextCursor, leftMargin, rightMargin, topMargin, bottomMargin);
        } catch (IllegalArgumentException | UnknownPropertyException | PropertyVetoException
                | WrappedTargetException e) {
            log.log(Level.SEVERE, e.toString(), e);
        }
    }

    /*
     * margin value should be 100 times millimeter. ex) 1200 = 12mm margin
     */
    public static void setPageMargin(XTextDocument myDoc, XTextCursor xTCursor, int left, int right, int top,
            int buttom) {
        try {
            XStyleFamiliesSupplier xSupplier = UnoRuntime.queryInterface(XStyleFamiliesSupplier.class, myDoc);
            XPropertySet xTextCursorProps = UnoRuntime.queryInterface(XPropertySet.class, xTCursor);
            String pageStyleName = xTextCursorProps.getPropertyValue("PageStyleName").toString();
            XNameAccess xFamilies = UnoRuntime.queryInterface(XNameAccess.class, xSupplier.getStyleFamilies());
            XNameContainer xFamily = UnoRuntime.queryInterface(XNameContainer.class, xFamilies.getByName("PageStyles"));
            XStyle xStyle = UnoRuntime.queryInterface(XStyle.class, xFamily.getByName(pageStyleName));
            XPropertySet xStyleProps = (XPropertySet) UnoRuntime.queryInterface(XPropertySet.class, xStyle);
            xStyleProps.setPropertyValue("LeftMargin", Short.valueOf((short) left));
            xStyleProps.setPropertyValue("RightMargin", Short.valueOf((short) right));
            xStyleProps.setPropertyValue("TopMargin", Short.valueOf((short) top));
            xStyleProps.setPropertyValue("BottomMargin", Short.valueOf((short) buttom));
        } catch (UnknownPropertyException e1) {
            log.log(Level.SEVERE, e1.toString(), e1);
        } catch (WrappedTargetException e1) {
            log.log(Level.SEVERE, e1.toString(), e1);
        } catch (NoSuchElementException e) {
            log.log(Level.SEVERE, e.toString(), e);
        } catch (IllegalArgumentException e) {
            log.log(Level.SEVERE, e.toString(), e);
        } catch (PropertyVetoException e) {
            log.log(Level.SEVERE, e.toString(), e);
        }
    }

    public static void transSection(String customPageStyleName, XText xText, XTextCursor cursor, boolean nextPage) {
        XPropertySet props = UnoRuntime.queryInterface(XPropertySet.class, cursor);
        try {
            props.setPropertyValue("PageDescName", customPageStyleName);
            // props.setPropertyValue("PageNumberOffset", (short)1 );
        } catch (IllegalArgumentException | UnknownPropertyException | PropertyVetoException
                | WrappedTargetException e) {
            log.log(Level.SEVERE, e.toString(), e);
        }
    }

    public static void putPageNum(WriterContext wContext, Ctrl_PageNumPos numPoz) {
        try {
            // get current style for page style family
            XStyleFamiliesSupplier xSupplier = UnoRuntime.queryInterface(XStyleFamiliesSupplier.class, wContext.mMyDocument);
            XNameAccess xFamilies
                = (XNameAccess) UnoRuntime.queryInterface(XNameAccess.class, xSupplier.getStyleFamilies());
            XNameContainer xFamily
                = (XNameContainer) UnoRuntime.queryInterface(XNameContainer.class, xFamilies.getByName("PageStyles"));
            String pageStyleName = pageStyleNameMap.get(secdIndex);
            XStyle xStyle = UnoRuntime.queryInterface(XStyle.class, xFamily.getByName(pageStyleName));
            XPropertySet xStyleProps = (XPropertySet) UnoRuntime.queryInterface(XPropertySet.class, xStyle);

            XText footerText = null;

            switch (numPoz.pos) {
            case NONE:
                return;
            case LEFT_TOP:
            case CENTER_TOP:
            case RIGHT_TOP:
            case OUTER_TOP:
            case INNER_TOP:
                boolean headerOn = (boolean) xStyleProps.getPropertyValue("HeaderIsOn");
                if (headerOn == false) {
                    xStyleProps.setPropertyValue("HeaderIsOn", Boolean.TRUE);
                }
                footerText = UnoRuntime.queryInterface(XText.class, xStyleProps.getPropertyValue("HeaderText"));
                pageNumText.put(secdIndex, "Header");
                break;
            case LEFT_BOTTOM:
            case BOTTOM_CENTER:
            case RIGHT_BOTTOM:
            case OUTER_BOTTOM:
            case INNER_BOTTOM:
                boolean footerOn = (boolean) xStyleProps.getPropertyValue("FooterIsOn");
                if (footerOn == false) {
                    xStyleProps.setPropertyValue("FooterIsOn", Boolean.TRUE);
                }
                footerText = UnoRuntime.queryInterface(XText.class, xStyleProps.getPropertyValue("FooterText"));
                pageNumText.put(secdIndex, "Footer");
                break;
            }

            XTextCursor footerCursor = footerText.createTextCursor();

            /* set footer text properties via its cursor: font, font size, paragraph orientation    */
            XPropertySet xFootProps = (XPropertySet) UnoRuntime.queryInterface(XPropertySet.class, footerCursor);
            // xFootProps.setPropertyValue("CharFontName", "맑은고딕");
            xFootProps.setPropertyValue("CharHeight", 10.0f);
            switch (numPoz.pos) {
            case NONE:
            	return;
            case LEFT_TOP:
            case LEFT_BOTTOM:
                xFootProps.setPropertyValue("ParaAdjust", ParagraphAdjust.LEFT);
                break;
            case CENTER_TOP:
            case BOTTOM_CENTER:
                xFootProps.setPropertyValue("ParaAdjust", ParagraphAdjust.CENTER);
                break;
            case RIGHT_TOP:
            case RIGHT_BOTTOM:
                xFootProps.setPropertyValue("ParaAdjust", ParagraphAdjust.RIGHT);
                break;
            case OUTER_TOP:
            case OUTER_BOTTOM:
            case INNER_TOP:
            case INNER_BOTTOM:
                /* 처리하지 못하므로 가운데 */
                xFootProps.setPropertyValue("ParaAdjust", ParagraphAdjust.CENTER);
                break;
            }

            Object oPageNum = wContext.mMSF.createInstance("com.sun.star.text.TextField.PageNumber");
            XTextField numField = UnoRuntime.queryInterface(XTextField.class, oPageNum);
            XPropertySet xNumProps = (XPropertySet) UnoRuntime.queryInterface(XPropertySet.class, numField);
            switch(numPoz.numShape) {
            case DIGIT:
                xNumProps.setPropertyValue("NumberingType", NumberingType.ARABIC);
                break;
            case CIRCLE_DIGIT:
                xNumProps.setPropertyValue("NumberingType", NumberingType.CIRCLE_NUMBER);
                break;
            case ROMAN_CAPITAL:
                xNumProps.setPropertyValue("NumberingType", NumberingType.ROMAN_UPPER);
                break;
            case ROMAN_SMALL:
                xNumProps.setPropertyValue("NumberingType", NumberingType.ROMAN_LOWER);
                break;
            case LATIN_CAPITAL:
            case CIRCLED_LATIN_CAPITAL:
                xNumProps.setPropertyValue("NumberingType", NumberingType.CHARS_UPPER_LETTER);
                break;
            case LATIN_SMALL:
            case CIRCLED_LATIN_SMALL:
                xNumProps.setPropertyValue("NumberingType", NumberingType.CHARS_LOWER_LETTER);
                break;
            case HANGLE_SYLLABLE:
                xNumProps.setPropertyValue("NumberingType", NumberingType.HANGUL_SYLLABLE_KO);
                break;
            case CIRCLED_HANGUL_SYLLABLE:
                xNumProps.setPropertyValue("NumberingType", NumberingType.HANGUL_CIRCLED_SYLLABLE_KO);
                break;
            case HANGUL_JAMO:
                xNumProps.setPropertyValue("NumberingType", NumberingType.HANGUL_JAMO_KO);
                break;
            case CIRCLED_HANGUL_JAMO:
                xNumProps.setPropertyValue("NumberingType", NumberingType.HANGUL_CIRCLED_JAMO_KO);
                break;
            case HANGUL_PHONETIC:
            case IDEOGRAPH:
            case CIRCLED_IDEOGRAPH:
            case DECAGON_CIRCLE:
            case DECAGON_CRICLE_HANGJA:
            case SYMBOL:
            case USER_CHAR:
            default:
                xNumProps.setPropertyValue("NumberingType", NumberingType.ARABIC);
                break;
            }
            xNumProps.setPropertyValue("SubType", PageNumberType.CURRENT);

            // add text fields to the footer
            XText xText = footerCursor.getText();
            // 여러번 [쪽번호위치] 있더라도 이전 쪽번호를 대체 (expand=true)
            footerCursor.gotoStart(false);
            footerCursor.gotoEnd(true);
            xText.insertTextContent(footerCursor, numField, true);

            // 줄표 넣기: "- 1 -"
            String dash = numPoz.constantDash;
            if (dash!=null && dash.length()>0 && dash.charAt(0) > ' ') {
                dash = dash.substring(0, 1);
                footerCursor.gotoStart(false);
                xText.insertString(footerCursor, dash + " ", false);
                footerCursor.gotoEnd(false);
                xText.insertString(footerCursor, " " + dash, false);
            }
        } catch (Exception | IllegalArgumentException e) {
            log.log(Level.SEVERE, e.toString(), e);
        }

    }  // end of setPageNumbers()


    // ---- 감추기 (Ctrl_PageHide) ----
    // 한글은 감추기가 든 쪽에서만 머리말/꼬리말/바탕쪽/테두리/배경/쪽 번호를 감춘다. LibreOffice 에서는 그 쪽에만 쓸
    // 쪽 스타일(구역 쪽 스타일의 복사본에서 감출 것을 뺀 것, 다음 스타일은 구역 쪽 스타일)을 쪽이 시작하는 문단에 지정한다.
    // 쪽 스타일은 쪽이 시작하는 문단에서만 바꿀 수 있으므로 쪽 나눔/구역 첫 문단의 감추기만 옮긴다

    /** 감추기 쪽 스타일 이름: 구역 쪽 스타일 이름 + 이것 + 감출 것(16진수). HWPX 저장이 구역 쪽 스타일과 감추기로 되돌린다 */
    public static final String PAGE_HIDE_SEP = " 감추기 ";

    private static class PageHideStyle {
        String name;
        String base;
        int hide;
        /** 이 감추기가 든 쪽의 첫 개체 (본문 최상위 문단/표의 순번) */
        List<Integer> anchors = new ArrayList<Integer>();
    }

    private static Map<String, PageHideStyle> pageHideStyles = new java.util.LinkedHashMap<String, PageHideStyle>();
    /** 구역 → 쪽 번호 위치가 든 쪽 스타일 글 ("Header"/"Footer") */
    private static Map<Integer, String> pageNumText = new HashMap<Integer, String>();
    private static int pendingPageHide;

    private static XNameContainer pageStyles(WriterContext wContext) throws Exception {
        XStyleFamiliesSupplier xSupplier = UnoRuntime.queryInterface(XStyleFamiliesSupplier.class, wContext.mMyDocument);
        XNameAccess xFamilies = UnoRuntime.queryInterface(XNameAccess.class, xSupplier.getStyleFamilies());
        return UnoRuntime.queryInterface(XNameContainer.class, xFamilies.getByName("PageStyles"));
    }

    /** 문단(과 그 안의 표)에 든 감추기. 없으면 0 */
    public static int pageHideOf(HwpParagraph para) {
        int hide = 0;
        if (para == null || para.p == null) return 0;
        for (Ctrl c : para.p) {
            if (c instanceof Ctrl_PageHide) {
                hide |= ((Ctrl_PageHide) c).hide;
            } else if (c instanceof Ctrl_Table && ((Ctrl_Table) c).cells != null) {
                for (HwpDoc.paragraph.TblCell cell : ((Ctrl_Table) c).cells) {
                    if (cell == null || cell.paras == null) continue;
                    for (HwpParagraph cp : cell.paras) {
                        hide |= pageHideOf(cp);
                    }
                }
            }
        }
        return hide;
    }

    /** 이 문단에서 시작하는 쪽에 감추기를 적용한다. 구역 첫 문단이면 구역 쪽 스타일을 지정할 때(setupPage) 적용한다 */
    public static void setPageHide(WriterContext wContext, int hide, boolean atSectionStart) {
        pendingPageHide = hide;
        if (!atSectionStart) {
            applyPendingPageHide(wContext);
        }
    }

    /** 지금 문단(본문 끝 문단)을 감추기가 든 쪽의 첫 개체로 기록한다. 쪽 스타일은 문서를 다 넣은 뒤 지정한다 */
    private static void applyPendingPageHide(WriterContext wContext) {
        int hide = pendingPageHide;
        pendingPageHide = 0;
        String base = pageStyleNameMap.get(secdIndex);
        if (hide == 0 || base == null) return;
        String name = base + PAGE_HIDE_SEP + Integer.toHexString(hide);
        // 문서를 넣는 중에는 본문 끝에만 덧붙이므로 이 순번은 바뀌지 않는다 (이 문단 앞에 표를 넣으면 표가 이 순번이 된다)
        int index = topLevelCount(wContext.mText) - 1;
        if (index < 0) return;
        PageHideStyle h = pageHideStyles.get(name);
        if (h == null) {
            h = new PageHideStyle();
            h.name = name;
            h.base = base;
            h.hide = hide;
            pageHideStyles.put(name, h);
        }
        h.anchors.add(index);
    }

    private static int topLevelCount(XText text) {
        int n = 0;
        try {
            com.sun.star.container.XEnumeration en = UnoRuntime.queryInterface(
                    com.sun.star.container.XEnumerationAccess.class, text).createEnumeration();
            while (en.hasMoreElements()) {
                en.nextElement();
                n++;
            }
        } catch (Exception e) {
            log.log(Level.WARNING, e.toString(), e);
            return -1;
        }
        return n;
    }

    /** 기록한 쪽 첫 개체들에 감추기 쪽 스타일을 지정한다 */
    private static void applyPageHideAnchors(WriterContext wContext, java.util.TreeMap<Integer, String> anchors) {
        if (anchors.isEmpty()) return;
        try {
            com.sun.star.container.XEnumeration en = UnoRuntime.queryInterface(
                    com.sun.star.container.XEnumerationAccess.class, wContext.mMyDocument.getText()).createEnumeration();
            int index = 0;
            int last = anchors.lastKey();
            while (en.hasMoreElements() && index <= last) {
                Object elem = en.nextElement();
                String name = anchors.get(index++);
                if (name == null) continue;
                XPropertySet ps = UnoRuntime.queryInterface(XPropertySet.class, elem);
                if (ps != null && ps.getPropertySetInfo().hasPropertyByName("PageDescName")) {
                    ps.setPropertyValue("PageDescName", name);
                }
            }
        } catch (Exception | RuntimeException e) {
            log.log(Level.WARNING, e.toString(), e);
        }
    }

    /** 감추기 쪽 스타일을 구역 쪽 스타일(머리말/꼬리말 내용 포함)로 채우고 감출 것을 뺀다. 문서를 다 넣은 뒤 부른다 */
    private static boolean fillPageHideStyle(WriterContext wContext, PageHideStyle h) {
        try {
            XNameContainer family = pageStyles(wContext);
            if (!family.hasByName(h.name)) {
                family.insertByName(h.name, wContext.mMSF.createInstance("com.sun.star.style.PageStyle"));
            }
            XPropertySet src = UnoRuntime.queryInterface(XPropertySet.class, family.getByName(h.base));
            XPropertySet dst = UnoRuntime.queryInterface(XPropertySet.class, family.getByName(h.name));
            copyPageStyleProperties(src, dst);
            dst.setPropertyValue("FollowStyle", h.base);

            for (String which : new String[] { "Header", "Footer" }) {
                if (!AnyConverter.toBoolean(src.getPropertyValue(which + "IsOn"))) continue;
                boolean hideAll = (h.hide & ("Header".equals(which) ? Ctrl_PageHide.HEADER : Ctrl_PageHide.FOOTER)) != 0
                        || ((h.hide & Ctrl_PageHide.PAGE_NUM) != 0 && which.equals(pageNumText.get(sectionOf(h.base))));
                // 감추면 내용을 복사하지 않는다. 한글은 감춘 머리말/꼬리말 자리를 그대로 두므로 켠 채로 비워 둔다
                if (hideAll) continue;
                for (String name : headerFooterTexts(src, which)) {
                    XTextCopy from = UnoRuntime.queryInterface(XTextCopy.class, src.getPropertyValue(name));
                    XTextCopy to = UnoRuntime.queryInterface(XTextCopy.class, dst.getPropertyValue(name));
                    if (from != null && to != null) {
                        to.copyText(from);
                    }
                }
            }

            if ((h.hide & Ctrl_PageHide.BORDER) != 0) {
                for (String side : new String[] { "Left", "Right", "Top", "Bottom" }) {
                    Object b = dst.getPropertyValue(side + "Border");
                    if (!(b instanceof BorderLine2)) continue;
                    BorderLine2 line = (BorderLine2) b;
                    int width = line.OuterLineWidth + line.InnerLineWidth + line.LineDistance;
                    if (width == 0) continue;
                    // 테두리가 차지하던 자리(선 굵기+간격)를 여백으로 돌려 본문 위치를 그대로 둔다
                    int margin = AnyConverter.toInt(dst.getPropertyValue(side + "Margin"));
                    int distance = AnyConverter.toInt(dst.getPropertyValue(side + "BorderDistance"));
                    dst.setPropertyValue(side + "Border", new BorderLine2());
                    dst.setPropertyValue(side + "BorderDistance", 0);
                    dst.setPropertyValue(side + "Margin", margin + distance + width);
                }
            }
            if ((h.hide & Ctrl_PageHide.FILL) != 0) {
                dst.setPropertyValue("FillStyle", FillStyle.NONE);
            }
            return true;
        } catch (Exception e) {
            log.log(Level.WARNING, e.toString(), e);
            return false;
        }
    }

    /** 감추기가 이 구역에서 감출 것이 있는가 */
    private static boolean pageHideHasEffect(WriterContext wContext, PageHideStyle h, Ctrl_SectionDef secd,
                                             List<HwpParagraph> masterParas) {
        try {
            XPropertySet ps = UnoRuntime.queryInterface(XPropertySet.class, pageStyles(wContext).getByName(h.base));
            if ((h.hide & Ctrl_PageHide.HEADER) != 0 && AnyConverter.toBoolean(ps.getPropertyValue("HeaderIsOn"))) return true;
            if ((h.hide & Ctrl_PageHide.FOOTER) != 0 && AnyConverter.toBoolean(ps.getPropertyValue("FooterIsOn"))) return true;
            if ((h.hide & Ctrl_PageHide.PAGE_NUM) != 0 && pageNumText.containsKey(sectionOf(h.base))) return true;
            if ((h.hide & Ctrl_PageHide.FILL) != 0 && ps.getPropertyValue("FillStyle") != FillStyle.NONE) return true;
            if ((h.hide & Ctrl_PageHide.BORDER) != 0) {
                for (String side : new String[] { "Left", "Right", "Top", "Bottom" }) {
                    Object b = ps.getPropertyValue(side + "Border");
                    if (b instanceof BorderLine2 && ((BorderLine2) b).OuterLineWidth + ((BorderLine2) b).InnerLineWidth > 0) return true;
                }
            }
            if ((h.hide & Ctrl_PageHide.MASTER_PAGE) != 0 && masterParas != null && !secd.hideMasterPage) {
                for (HwpParagraph para : masterParas) {
                    if (para.p == null) continue;
                    for (Ctrl c : para.p) {
                        if ((c instanceof Ctrl_GeneralShape || c instanceof Ctrl_Table) && !((Ctrl_Common) c).treatAsChar) return true;
                    }
                }
            }
        } catch (Exception e) {
            log.log(Level.WARNING, e.toString(), e);
            return true;
        }
        return false;
    }

    /** 쪽 스타일 속성 복사 (머리말/꼬리말 내용 빼고) */
    private static void copyPageStyleProperties(XPropertySet src, XPropertySet dst) {
        // 머리말/꼬리말을 켜야 그 속성을 쓸 수 있다
        String[] first = { "HeaderIsOn", "FooterIsOn", "HeaderIsShared", "FooterIsShared", "FirstIsShared", "PageStyleLayout" };
        for (String n : first) {
            copyProperty(src, dst, n);
        }
        for (Property prop : src.getPropertySetInfo().getProperties()) {
            if ((prop.Attributes & PropertyAttribute.READONLY) != 0) continue;
            if (prop.Name.startsWith("HeaderText") || prop.Name.startsWith("FooterText")) continue;
            if (prop.Name.equals("FollowStyle") || prop.Name.equals("DisplayName") || prop.Name.equals("Hidden")) continue;
            if (unusedFill(src, prop.Name)) continue;
            copyProperty(src, dst, prop.Name);
        }
    }

    /** 쓰지 않는 채우기 속성 (복사하면 이름 붙은 그러데이션/무늬가 문서에 생긴다) */
    private static boolean unusedFill(XPropertySet src, String name) {
        String[][] kinds = { { "FillGradient", "GRADIENT" }, { "FillHatch", "HATCH" }, { "FillBitmap", "BITMAP" },
                             { "FillTransparenceGradient", null } };
        FillStyle[] styles = { FillStyle.GRADIENT, FillStyle.HATCH, FillStyle.BITMAP };
        for (int n = 0; n < kinds.length; n++) {
            String[] k = kinds[n];
            int i = name.indexOf(k[0]);
            if (i < 0) continue;
            if (k[1] == null) return true;
            try {
                Object fs = src.getPropertyValue(name.substring(0, i) + "FillStyle");
                return fs != styles[n];
            } catch (Exception e) {
                return true;
            }
        }
        return false;
    }

    private static int sectionOf(String styleName) {
        for (Map.Entry<Integer, String> e : pageStyleNameMap.entrySet()) {
            if (e.getValue().equals(styleName)) return e.getKey();
        }
        return -1;
    }

    private static List<String> headerFooterTexts(XPropertySet ps, String which) throws Exception {
        List<String> names = new ArrayList<String>();
        names.add(which + "Text");
        if (!AnyConverter.toBoolean(ps.getPropertyValue(which + "IsShared"))) {
            names.add(which + "TextLeft");
        }
        if (ps.getPropertySetInfo().hasPropertyByName("FirstIsShared")
                && !AnyConverter.toBoolean(ps.getPropertyValue("FirstIsShared"))) {
            names.add(which + "TextFirst");
        }
        return names;
    }

    private static void copyProperty(XPropertySet src, XPropertySet dst, String name) {
        try {
            Object v = src.getPropertyValue(name);
            if (v == null || AnyConverter.isVoid(v)) return;
            dst.setPropertyValue(name, v);
        } catch (Exception | RuntimeException e) {
            log.log(Level.FINE, name + ": " + e.toString());
        }
    }
}
